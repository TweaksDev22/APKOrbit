package com.apkorbit.store.install

import com.apkorbit.store.data.play.DownloadFile
import com.apkorbit.store.data.play.PatchBase
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Downloads Play's files into app storage and checks each one's hash before it is installed. */
class Downloader(private val http: OkHttpClient, private val root: File) {

    private companion object {
        /** Files at least this big are fetched in parallel segments. */
        const val SEGMENT_THRESHOLD = 12L * 1024 * 1024
        const val SEGMENTS = 4
    }

    /** Bytes actually fetched by the last [download] (smaller than the files when patches were used). */
    var lastFetchedBytes = 0L
        private set

    suspend fun download(
        packageName: String,
        versionCode: Long,
        files: List<DownloadFile>,
        base: PatchBase? = null,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        val dir = File(root, "$packageName/$versionCode").apply { mkdirs() }
        fun usablePatch(f: DownloadFile) = f.patch?.takeIf { p ->
            base != null && f.kind == DownloadFile.Kind.BASE && p.format == 3 /* GZIPPED_BSDIFF */ &&
                (if (p.baseSha256.isNotBlank()) p.baseSha256.normalizedHex().equals(base.sha256, true) else p.baseSha1.normalizedHex().equals(base.sha1, true))
        }
        val total = files.sumOf { f -> usablePatch(f)?.maxSize?.takeIf { it > 0 } ?: f.size }
        var done = 0L
        lastFetchedBytes = 0
        files.map { file ->
            val target = File(dir, file.name.ifBlank { "base" }.let { if (it.endsWith(".apk") || file.kind == DownloadFile.Kind.OBB) it else "$it.apk" })
            if (target.exists() && target.length() == file.size && verify(target, file)) {
                done += file.size
                onProgress(done, total)
                return@map target
            }
            // Delta update: fetch the small patch and rebuild the file from the installed copy.
            val patch = usablePatch(file)
            if (patch != null && base != null) {
                val patchFile = File(dir, target.name + ".patch")
                val rebuilt = File(dir, target.name + ".part")
                val ok = runCatching {
                    fetch(patch.url, patchFile) { n -> done += n; lastFetchedBytes += n; onProgress(done, total) }
                    if (patch.maxSize > 0 && patchFile.length() > patch.maxSize) error("Patch larger than declared")
                    java.util.zip.GZIPInputStream(patchFile.inputStream()).use { BsPatch.apply(File(base.path), it, rebuilt) }
                    verify(rebuilt, file) && rebuilt.renameTo(target)
                }.getOrDefault(false)
                patchFile.delete()
                if (ok) return@map target
                rebuilt.delete() // fall back to the whole file
            }
            val partial = File(dir, target.name + ".part")
            val progress = { n: Int -> synchronized(this@Downloader) { done += n; lastFetchedBytes += n; onProgress(done, total) } }
            // Big files come down over several connections at once, when the server allows it.
            val split = file.size >= SEGMENT_THRESHOLD && segmented(file.url, partial, file.size, progress) { already ->
                synchronized(this@Downloader) { done += already; onProgress(done, total) }
            }
            if (!split) {
                // One connection; resumes a paused download where it stopped (HTTP 206).
                val already = partial.takeIf { it.exists() }?.length() ?: 0L
                val request = Request.Builder().url(file.url).apply { if (already > 0) header("Range", "bytes=$already-") }.build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${file.name}")
                    val append = already > 0 && response.code == 206
                    if (append) synchronized(this@Downloader) { done += already; onProgress(done, total) }
                    response.body.byteStream().use { input ->
                        java.io.FileOutputStream(partial, append).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                progress(n)
                            }
                        }
                    }
                }
            }
            if (!verify(partial, file)) {
                partial.delete()
                throw IOException("Checksum mismatch for ${file.name}")
            }
            partial.renameTo(target)
            target
        }
    }

    /**
     * Downloads [url] into [partial] over [SEGMENTS] parallel ranged connections. Each segment's
     * progress is saved beside the file, so a paused download resumes every segment where it
     * stopped. Returns false (nothing written) when the server does not support ranges.
     */
    private suspend fun segmented(
        url: String,
        partial: File,
        size: Long,
        onBytes: (Int) -> Unit,
        onResumed: (Long) -> Unit,
    ): Boolean = kotlinx.coroutines.coroutineScope {
        val meta = File(partial.path + ".seg")
        val chunk = size / SEGMENTS
        val doneBySegment = LongArray(SEGMENTS)
        if (meta.exists() && partial.length() == size) {
            meta.readText().split(',').mapNotNull { it.toLongOrNull() }.forEachIndexed { i, v -> if (i < SEGMENTS) doneBySegment[i] = v }
            onResumed(doneBySegment.sum())
        } else {
            // Probe once: a server that ignores Range answers 200 and we fall back to one stream.
            val probe = http.newCall(Request.Builder().url(url).header("Range", "bytes=0-0").build()).execute()
            val ranged = probe.use { it.code == 206 }
            if (!ranged) return@coroutineScope false
            partial.delete()
            java.io.RandomAccessFile(partial, "rw").use { it.setLength(size) }
        }
        fun saveMeta() = synchronized(doneBySegment) { meta.writeText(doneBySegment.joinToString(",")) }
        (0 until SEGMENTS).map { i ->
            async(Dispatchers.IO) {
                val first = i * chunk
                val last = if (i == SEGMENTS - 1) size - 1 else (i + 1) * chunk - 1
                val start = first + doneBySegment[i]
                if (start > last) return@async
                val request = Request.Builder().url(url).header("Range", "bytes=$start-$last").build()
                http.newCall(request).execute().use { response ->
                    if (response.code != 206) throw IOException("HTTP ${response.code} (segment ${i + 1})")
                    java.io.RandomAccessFile(partial, "rw").use { raf ->
                        raf.seek(start)
                        val buffer = ByteArray(64 * 1024)
                        var sinceSave = 0L
                        response.body.byteStream().use { input ->
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                raf.write(buffer, 0, n)
                                synchronized(doneBySegment) { doneBySegment[i] += n }
                                onBytes(n)
                                sinceSave += n
                                if (sinceSave >= 1_048_576) { saveMeta(); sinceSave = 0 }
                            }
                        }
                    }
                }
                saveMeta()
            }
        }.awaitAll()
        meta.delete()
        true
    }

    private suspend fun fetch(url: String, to: File, onBytes: (Int) -> Unit) = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body.byteStream().use { input ->
                to.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        onBytes(n)
                    }
                }
            }
        }
    }

    fun clear(packageName: String) {
        File(root, packageName).deleteRecursively()
    }

    private fun verify(f: File, expected: DownloadFile): Boolean = when {
        expected.sha256.isNotBlank() -> hash(f, "SHA-256").equals(expected.sha256.normalizedHex(), ignoreCase = true)
        expected.sha1.isNotBlank() -> hash(f, "SHA-1").equals(expected.sha1.normalizedHex(), ignoreCase = true)
        else -> true
    }

    private fun hash(f: File, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        f.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Play sends hashes as hex or as URL-safe base64; compare in hex. */
    private fun String.normalizedHex(): String =
        if (matches(Regex("^[0-9a-fA-F]+$"))) this
        else runCatching {
            java.util.Base64.getUrlDecoder().decode(trimEnd('=')).joinToString("") { "%02x".format(it) }
        }.getOrDefault(this)
}
