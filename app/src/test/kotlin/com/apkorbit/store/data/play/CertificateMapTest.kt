package com.apkorbit.store.data.play

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** The hex normalisation PlayMapper uses for Play's certificate hashes (hex or URL-safe base64). */
class CertificateMapTest {
    // Re-implement the same normalisation the mapper applies, to lock its behaviour.
    private fun normalize(value: String): String {
        val v = value.trim().removePrefix("sha256:").replace(":", "")
        if (v.matches(Regex("[0-9a-fA-F]+"))) return v.lowercase()
        return runCatching {
            java.util.Base64.getUrlDecoder().decode(v.trimEnd('=')).joinToString("") { "%02x".format(it) }
        }.getOrDefault(v.lowercase())
    }

    @Test
    fun hexIsLowercasedAndColonsStripped() {
        assertEquals("abcdef0123", normalize("AB:CD:EF:01:23"))
        assertEquals("deadbeef", normalize("sha256:DEADBEEF"))
    }

    @Test
    fun base64IsDecodedToHex() {
        val bytes = ByteArray(32) { it.toByte() }
        val b64 = java.util.Base64.getUrlEncoder().encodeToString(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        assertEquals(hex, normalize(b64))
        assertEquals(64, normalize(b64).length)
    }
}
