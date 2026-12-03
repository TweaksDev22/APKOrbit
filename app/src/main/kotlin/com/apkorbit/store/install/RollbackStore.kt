package com.apkorbit.store.install

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the APKs of the version an update replaced, one version per app, so the user can go back
 * if the update misbehaves. Lives in app storage; removed when the app is rolled back or deleted.
 */
class RollbackStore(private val context: Context) {

    data class Saved(val versionName: String, val versionCode: Long, val apks: List<File>, val sizeBytes: Long)

    private val root get() = File(context.filesDir, "rollback")

    suspend fun save(packageName: String) = withContext(Dispatchers.IO) {
        runCatching {
            val pm = context.packageManager
            val info = pm.getPackageInfo(packageName, 0)
            val app = info.applicationInfo ?: return@runCatching
            val dir = File(root, packageName).apply { deleteRecursively(); mkdirs() }
            val sources = listOf(app.sourceDir) + (app.splitSourceDirs?.toList() ?: emptyList())
            sources.forEach { File(it).copyTo(File(dir, File(it).name), overwrite = true) }
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
            File(dir, VERSION).writeText("${info.versionName.orEmpty()}\n$code")
        }
    }

    fun saved(packageName: String): Saved? {
        val dir = File(root, packageName)
        val meta = File(dir, VERSION).takeIf { it.exists() }?.readLines() ?: return null
        val apks = dir.listFiles { f -> f.name.endsWith(".apk") }?.sortedBy { if (it.name == "base.apk") 0 else 1 }.orEmpty()
        if (apks.isEmpty()) return null
        return Saved(meta.getOrElse(0) { "" }, meta.getOrNull(1)?.toLongOrNull() ?: 0, apks, apks.sumOf { it.length() })
    }

    /** Space used by all saved versions. */
    fun totalBytes(): Long = root.walkBottomUp().filter { it.isFile }.sumOf { it.length() }

    fun deleteAll() {
        root.deleteRecursively()
    }

    fun delete(packageName: String) {
        File(root, packageName).deleteRecursively()
    }

    private companion object {
        const val VERSION = "version.txt"
    }
}
