package com.apkorbit.store.data.play

import com.aurora.gplayapi.session.AuthenticatedSession
import kotlinx.serialization.Serializable

/**
 * One Google account, picked from microG. When microG could issue the Play token itself,
 * [aasToken] is null and microG is asked again on expiry. Stock microG cannot (Google only
 * gives Play tokens to Google-signed apps), so the user confirms the account once on Google's
 * page and [aasToken], a long-lived master token, renews the session from then on.
 */
@Serializable
data class StoredAccount(
    val email: String,
    val session: AuthenticatedSession,
    val aasToken: String? = null,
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
