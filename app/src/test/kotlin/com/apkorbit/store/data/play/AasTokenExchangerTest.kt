package com.apkorbit.store.data.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient

class AasTokenExchangerTest {

    @Test
    fun parseKeepsEqualsInsideValues() {
        val parsed = AasTokenExchanger.parse("Token=aas_et/abc==\nEmail=a@b.com\n\nbroken line")
        assertEquals("aas_et/abc==", parsed["Token"])
        assertEquals("a@b.com", parsed["Email"])
        assertEquals(2, parsed.size)
    }

    @Test
    fun exchangeSendsOauthTokenAndReturnsMasterToken() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().body("SID=x\nToken=aas_et/MASTER==\nservices=ac2dm").build())
            server.start()
            val exchanger = AasTokenExchanger(OkHttpClient(), server.url("/auth").toString())

            val token = exchanger.exchange("me@example.com", "oauth2_4/COOKIE")

            assertEquals("aas_et/MASTER==", token)
            val body = server.takeRequest().body!!.utf8()
            assertTrue("Token=oauth2_4%2FCOOKIE" in body, body)
            assertTrue("service=ac2dm" in body, body)
            assertTrue("Email=me%40example.com" in body, body)
        }
    }

    @Test
    fun exchangeReportsGoogleError() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse.Builder().code(403).body("Error=BadAuthentication").build())
            server.start()
            val exchanger = AasTokenExchanger(OkHttpClient(), server.url("/auth").toString())

            val error = assertFailsWith<StoreError.SignInFailed> { exchanger.exchange("me@example.com", "bad") }
            assertEquals("BadAuthentication", error.message)
        }
    }
}
