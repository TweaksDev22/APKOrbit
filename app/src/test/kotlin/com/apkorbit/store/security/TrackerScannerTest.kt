package com.apkorbit.store.security

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class TrackerScannerTest {

    /** A minimal DEX: header, string ids, type ids and string data; enough for the type list. */
    private fun dex(vararg descriptors: String): ByteArray {
        val headerSize = 0x70
        val n = descriptors.size
        val stringIdsOff = headerSize
        val typeIdsOff = stringIdsOff + n * 4
        var dataOff = typeIdsOff + n * 4
        val data = ByteArrayOutputStream()
        val offsets = descriptors.map { d ->
            val at = dataOff + data.size()
            data.write(d.length) // ULEB128, short strings fit in one byte
            data.write(d.toByteArray())
            data.write(0)
            at
        }
        val buf = ByteBuffer.allocate(dataOff + data.size()).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("dex\n035\u0000".toByteArray())
        buf.putInt(0x38, n); buf.putInt(0x3C, stringIdsOff)
        buf.putInt(0x40, n); buf.putInt(0x44, typeIdsOff)
        offsets.forEachIndexed { i, o -> buf.putInt(stringIdsOff + i * 4, o) }
        (0 until n).forEach { buf.putInt(typeIdsOff + it * 4, it) }
        buf.position(dataOff); buf.put(data.toByteArray())
        return buf.array()
    }

    @Test
    fun readsClassPackagesFromDex() {
        val pkgs = TrackerScanner.classPackages(dex("Lcom/facebook/ads/AdView;", "I", "[Ljava/lang/String;", "Lcom/example/app/Main;", "LTopLevel;"))
        assertEquals(setOf("com.facebook.ads", "com.example.app"), pkgs)
    }

    @Test
    fun matchesWholePackagesOnly() {
        val found = TrackerScanner.match(setOf("com.appsflyer.internal", "io.sentry", "com.adjust.sdkfake", "com.example"))
        assertEquals(listOf("AppsFlyer", "Sentry"), found.map { it.name })
    }

    @Test
    fun scansAnApk() = runBlocking {
        val apk = File.createTempFile("app", ".apk").apply { deleteOnExit() }
        ZipOutputStream(apk.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("classes.dex")); zip.write(dex("Lcom/example/Main;")); zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes2.dex")); zip.write(dex("Lcom/google/firebase/analytics/FirebaseAnalytics;", "Lcom/google/android/gms/ads/AdView;")); zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/notcode.dex")); zip.write(dex("Lcom/applovin/X;")); zip.closeEntry()
        }
        val names = TrackerScanner.scan(listOf(apk)).map { it.name }
        assertEquals(listOf("Google AdMob", "Google Firebase Analytics"), names)
    }

    @Test
    fun brokenFilesFindNothing() = runBlocking {
        assertTrue(TrackerScanner.classPackages(ByteArray(10)).isEmpty())
        assertTrue(TrackerScanner.classPackages(ByteArray(0x80) { 0x7f }).isEmpty())
        val junk = File.createTempFile("junk", ".apk").apply { writeText("not a zip"); deleteOnExit() }
        assertTrue(TrackerScanner.scan(listOf(junk)).isEmpty())
    }
}
