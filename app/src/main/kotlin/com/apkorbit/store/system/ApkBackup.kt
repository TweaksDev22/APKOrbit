package com.apkorbit.store.system

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Backs up installed apps as files and brings them back. A one-file app is saved as `.apk`;
 * a split app as `.apks` (a zip of its APKs), the format most installers understand.
 */
class ApkBackup(private val context: Context) {

    private companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
    }

    /** [hasObb]: the archive carried expansion files (OBB) that APKOrbit does not install. */
    data class Restorable(val packageName: String, val apks: List<File>, val hasObb: Boolean = false)

    private fun sources(packageName: String): List<File> {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        return (listOf(info.sourceDir) + (info.splitSourceDirs?.toList() ?: emptyList())).map(::File)
    }

    private fun fileName(packageName: String): String {
        val pm = context.packageManager
        val label = pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString().replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
        val version = runCatching { pm.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
        val ext = if (sources(packageName).size > 1) "apks" else "apk"
        return "$label-$version.$ext"
    }

    /** Total bytes a backup of [packageName] will write. */
    fun size(packageName: String): Long = sources(packageName).sumOf { it.length() }

    private fun write(packageName: String, out: OutputStream, onProgress: (Float) -> Unit) {
        val files = sources(packageName)
        val total = files.sumOf { it.length() }.coerceAtLeast(1)
        var done = 0L
        fun copy(from: File, to: OutputStream) = from.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                to.write(buffer, 0, n)
                done += n
                onProgress(done.toFloat() / total)
            }
        }
        if (files.size == 1) {
            copy(files[0], out)
            return
        }
        // APKs are already compressed: store them as they are (much faster than deflating again).
        ZipOutputStream(out).use { zip ->
            zip.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
            files.forEach { f ->
                zip.putNextEntry(ZipEntry(f.name))
                copy(f, zip)
                zip.closeEntry()
            }
        }
    }

    private fun ensureSpace(dir: File, packageName: String) {
        val need = size(packageName)
        if (dir.usableSpace in 1 until need + 50L * 1024 * 1024) {
            throw IllegalStateException(context.getString(com.apkorbit.store.R.string.backup_no_space))
        }
    }

    /** Saves to Downloads/APKOrbit (app storage if that fails) and returns where it went. */
    suspend fun backup(packageName: String, onProgress: (Float) -> Unit = {}): String = withContext(Dispatchers.IO) {
        val name = fileName(packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, if (name.endsWith(".apk")) APK_MIME else "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/APKOrbit")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("MediaStore refused $name")
                try {
                    resolver.openOutputStream(uri)!!.use { write(packageName, it, onProgress) }
                    resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                "Download/APKOrbit/$name"
            }
            // Some Android builds (and containers) refuse the shared Downloads folder: fall back.
            saved.getOrNull() ?: saveToAppFolder(packageName, name, onProgress)
        } else {
            saveToAppFolder(packageName, name, onProgress)
        }
    }

    private fun saveToAppFolder(packageName: String, name: String, onProgress: (Float) -> Unit): String {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "APKOrbit").apply { mkdirs() }
        ensureSpace(dir, packageName)
        val file = File(dir, name)
        file.outputStream().use { write(packageName, it, onProgress) }
        return file.absolutePath
    }

    /**
     * A share sheet with the app's file. A one-file app is shared straight from where Android
     * keeps it (no copy, instant); a split app is packed into an .apks first.
     */
    suspend fun shareIntent(packageName: String, onProgress: (Float) -> Unit = {}): Intent = withContext(Dispatchers.IO) {
        val files = sources(packageName)
        val name = fileName(packageName)
        val uri = if (files.size == 1) {
            ApkShareProvider.uriFor(context, packageName, name)
        } else {
            val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
            ensureSpace(dir, packageName)
            val file = File(dir, name)
            file.outputStream().use { write(packageName, it, onProgress) }
            FileProvider.getUriForFile(context, context.packageName + ".files", file)
        }
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType(if (files.size == 1) APK_MIME else "application/octet-stream")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TITLE, name)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            null,
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /**
     * Unpacks an `.apk`, `.apks`, `.xapk` or `.apkm` the user picked, ready for the installer.
     * APKs anywhere in the archive are taken (by file name); `.obb` entries are only noted in
     * [Restorable.hasObb], as writing them needs storage access the app does not have.
     */
    suspend fun prepareRestore(uri: Uri): Restorable = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        val raw = File(dir, "picked")
        context.contentResolver.openInputStream(uri)!!.use { input -> raw.outputStream().use { input.copyTo(it) } }
        var hasObb = false
        val apks = if (isZipOfApks(raw)) {
            val out = mutableListOf<File>()
            ZipInputStream(raw.inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.filter { !it.isDirectory }.forEach { entry ->
                    when {
                        isApkEntry(entry.name) -> {
                            val f = File(dir, File(entry.name).name)
                            f.outputStream().use { zip.copyTo(it) }
                            out += f
                        }
                        isObbEntry(entry.name) -> hasObb = true
                    }
                }
            }
            raw.delete()
            out
        } else {
            listOf(File(dir, "base.apk").also { raw.renameTo(it) })
        }
        require(apks.isNotEmpty()) { "No APK inside" }
        val base = apks.firstOrNull { it.name == "base.apk" } ?: apks.first()
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageArchiveInfo(base.absolutePath, 0) ?: error("Not an Android app")
        Restorable(info.packageName, apks, hasObb)
    }

    /** An APK is itself a zip; an .apks/.xapk/.apkm bundle is a zip whose entries (at any depth) are APKs. */
    private fun isZipOfApks(file: File): Boolean = runCatching {
        ZipInputStream(file.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.take(64).any { !it.isDirectory && isApkEntry(it.name) }
        }
    }.getOrDefault(false)

    private fun isApkEntry(name: String) = name.endsWith(".apk", ignoreCase = true)
    private fun isObbEntry(name: String) = name.endsWith(".obb", ignoreCase = true)
}
