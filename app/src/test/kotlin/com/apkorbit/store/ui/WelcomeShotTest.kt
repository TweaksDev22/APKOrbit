package com.apkorbit.store.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.ui.screens.WelcomeScreen
import com.apkorbit.store.ui.theme.OrbitBackground
import com.apkorbit.store.ui.theme.OrbitTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ar-w411dp-h891dp-xxhdpi")
class WelcomeShotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun firstRunGuide() {
        val app = compose.activity.application as OrbitApp
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides app.graph) {
                OrbitTheme { OrbitBackground { WelcomeScreen(onDone = {}) } }
            }
        }
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots").apply { mkdirs() }.resolve("welcome.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
