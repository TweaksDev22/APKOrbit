package com.apkorbit.store.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.ui.screens.SettingsScreen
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
@Config(qualifiers = "ar-w411dp-h2300dp-xxhdpi")
class SettingsShotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun settingsAreGroupedInSections() {
        val app = compose.activity.application as OrbitApp
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides app.graph) {
                OrbitTheme { OrbitBackground { SettingsScreen(onBack = {}) } }
            }
        }
        compose.waitForIdle()
        listOf("المظهر", "التحديثات والتنزيلات", "الإشعارات والتفاعل", "الدفع").forEach { compose.onNodeWithText(it).assertExists() }
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots").apply { mkdirs() }.resolve("settings.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }
}
