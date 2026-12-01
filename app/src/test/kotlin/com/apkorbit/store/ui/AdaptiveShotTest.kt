package com.apkorbit.store.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.ui.theme.OrbitTheme
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.model.UserProfile
import com.aurora.gplayapi.session.AuthenticatedSession
import java.io.File
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app on a small phone with huge text, a phone, a phone sideways, a foldable and a tablet. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveShotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test @Config(qualifiers = "ar-w320dp-h640dp-xhdpi")
    fun smallPhoneLargeText() {
        RuntimeEnvironment.setFontScale(2f)
        shot("size-small-phone-big-text.png")
    }

    @Test @Config(qualifiers = "ar-w411dp-h891dp-xxhdpi")
    fun phone() = shot("size-phone.png")

    @Test @Config(qualifiers = "ar-w891dp-h411dp-land-xxhdpi")
    fun phoneLandscape() = shot("size-phone-landscape.png")

    @Test @Config(qualifiers = "ar-w700dp-h840dp-xhdpi")
    fun foldableOpenWithHinge() {
        val widthPx = (700 * 2)
        shot("size-foldable.png", Hinge(widthPx / 2, widthPx / 2))
    }

    @Test @Config(qualifiers = "ar-w1280dp-h800dp-land-mdpi")
    fun tablet() = shot("size-tablet.png")

    @Test
    fun layoutRules() {
        val phone = OrbitLayout.from(411, 891, 1f, null, 1233, 3f)
        assertFalse(phone.rail); assertFalse(phone.twoPane); assertEquals(1, phone.columns(340, max = 3))
        val land = OrbitLayout.from(891, 411, 1f, null, 2673, 3f)
        assertTrue(land.rail); assertTrue(land.twoPane)
        val medium = OrbitLayout.from(700, 840, 1f, null, 1400, 2f)
        assertTrue(medium.rail); assertFalse(medium.twoPane); assertEquals(1, medium.columns(340, max = 3))
        val tablet = OrbitLayout.from(1280, 800, 1f, null, 1280, 1f)
        assertTrue(tablet.twoPane)
        val fold = OrbitLayout.from(700, 840, 1f, Hinge(700, 700), 1400, 2f)
        assertTrue(fold.twoPane); assertEquals(0.5f, fold.listFraction)
        assertTrue(OrbitLayout.from(320, 640, 2f, null, 640, 2f).largeText)
    }

    private fun shot(name: String, hinge: Hinge? = null) {
        val app = compose.activity.application as OrbitApp
        app.graph.settings.onboardingDone = true
        app.graph.settings.lastSeenVersion = app.graph.selfUpdate.currentVersion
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
            CompositionLocalProvider(LocalGraph provides app.graph) {
                OrbitTheme { OrbitNavHost(flowOf(Routes.SEARCH_LINK), hinge) }
            }
        }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/screenshots").apply { mkdirs() }.resolve(name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
