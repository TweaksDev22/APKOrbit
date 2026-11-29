package app.sahab.store.data.play

import com.aurora.gplayapi.session.AuthenticatedSession
import kotlinx.serialization.Serializable

/**
 * One signed-in Google account. The AAS token is long-lived and lets us mint a fresh
 * [session] when Play rejects the old one, without asking the user to sign in again.
 */
@Serializable
data class StoredAccount(
    val email: String,
    val aasToken: String,
    val session: AuthenticatedSession,
) {
    val displayName: String get() = session.userProfile?.name?.ifBlank { null } ?: email
    val avatarUrl: String get() = session.userProfile?.artwork?.url.orEmpty()
}

/**
 * What [PlayStoreRepository] needs from the account layer. [currentSession] is called before
 * every Play request, so it must only read memory (gplayapi's AuthSessionSource contract).
 */
interface AccountSource {
    fun currentSession(): AuthenticatedSession?

    /** Called after a fresh session was minted for [email]; persist it. */
    suspend fun replaceSession(email: String, session: AuthenticatedSession)
}
