package app.sahab.store.data.accounts

import android.content.Context
import androidx.core.content.edit
import app.sahab.store.data.play.AccountSource
import app.sahab.store.data.play.StoredAccount
import com.aurora.gplayapi.session.AuthenticatedSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Multiple Google accounts, one active. Kept in app-private storage and mirrored in memory,
 * because gplayapi reads the active session before every request.
 *
 * TODO(security): move the AAS tokens to Android Keystore-backed encryption before release.
 */
class AccountStore(context: Context) : AccountSource {

    @Serializable
    private data class Snapshot(val accounts: List<StoredAccount> = emptyList(), val active: String? = null)

    private val prefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val state = MutableStateFlow(load())

    val accounts: StateFlow<List<StoredAccount>> get() = _accounts.asStateFlow()
    private val _accounts = MutableStateFlow(state.value.accounts)

    val active: StateFlow<StoredAccount?> get() = _active.asStateFlow()
    private val _active = MutableStateFlow(state.value.resolveActive())

    /** Set once the user chose "continue without an account" or signed in. */
    var onboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDED, value) }

    override fun currentSession(): AuthenticatedSession? = _active.value?.session

    override suspend fun replaceSession(email: String, session: AuthenticatedSession) = update { s ->
        s.copy(accounts = s.accounts.map { if (it.email == email) it.copy(session = session) else it })
    }

    /** Adds or replaces [account] and makes it the active one. */
    fun add(account: StoredAccount) = update { s ->
        s.copy(accounts = s.accounts.filterNot { it.email == account.email } + account, active = account.email)
    }

    fun switchTo(email: String) = update { s -> if (s.accounts.any { it.email == email }) s.copy(active = email) else s }

    /** Browse anonymously without deleting any account. */
    fun useAnonymous() = update { it.copy(active = null) }

    fun remove(email: String) = update { s ->
        val rest = s.accounts.filterNot { it.email == email }
        s.copy(accounts = rest, active = if (s.active == email) rest.firstOrNull()?.email else s.active)
    }

    @Synchronized
    private fun update(change: (Snapshot) -> Snapshot) {
        val next = change(state.value)
        state.value = next
        _accounts.value = next.accounts
        _active.value = next.resolveActive()
        prefs.edit { putString(KEY_DATA, json.encodeToString(Snapshot.serializer(), next)) }
    }

    private fun Snapshot.resolveActive(): StoredAccount? = accounts.firstOrNull { it.email == active }

    private fun load(): Snapshot = prefs.getString(KEY_DATA, null)
        ?.let { runCatching { json.decodeFromString(Snapshot.serializer(), it) }.getOrNull() }
        ?: Snapshot()

    private companion object {
        const val KEY_DATA = "data"
        const val KEY_ONBOARDED = "onboarded"
    }
}
