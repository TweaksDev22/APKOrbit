package com.apkorbit.store.data.play

import com.aurora.gplayapi.session.AuthenticatedSession
import kotlinx.serialization.Serializable

/**
 * One Google account that lives in microG. APKOrbit keeps only the Play session minted for it;
 * the credentials stay in microG, which hands out a fresh token whenever we ask.
 */
@Serializable
data class StoredAccount(
    val email: String,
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
