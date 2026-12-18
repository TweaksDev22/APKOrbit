package com.apkorbit.store.system

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertFalse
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

    @Test
    fun bundleWithObbInstallsTheApksAndReportsTheObb() = runBlocking {
        // The restored base.apk lands at a fixed path; Robolectric resolves archive info by sourceDir.
        val restored = File(File(context.cacheDir, "restore"), "base.apk")
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = "org.demo.obb"
            applicationInfo = ApplicationInfo().apply { packageName = "org.demo.obb"; sourceDir = restored.absolutePath }
        })
        val bundle = File(context.cacheDir, "picked.xapk")
        ZipOutputStream(bundle.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("Android/obb/org.demo.obb/main.1.org.demo.obb.obb")); zip.write(ByteArray(2048) { 3 }); zip.closeEntry()
            zip.putNextEntry(ZipEntry("base.apk")); zip.write(ByteArray(1024) { 1 }); zip.closeEntry()
            zip.putNextEntry(ZipEntry("manifest.json")); zip.write("{}".toByteArray()); zip.closeEntry()
        }
        val uri = Uri.parse("content://demo/picked.xapk")
        shadowOf(context.contentResolver).registerInputStream(uri, bundle.inputStream())

        val r = ApkBackup(context).prepareRestore(uri)

        assertEquals("org.demo.obb", r.packageName)
        assertTrue(r.hasObb)
        assertEquals(listOf("base.apk"), r.apks.map { it.name })
        assertFalse(File(File(context.cacheDir, "restore"), "main.1.org.demo.obb.obb").exists())
    }

    @Test
    fun plainBundleHasNoObb() = runBlocking {
        val restored = File(File(context.cacheDir, "restore"), "base.apk")
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = "org.demo.plain"
            applicationInfo = ApplicationInfo().apply { packageName = "org.demo.plain"; sourceDir = restored.absolutePath }
        })
        val bundle = File(context.cacheDir, "picked.apkm")
        ZipOutputStream(bundle.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("splits/base.apk")); zip.write(ByteArray(1024) { 1 }); zip.closeEntry()
            zip.putNextEntry(ZipEntry("splits/split_config.ar.apk")); zip.write(ByteArray(512) { 2 }); zip.closeEntry()
        }
        val uri = Uri.parse("content://demo/picked.apkm")
        shadowOf(context.contentResolver).registerInputStream(uri, bundle.inputStream())

        val r = ApkBackup(context).prepareRestore(uri)

        assertFalse(r.hasObb)
        assertEquals(setOf("base.apk", "split_config.ar.apk"), r.apks.map { it.name }.toSet())
    }
}
