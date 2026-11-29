package com.apkorbit.store.data.play

import com.aurora.gplayapi.session.AuthenticatedSession
import kotlinx.serialization.Serializable

/**
 * One Google account from microG. APKOrbit keeps only the Play session; when it expires microG
 * issues a fresh token silently. [aasToken] is only set for accounts saved by older builds.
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
