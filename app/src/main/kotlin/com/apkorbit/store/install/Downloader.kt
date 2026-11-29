package com.apkorbit.store.install

import com.apkorbit.store.data.play.DownloadFile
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

    suspend fun download(
        packageName: String,
        versionCode: Long,
        files: List<DownloadFile>,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        val dir = File(root, "$packageName/$versionCode").apply { mkdirs() }
        val total = files.sumOf { it.size }
        var done = 0L
        files.map { file ->
            val target = File(dir, file.name.ifBlank { "base" }.let { if (it.endsWith(".apk") || file.kind == DownloadFile.Kind.OBB) it else "$it.apk" })
            if (target.exists() && target.length() == file.size && verify(target, file)) {
                done += file.size
                onProgress(done, total)
                return@map target
            }
            val partial = File(dir, target.name + ".part")
            http.newCall(Request.Builder().url(file.url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code} for ${file.name}")
                response.body.byteStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            done += n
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
