package com.apkorbit.store.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.system.IconSwitcher
import com.apkorbit.store.ui.theme.ThemeChoice
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconDeferTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun choosingAThemeDoesNotTouchTheIconUntilTheUserLeaves() {
        IconSwitcher.apply(context, ThemeChoice.ORBIT)
        IconSwitcher.request(context, ThemeChoice.SUNSET)
        assertEquals(ThemeChoice.ORBIT, IconSwitcher.current(context), "unchanged while the app is in use")
        IconSwitcher.applyPending(context)
        assertEquals(ThemeChoice.SUNSET, IconSwitcher.current(context))
        IconSwitcher.applyPending(context) // nothing pending: no change, no crash
        assertEquals(ThemeChoice.SUNSET, IconSwitcher.current(context))
    }
}
