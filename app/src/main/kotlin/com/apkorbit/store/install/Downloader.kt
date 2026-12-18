package com.apkorbit.store.install

import com.apkorbit.store.data.play.DownloadFile
import com.apkorbit.store.data.play.PatchBase
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Downloads Play's files into app storage and checks each one's hash before it is installed.
 * [limitBytesPerSecond] caps the speed of all its transfers together (0 = unlimited).
 */
class Downloader(private val http: OkHttpClient, private val root: File, limitBytesPerSecond: () -> Long = { 0L }) {

    private val limiter = RateLimiter(limitBytesPerSecond)

    private companion object {
        /** Files at least this big are fetched in parallel segments. */
        const val SEGMENT_THRESHOLD = 12L * 1024 * 1024
        /** A dropped segment is retried this many times (with backoff) before the download fails. */
        const val MAX_SEGMENT_RETRIES = 4

        /** More connections for bigger files, where the extra setup pays off. */
        fun segmentsFor(size: Long): Int = when {
            size >= 200L * 1024 * 1024 -> 8
            size >= 80L * 1024 * 1024 -> 6
            else -> 4
        }
    }

    private class SegResult(val hash: String?)

    /** Bytes actually fetched by the last [download] (smaller than the files when patches were used). */
    var lastFetchedBytes = 0L
        private set

    /** Where the files of one version of a package land. */
    private fun dirFor(packageName: String, versionCode: Long) = File(root, "$packageName/$versionCode")

    /** The finished file for [file] inside [dir] (Play's name, with .apk added where it is missing). */
    private fun targetFor(dir: File, file: DownloadFile) =
        File(dir, file.name.ifBlank { "base" }.let { if (it.endsWith(".apk") || file.kind == DownloadFile.Kind.OBB) it else "$it.apk" })

    /** True when [target] is already the whole, verified [file]: nothing left to fetch for it. */
    private fun onDisk(target: File, file: DownloadFile) = target.exists() && target.length() == file.size && verify(target, file)

    /**
     * True when every one of [files] is already on disk, whole and verified, so a [download] would
     * fetch nothing (a prefetch that finished, or a download that was interrupted after its last byte).
     * Reads and hashes the files: call it off the main thread.
     */
    fun isComplete(packageName: String, versionCode: Long, files: List<DownloadFile>): Boolean {
        val dir = dirFor(packageName, versionCode)
        return files.all { onDisk(targetFor(dir, it), it) }
    }

    suspend fun download(
        packageName: String,
        versionCode: Long,
        files: List<DownloadFile>,
        base: PatchBase? = null,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        val dir = dirFor(packageName, versionCode).apply { mkdirs() }
        fun usablePatch(f: DownloadFile) = f.patch?.takeIf { p ->
            base != null && f.kind == DownloadFile.Kind.BASE && p.format == 3 /* GZIPPED_BSDIFF */ &&
                (if (p.baseSha256.isNotBlank()) p.baseSha256.normalizedHex().equals(base.sha256, true) else p.baseSha1.normalizedHex().equals(base.sha1, true))
        }
        val total = files.sumOf { f -> usablePatch(f)?.maxSize?.takeIf { it > 0 } ?: f.size }
        var done = 0L
        lastFetchedBytes = 0
        files.map { file ->
            val target = targetFor(dir, file)
            if (onDisk(target, file)) {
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
            val algo = hashAlgorithm(file)
            // Big files come down over several connections at once, when the server allows it. The
            // hash is computed while the bytes land, so there is no separate read-and-check afterwards.
            val seg = if (file.size >= SEGMENT_THRESHOLD) {
                segmented(file.url, partial, file.size, algo, progress) { already ->
                    synchronized(this@Downloader) { done += already; onProgress(done, total) }
                }
            } else null
            // `computed` is the hash we worked out as the file came down; null means we must read it
            // back to check (a resumed part-file whose earlier bytes we never hashed).
            var computed: String? = seg?.hash
            if (seg == null) {
                // One connection; resumes a paused download where it stopped (HTTP 206).
                val already = partial.takeIf { it.exists() }?.length() ?: 0L
                val request = Request.Builder().url(file.url).apply { if (already > 0) header("Range", "bytes=$already-") }.build()
                http.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${file.name}")
                    val append = already > 0 && response.code == 206
                    if (append) synchronized(this@Downloader) { done += already; onProgress(done, total) }
                    // Hash inline only for a fresh download; a resume is missing the earlier bytes.
                    val digest = if (!append) algo?.let { MessageDigest.getInstance(it) } else null
                    response.body.byteStream().use { input ->
                        java.io.FileOutputStream(partial, append).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                digest?.update(buffer, 0, n)
                                progress(n)
                                limiter.acquire(n)
                            }
                        }
                    }
                    computed = digest?.digest()?.joinToString("") { "%02x".format(it) }
                }
            }
            val ok = if (computed != null) hashMatches(computed, file, algo) else verify(partial, file)
            if (!ok) {
                partial.delete()
                throw IOException("Checksum mismatch for ${file.name}")
            }
            partial.renameTo(target)
            target
        }
    }

    /**
     * Downloads [url] into [partial] over several parallel ranged connections (count from
     * [segmentsFor]). Each segment's progress is saved beside the file, so a paused download resumes
     * every segment where it stopped, and a segment that drops mid-way is retried on its own rather
     * than failing the whole download. The file's hash is computed in order as each segment lands,
     * so no second read is needed to check it. Returns null (nothing written) when the server does
     * not support ranges; otherwise a [SegResult] carrying the computed hash (null when [algo] is).
     */
    private suspend fun segmented(
        url: String,
        partial: File,
        size: Long,
        algo: String?,
        onBytes: (Int) -> Unit,
        onResumed: (Long) -> Unit,
    ): SegResult? = kotlinx.coroutines.coroutineScope {
        val segments = segmentsFor(size)
        val meta = File(partial.path + ".seg")
        val chunk = size / segments
        val doneBySegment = LongArray(segments)
        fun firstOf(i: Int) = i * chunk
        fun lastOf(i: Int) = if (i == segments - 1) size - 1 else (i + 1) * chunk - 1
        if (meta.exists() && partial.length() == size) {
            meta.readText().split(',').mapNotNull { it.toLongOrNull() }.forEachIndexed { i, v -> if (i < segments) doneBySegment[i] = v }
            onResumed(doneBySegment.sum())
        } else {
            // Probe once: a server that ignores Range answers 200 and we fall back to one stream.
            val probe = http.newCall(Request.Builder().url(url).header("Range", "bytes=0-0").build()).execute()
            val ranged = probe.use { it.code == 206 }
            if (!ranged) return@coroutineScope null
            partial.delete()
            java.io.RandomAccessFile(partial, "rw").use { it.setLength(size) }
        }
        fun saveMeta() = synchronized(doneBySegment) { meta.writeText(doneBySegment.joinToString(",")) }
        // Each segment signals here when its bytes are fully on disk, so the hasher can read them.
        val landed = Array(segments) { CompletableDeferred<Unit>() }
        val jobs = (0 until segments).map { i ->
            async(Dispatchers.IO) {
                try {
                    retrying(MAX_SEGMENT_RETRIES) {
                        val start = firstOf(i) + synchronized(doneBySegment) { doneBySegment[i] }
                        val last = lastOf(i)
                        if (start > last) return@retrying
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
                                        limiter.acquire(n)
                                        sinceSave += n
                                        if (sinceSave >= 1_048_576) { saveMeta(); sinceSave = 0 }
                                    }
                                }
                            }
                        }
                        saveMeta()
                    }
                } finally {
                    landed[i].complete(Unit)
                }
            }
        }
        // Hash each segment's region as soon as it lands, in order, so the work overlaps the download
        // of the later segments instead of waiting for a full read at the end.
        val hasher = algo?.let { a ->
            async(Dispatchers.IO) {
                val digest = MessageDigest.getInstance(a)
                val buffer = ByteArray(64 * 1024)
                for (i in 0 until segments) {
                    landed[i].await()
                    ensureActive()
                    java.io.RandomAccessFile(partial, "r").use { raf ->
                        raf.seek(firstOf(i))
                        var remaining = lastOf(i) - firstOf(i) + 1
                        while (remaining > 0) {
                            val n = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (n < 0) break
                            digest.update(buffer, 0, n)
                            remaining -= n
                        }
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }
        }
        jobs.awaitAll() // a segment that fails after its retries throws here and cancels the hasher
        val hash = hasher?.await()
        meta.delete()
        SegResult(hash)
    }

    /** Runs [block], retrying on a network hiccup (not cancellation) with a short growing backoff. */
    private suspend fun <T> retrying(times: Int, block: suspend () -> T): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: IOException) {
                attempt++
                if (attempt >= times) throw e
                kotlinx.coroutines.delay(500L * attempt)
            }
        }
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
                        limiter.acquire(n)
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

    /** The digest Play gave us for [f], or null when it sent none (nothing to check against). */
    private fun hashAlgorithm(f: DownloadFile): String? = when {
        f.sha256.isNotBlank() -> "SHA-256"
        f.sha1.isNotBlank() -> "SHA-1"
        else -> null
    }

    /** True when [computed] (from [algo]) equals the hash Play declared, or there was none to check. */
    private fun hashMatches(computed: String, expected: DownloadFile, algo: String?): Boolean = when (algo) {
        "SHA-256" -> computed.equals(expected.sha256.normalizedHex(), ignoreCase = true)
        "SHA-1" -> computed.equals(expected.sha1.normalizedHex(), ignoreCase = true)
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
