package com.apkorbit.store.install

import com.apkorbit.store.data.play.DownloadFile
import com.apkorbit.store.data.play.PatchBase
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Downloads Play's files into app storage and checks each one's hash before it is installed. */
class Downloader(private val http: OkHttpClient, private val root: File) {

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
            // Resume a paused download from where it stopped, if the server agrees (HTTP 206).
            val already = partial.takeIf { it.exists() }?.length() ?: 0L
            val request = Request.Builder().url(file.url).apply { if (already > 0) header("Range", "bytes=$already-") }.build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${file.name}")
                val append = already > 0 && response.code == 206
                if (append) {
                    done += already
                    onProgress(done, total)
                }
                response.body.byteStream().use { input ->
                    java.io.FileOutputStream(partial, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
                            lastFetchedBytes += n
                            onProgress(done, total)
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
