package com.apkorbit.store.notify

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class NotifierTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    @Test
    fun oneOngoingNotificationForOneOrManyDownloads() {
        val notifier = Notifier(context)
        notifier.progress("a.b", "Warpath", 0.18f, installing = false, update = false, detail = "323 MB / 1.8 GB")
        val single = notifier.ongoing()
        assertTrue("Warpath" in title(single), title(single))
        assertEquals(18, single.extras.getInt(Notification.EXTRA_PROGRESS))

        notifier.progress("c.d", "Telegram", 0.5f, installing = false, update = true)
        val many = notifier.ongoing()
        assertTrue(title(many).startsWith("2"), title(many))

        notifier.cancel("a.b")
        assertTrue("Telegram" in title(notifier.ongoing()), "back to the single layout")
    }
}
