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

    data class Restorable(val packageName: String, val apks: List<File>)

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

    private fun write(packageName: String, out: OutputStream) {
        val files = sources(packageName)
        if (files.size == 1) {
            files[0].inputStream().use { it.copyTo(out) }
            return
        }
        ZipOutputStream(out).use { zip ->
            files.forEach { f ->
                zip.putNextEntry(ZipEntry(if (f.name == "base.apk") "base.apk" else f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Saves to Downloads/APKOrbit and returns the shown path. */
    suspend fun backup(packageName: String): String = withContext(Dispatchers.IO) {
        val name = fileName(packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/APKOrbit")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Cannot create $name")
            context.contentResolver.openOutputStream(uri)!!.use { write(packageName, it) }
            "Download/APKOrbit/$name"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "APKOrbit").apply { mkdirs() }
            File(dir, name).outputStream().use { write(packageName, it) }
            File(dir, name).absolutePath
        }
    }

    /** A share sheet with the app's file. */
    suspend fun shareIntent(packageName: String): Intent = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
        val file = File(dir, fileName(packageName))
        file.outputStream().use { write(packageName, it) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("application/vnd.android.package-archive")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            null,
        )
    }

    /** Unpacks an `.apk`, `.apks` or `.xapk` the user picked, ready for the installer. */
    suspend fun prepareRestore(uri: Uri): Restorable = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        val raw = File(dir, "picked")
        context.contentResolver.openInputStream(uri)!!.use { input -> raw.outputStream().use { input.copyTo(it) } }
        val apks = if (isZipOfApks(raw)) {
            val out = mutableListOf<File>()
            ZipInputStream(raw.inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.filter { !it.isDirectory && it.name.endsWith(".apk") }.forEach { entry ->
                    val f = File(dir, File(entry.name).name)
                    f.outputStream().use { zip.copyTo(it) }
                    out += f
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
        Restorable(info.packageName, apks)
    }

    /** An APK is itself a zip; an .apks bundle is a zip whose entries are APKs. */
    private fun isZipOfApks(file: File): Boolean = runCatching {
        ZipInputStream(file.inputStream()).use { zip ->
            generateSequence { zip.nextEntry }.take(64).any { it.name.endsWith(".apk") }
        }
    }.getOrDefault(false)
}
