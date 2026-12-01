package com.apkorbit.store.data.accounts

import android.content.Context
import androidx.core.content.edit
import com.apkorbit.store.data.play.AccountSource
import com.apkorbit.store.data.play.StoredAccount
import com.apkorbit.store.security.SecretBox
import com.aurora.gplayapi.session.AuthenticatedSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The microG accounts the user has signed into APKOrbit with, one active. Only Play sessions are
 * kept here (the credentials stay in microG), mirrored in memory because gplayapi reads the
 * active session before every request.
 */
class AccountStore(context: Context) : AccountSource {

    @Serializable
    private data class Snapshot(val accounts: List<StoredAccount> = emptyList(), val active: String? = null)

    private val prefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private var snapshot = load()

    private val _accounts = MutableStateFlow(snapshot.accounts)
    val accounts: StateFlow<List<StoredAccount>> = _accounts.asStateFlow()

    private val _active = MutableStateFlow(snapshot.resolveActive())
    val active: StateFlow<StoredAccount?> = _active.asStateFlow()

    override fun currentSession(): AuthenticatedSession? = _active.value?.session

    override suspend fun replaceSession(email: String, session: AuthenticatedSession) = update { s ->
        s.copy(accounts = s.accounts.map { if (it.email == email) it.copy(session = session) else it })
    }

    /** Adds or replaces [account] and makes it the active one. */
    fun add(account: StoredAccount) = update { s ->
        s.copy(accounts = s.accounts.filterNot { it.email == account.email } + account, active = account.email)
    }

    fun switchTo(email: String) = update { s -> if (s.accounts.any { it.email == email }) s.copy(active = email) else s }

    /** Signs the account out of APKOrbit only; it stays in microG. */
    fun remove(email: String) = update { s ->
        val rest = s.accounts.filterNot { it.email == email }
        s.copy(accounts = rest, active = if (s.active == email) rest.firstOrNull()?.email else s.active)
    }

    @Synchronized
    private fun update(change: (Snapshot) -> Snapshot) {
        val next = change(snapshot)
        snapshot = next
        _accounts.value = next.accounts
        _active.value = next.resolveActive()
        persist(next)
    }

    /** Sessions are sealed with a Keystore key; plain only where the device has no Keystore. */
    private fun persist(s: Snapshot) {
        val plain = json.encodeToString(Snapshot.serializer(), s)
        prefs.edit { putString(KEY_DATA, SecretBox.seal(plain) ?: plain) }
    }

    private fun Snapshot.resolveActive(): StoredAccount? = accounts.firstOrNull { it.email == active }

    private fun load(): Snapshot {
        val stored = prefs.getString(KEY_DATA, null) ?: return Snapshot()
        // A sealed copy that cannot be opened (key lost) means signing in again, never a crash.
        val plain = if (SecretBox.isSealed(stored)) SecretBox.open(stored) ?: return Snapshot() else stored
        val snapshot = runCatching { json.decodeFromString(Snapshot.serializer(), plain) }.getOrNull() ?: return Snapshot()
        // Seal what older versions kept in plain text.
        if (!SecretBox.isSealed(stored)) persist(snapshot)
        return snapshot
    }

    private companion object {
        const val KEY_DATA = "data"
    }
}
