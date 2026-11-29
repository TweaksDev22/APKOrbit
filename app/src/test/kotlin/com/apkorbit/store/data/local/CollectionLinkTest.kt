package com.apkorbit.store.data.local

import android.net.Uri
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CollectionLinkTest {
    @Test
    fun shareLinkRoundTrips() {
        val c = AppCollection("1", "ألعاب أجرّبها & more", listOf("com.a.b", "org.c_d"))
        val back = AppCollection.fromLink(Uri.parse(c.shareLink()))!!
        assertEquals(c.name, back.name)
        assertEquals(c.packages, back.packages)
    }

    @Test
    fun rejectsJunk() {
        assertNull(AppCollection.fromLink(Uri.parse("https://example.com/collection?name=x")))
        val cleaned = AppCollection.fromLink(Uri.parse("apkorbit://collection?name=x&apps=ok.pkg,bad%20pkg,../etc"))!!
        assertEquals(listOf("ok.pkg"), cleaned.packages)
    }
}
