package com.apkorbit.store.ui

import android.app.Activity
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.MainActivity
import com.apkorbit.store.microg.MicrogAccounts
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Launches the real app on a fresh device. With no account it must open on the sign-in screen:
 * asking for microG when it is missing, offering Google accounts when it is there.
 * Screenshots land in app/build/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ar-w411dp-h891dp-xxhdpi")
class LaunchTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun withoutMicrogAsksToInstallIt() {
        launch { activity ->
            screenshot(activity, "sign-in-no-microg.png")
            compose.onNodeWithText("APKOrbit").assertExists() // exactly one: the splash is gone
            compose.onNodeWithText("microG غير مثبّت").assertExists()
            compose.onNodeWithText("تنزيل microG").assertExists()
            screenshot(activity, "sign-in-no-microg.png")
        }
    }

    @Test
    fun withMicrogOffersGoogleAccounts() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        shadowOf(context.packageManager).installPackage(PackageInfo().apply { packageName = MicrogAccounts.GMS_PACKAGE })
        launch { activity ->
            compose.onNodeWithText("اختيار حساب Google").assertExists()
            compose.onNodeWithText("إضافة حساب Google جديد").assertExists()
            screenshot(activity, "sign-in.png")
        }
    }

    @Test
    fun rendersLauncherIcon() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val icon = context.getDrawable(com.apkorbit.store.R.mipmap.ic_launcher)!!
        val bitmap = Bitmap.createBitmap(432, 432, Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 432, 432)
        icon.draw(Canvas(bitmap))
        File("build/screenshots").apply { mkdirs() }.resolve("icon.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun launch(block: (Activity) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            compose.mainClock.advanceTimeBy(2500) // past the opening animation
            compose.waitForIdle()
            scenario.onActivity { block(it) }
        }
    }

    private fun screenshot(activity: Activity, name: String) {
        val dir = File("build/screenshots").apply { mkdirs() }
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
