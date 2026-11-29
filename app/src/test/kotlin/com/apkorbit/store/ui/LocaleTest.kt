package com.apkorbit.store.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.R
import com.apkorbit.store.data.settings.AppLanguage
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Each shipped language resolves its own translation, and the default falls back to English. */
@RunWith(RobolectricTestRunner::class)
class LocaleTest {
    @Test
    fun everyLanguageHasItsStrings() {
        val expected = mapOf(
            AppLanguage.ARABIC to "اكتشف",
            AppLanguage.ENGLISH to "Discover",
            AppLanguage.FRENCH to "Découvrir",
            AppLanguage.TURKISH to "Keşfet",
            AppLanguage.SPANISH to "Descubrir",
        )
        expected.forEach { (language, word) ->
            RuntimeEnvironment.setQualifiers(language.tag)
            val context = ApplicationProvider.getApplicationContext<Context>()
            assertEquals(word, context.getString(R.string.nav_discover), language.name)
        }
        RuntimeEnvironment.setQualifiers("de")
        assertEquals("Discover", ApplicationProvider.getApplicationContext<Context>().getString(R.string.nav_discover))
    }
}
