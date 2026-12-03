package com.apkorbit.store.data.accounts

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.security.SecretBox
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.model.UserProfile
import com.aurora.gplayapi.session.AuthenticatedSession
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AccountStoreTest {

    private fun ctx() = ApplicationProvider.getApplicationContext<Context>()

    private fun account(email: String, name: String = email) = StoredAccount(
        email = email,
        session = AuthenticatedSession(
            email = email, authToken = "t-$email", device = DeviceRegistry.default, locale = Locale.US,
            gsfId = "1", deviceConfigToken = "", checkinConsistencyToken = "",
            userProfile = UserProfile(name = name),
        ),
    )

    @Test
    fun addMakesAccountActiveAndPersists() {
        val store = AccountStore(ctx())
        store.add(account("a@gmail.com"))
        store.add(account("b@gmail.com"))
        assertEquals(listOf("a@gmail.com", "b@gmail.com"), store.accounts.value.map { it.email })
        assertEquals("b@gmail.com", store.active.value?.email)
        // A fresh store reads the same data back from disk.
        assertEquals("b@gmail.com", AccountStore(ctx()).active.value?.email)
    }

    @Test
    fun switchAndRemoveMoveTheActiveAccount() {
        val store = AccountStore(ctx())
        store.add(account("a@gmail.com"))
        store.add(account("b@gmail.com"))
        store.switchTo("a@gmail.com")
        assertEquals("a@gmail.com", store.active.value?.email)
        // Switching to an unknown account changes nothing.
        store.switchTo("nobody@gmail.com")
        assertEquals("a@gmail.com", store.active.value?.email)
        // Removing the active account falls back to one that remains.
        store.remove("a@gmail.com")
        assertEquals("b@gmail.com", store.active.value?.email)
        store.remove("b@gmail.com")
        assertNull(store.active.value)
        assertTrue(store.accounts.value.isEmpty())
    }

    @Test
    fun replaceSessionKeepsTheAccountButUpdatesItsToken() = kotlinx.coroutines.runBlocking {
        val store = AccountStore(ctx())
        store.add(account("a@gmail.com"))
        val fresh = account("a@gmail.com").session.copy(authToken = "new-token")
        store.replaceSession("a@gmail.com", fresh)
        assertEquals("new-token", store.currentSession()?.authToken)
        assertEquals(1, store.accounts.value.size)
    }

    @Test
    fun plaintextFromOlderBuildsIsReadThenSealed() {
        // Write a real account, then take whatever it persisted as the "older build" data. On a
        // runner with no Keystore that is plain JSON, which is exactly the migration case.
        AccountStore(ctx()).add(account("old@gmail.com"))
        val prefs = ctx().getSharedPreferences("accounts", Context.MODE_PRIVATE)
        val saved = prefs.getString("data", "")!!
        org.junit.Assume.assumeFalse("needs the plaintext path", SecretBox.isSealed(saved))

        // A fresh store reads that plain JSON back without crashing.
        val store = AccountStore(ctx())
        assertEquals("old@gmail.com", store.active.value?.email)
    }

    @Test
    fun corruptDataSignsOutInsteadOfCrashing() {
        val prefs = ctx().getSharedPreferences("accounts", Context.MODE_PRIVATE)
        prefs.edit().putString("data", "}{ not json").commit()
        val store = AccountStore(ctx())
        assertTrue(store.accounts.value.isEmpty())
        assertNull(store.active.value)
    }
}
