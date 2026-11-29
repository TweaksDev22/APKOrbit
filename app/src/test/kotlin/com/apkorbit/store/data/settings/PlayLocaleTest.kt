package com.apkorbit.store.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ar-rAE")
class PlayLocaleTest {
    @Test
    fun playLocaleKeepsTheDeviceCountryWhateverTheLanguage() {
        val settings = AppSettings(ApplicationProvider.getApplicationContext<Context>())
        settings.language = AppLanguage.ENGLISH
        val locale = settings.playLocale()
        assertEquals("en", locale.language)
        assertTrue(locale.country.isNotBlank(), "country must never be empty")
        settings.language = AppLanguage.ARABIC
        assertEquals("ar", settings.playLocale().language)
        assertEquals(locale.country, settings.playLocale().country)
    }
}
