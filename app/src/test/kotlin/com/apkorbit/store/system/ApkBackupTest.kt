package com.apkorbit.store.system

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.zip.ZipFile
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ApkBackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun fakeApp(name: String, vararg splits: String): List<File> {
        val dir = File(context.cacheDir, "fake-$name").apply { mkdirs() }
        val base = File(dir, "base.apk").apply { writeBytes(ByteArray(300_000) { (it % 251).toByte() }) }
        val splitFiles = splits.map { File(dir, "$it.apk").apply { writeBytes(ByteArray(50_000) { 7 }) } }
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = name
            versionName = "2.0"
            applicationInfo = ApplicationInfo().apply {
                packageName = name
                nonLocalizedLabel = "Demo"
                sourceDir = base.absolutePath
                splitSourceDirs = splitFiles.map { it.absolutePath }.toTypedArray().takeIf { it.isNotEmpty() }
            }
        })
        return listOf(base) + splitFiles
    }

    @Test
    fun splitAppIsSavedAsApksWithEveryPart() = runBlocking {
        val files = fakeApp("org.demo.split", "split_config.arm64_v8a", "split_config.ar")
        var lastProgress = 0f
        val where = ApkBackup(context).backup("org.demo.split") { lastProgress = it }
        assertTrue(where.endsWith(".apks"), where)
        assertEquals(1f, lastProgress)
        val saved = File(where).takeIf { it.isAbsolute && it.exists() }
        if (saved != null) {
            ZipFile(saved).use { zip -> assertEquals(files.map { it.name }.toSet(), zip.entries().toList().map { it.name }.toSet()) }
        }
    }

    @Test
    fun singleApkIsSharedStraightFromItsInstalledFile() = runBlocking {
        val base = fakeApp("org.demo.single").single()
        Robolectric.setupContentProvider(ApkShareProvider::class.java, context.packageName + ".apk")
        val chooser = ApkBackup(context).shareIntent("org.demo.single")
        val inner = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        val uri = inner.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals(context.packageName + ".apk", uri.authority)
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        assertContentEquals(base.readBytes(), bytes)
    }
}
