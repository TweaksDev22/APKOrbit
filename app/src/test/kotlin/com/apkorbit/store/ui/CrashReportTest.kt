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
        File(context.filesDir, "last_crash.txt").writeText("java.lang.IllegalStateException: boom")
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
            }
        }
        File(context.filesDir, "last_crash.txt").delete()
        assertFalse(CrashReport.pending(context))
    }
}
