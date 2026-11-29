package com.apkorbit.store.ui

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.notify.UpdateCheckWorker
import com.apkorbit.store.system.IconSwitcher
import com.apkorbit.store.ui.theme.ThemeChoice
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "xxhdpi")
class IconAndPriceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun exactlyOneLauncherIconMatchesTheTheme() {
        ThemeChoice.entries.forEach { theme ->
            IconSwitcher.apply(context, theme)
            assertEquals(theme, IconSwitcher.current(context))
            val enabled = ThemeChoice.entries.filter {
                context.packageManager.getComponentEnabledSetting(IconSwitcher.alias(context, it)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            assertEquals(listOf(theme), enabled)
        }
    }

    @Test
    fun priceDropsAreDetectedFromDisplayStrings() {
        assertTrue(UpdateCheckWorker.cheaper("US$2.99", "US$4.99"))
        assertTrue(UpdateCheckWorker.cheaper("0", "4,99 €"))
        assertFalse(UpdateCheckWorker.cheaper("US$4.99", "US$2.99"))
        assertFalse(UpdateCheckWorker.cheaper("US$4.99", "US$4.99"))
    }

    @Test
    fun rendersTheWidget() {
        val app = context as com.apkorbit.store.OrbitApp
        app.graph.local.saveUpdates(
            listOf("WhatsApp", "Telegram", "Spotify", "Chrome").mapIndexed { i, n ->
                com.apkorbit.store.data.play.AppUpdate(com.apkorbit.store.data.play.AppSummary("p$i", n, "", "", 0f, true, ""), 1, 2, "2", 1, 0, "")
            },
        )
        val m = AppWidgetManagerHelper.views(context)
        val host = android.widget.FrameLayout(context)
        val view = m.apply(context, host)
        val w = 1080; val h = 560
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w + 80, h + 80, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF2B3A55.toInt())
        canvas.translate(40f, 40f)
        view.draw(canvas)
        File("build/screenshots").apply { mkdirs() }.resolve("widget.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun rendersEveryThemedIcon() {
        val names = listOf("orbit", "dark", "aurora", "ocean", "sunset", "daylight")
        val size = 288
        val sheet = Bitmap.createBitmap(size * 3 + 40, size * 2 + 30, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(0xFF20232B.toInt())
        names.forEachIndexed { i, name ->
            val id = context.resources.getIdentifier("ic_launcher_$name", "mipmap", context.packageName)
            val icon = context.getDrawable(id)!!
            val x = 10 + (i % 3) * (size + 10)
            val y = 10 + (i / 3) * (size + 10)
            icon.setBounds(x, y, x + size, y + size)
            icon.draw(canvas)
        }
        File("build/screenshots").apply { mkdirs() }.resolve("icons.png").outputStream().use {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
