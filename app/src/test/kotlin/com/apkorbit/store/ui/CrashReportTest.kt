package com.apkorbit.store.ui

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.MainActivity
import com.apkorbit.store.system.CrashReport
import java.io.File
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ar")
class CrashReportTest {
    @Test
    fun savedCrashIsShownInsteadOfTheApp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        File(context.filesDir, "last_crash.txt").writeText("APKOrbit $version · test\njava.lang.IllegalStateException: boom")
        assertTrue(CrashReport.pending(context))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
                fun texts(v: android.view.View): List<String> = when (v) {
                    is android.widget.TextView -> listOf(v.text.toString())
                    is android.view.ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
                    else -> emptyList()
                }
                val all = texts(root)
                assertTrue(all.any { "boom" in it }, all.toString())
                assertTrue(all.any { it == "نسخ" }, all.toString())
                assertTrue(all.any { it == "إبلاغ على GitHub" }, all.toString())
            }
        }
        // Shown once: already gone, even though no button was pressed.
        assertFalse(CrashReport.pending(context))
    }

    @Test
    fun reportFromAnOlderVersionIsDropped() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        File(context.filesDir, "last_crash.txt").writeText("APKOrbit 0.0.1 · old\nboom")
        assertFalse(CrashReport.pending(context))
        assertFalse(File(context.filesDir, "last_crash.txt").exists())
    }

    @Test
    fun reportOpensAFilledInGitHubIssue() {
        val trace = (1..200).joinToString("\n") { "    at com.example.Frame$it(Frame.kt:$it)" }
        val report = "APKOrbit 0.17.0 · Android 16 (API 36) · HUAWEI VOL-AL00\nThread: main\n\n" +
            "java.lang.IllegalStateException: boom\n$trace"
        val url = CrashReport.issueUrl(report, "0.17.0")
        assertTrue(url.toString().startsWith("https://github.com/TweaksDev22/APKOrbit/issues/new"))
        kotlin.test.assertEquals("bug_report.yml", url.getQueryParameter("template"))
        kotlin.test.assertEquals("[Crash] 0.17.0: java.lang.IllegalStateException: boom", url.getQueryParameter("title"))
        kotlin.test.assertEquals("APKOrbit 0.17.0 · Android 16 (API 36) · HUAWEI VOL-AL00", url.getQueryParameter("device"))
        val what = url.getQueryParameter("what")!!
        assertTrue(what.startsWith("Thread: main"), what)
        assertTrue("Frame1(" in what && "Frame150(" !in what, "long traces are cut")
        assertTrue(url.toString().length < 8000, "link stays short enough: ${url.toString().length}")
    }
}
