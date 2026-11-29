package com.apkorbit.store.ui

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.ui.components.OrbitProgressBar
import com.apkorbit.store.ui.components.OrbitProgressRing
import com.apkorbit.store.ui.components.formatBytes
import com.apkorbit.store.ui.components.formatDuration
import com.apkorbit.store.ui.screens.AccountScreen
import com.apkorbit.store.ui.theme.OrbitBackground
import com.apkorbit.store.ui.theme.OrbitTheme
import com.apkorbit.store.ui.theme.ThemeChoice
import com.apkorbit.store.ui.theme.ThemeState
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.model.UserProfile
import com.aurora.gplayapi.session.AuthenticatedSession
import java.io.File
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders key pieces of the design in several themes and saves them to build/screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ar-w411dp-h891dp-xxhdpi")
class ShowcaseTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun progressInThemes() {
        compose.mainClock.autoAdvance = false // the bars animate forever
        var theme = ThemeChoice.ORBIT
        compose.setContent {
            ThemeState.choice = theme
            OrbitTheme {
                OrbitBackground {
                    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        OrbitProgressBar(
                            0.63f,
                            "${formatBytes(50_540_000)} / ${formatBytes(80_216_000)}",
                            "${formatBytes(6_710_000)}/ث · متبقٍ ${formatDuration(4)}",
                            onCancel = {},
                        )
                        OrbitProgressBar(null, "جارٍ التحضير…", null, onCancel = {})
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            OrbitProgressRing(0.25f)
                            OrbitProgressRing(0.72f)
                            OrbitProgressRing(null)
                        }
                    }
                }
            }
        }
        listOf(ThemeChoice.ORBIT, ThemeChoice.AURORA, ThemeChoice.SUNSET, ThemeChoice.DAYLIGHT).forEach {
            theme = it
            ThemeState.choice = it
            compose.mainClock.advanceTimeBy(900)
            save(compose.activity, "progress-${it.name.lowercase()}.png")
        }
        ThemeState.choice = ThemeChoice.ORBIT
    }

    @Test
    fun accountScreenInThemes() {
        val app = compose.activity.application as OrbitApp
        app.graph.accounts.add(
            StoredAccount(
                email = "tweaks.dev@gmail.com",
                session = AuthenticatedSession(
                    email = "tweaks.dev@gmail.com", authToken = "x", device = DeviceRegistry.default, locale = Locale.US,
                    gsfId = "1", deviceConfigToken = "", checkinConsistencyToken = "",
                    userProfile = UserProfile(name = "TweaksDev22"),
                ),
            ),
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalGraph provides app.graph) {
                OrbitTheme { OrbitBackground { AccountScreen(onAddAccount = {}, contentPadding = PaddingValues()) } }
            }
        }
        listOf(ThemeChoice.ORBIT, ThemeChoice.DAYLIGHT).forEach {
            compose.runOnUiThread { ThemeState.choice = it }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(500)
            save(compose.activity, "account-${it.name.lowercase()}.png")
        }
        ThemeState.choice = ThemeChoice.ORBIT
    }

    private fun save(activity: Activity, name: String) {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots").apply { mkdirs() }.resolve(name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
