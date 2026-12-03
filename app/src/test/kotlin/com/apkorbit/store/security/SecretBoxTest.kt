package com.apkorbit.store.security

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The real Keystore round-trip runs on a device. Here we pin the behaviour the rest of the app
 * relies on: the "sealed" marker, and that a seal failure (no Keystore) is reported as null so
 * the caller can fall back to plain text instead of crashing.
 */
@RunWith(RobolectricTestRunner::class)
class SecretBoxTest {

    @Test
    fun recognisesSealedText() {
        assertTrue(SecretBox.isSealed("v1:anything"))
        assertFalse(SecretBox.isSealed("plain json"))
        assertFalse(SecretBox.isSealed(""))
    }

    @Test
    fun sealEitherEncryptsOrReportsNoKeystore() {
        val sealed = SecretBox.seal("my secret session")
        if (sealed == null) return // no Keystore on this runner: the documented fallback
        assertTrue(SecretBox.isSealed(sealed))
        assertFalse("my secret session" in sealed, "the plaintext must not be visible")
        assertEquals("my secret session", SecretBox.open(sealed))
    }

    @Test
    fun openReturnsNullForGarbageInsteadOfThrowing() {
        assertNull(SecretBox.open("v1:not-valid-base64-%%%"))
        assertNull(SecretBox.open("v1:"))
    }
}
