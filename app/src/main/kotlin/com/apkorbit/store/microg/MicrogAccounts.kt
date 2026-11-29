package com.apkorbit.store.microg

import android.accounts.Account
import android.accounts.AccountManager
import android.accounts.AccountManagerFuture
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Google accounts through microG. microG registers the `com.google` account type with Android's
 * AccountManager, so APKOrbit never sees a password: the user picks or adds an account in
 * microG's own screens, and microG issues the Play token for it.
 */
class MicrogAccounts(private val context: Context) {

    class TokenUnavailable(message: String) : Exception(message)

    fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(GMS_PACKAGE, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** The system account picker for Google accounts; it also offers "Add account" (microG's sign-in). */
    fun chooseAccountIntent(selected: String? = null): Intent = AccountManager.newChooseAccountIntent(
        selected?.let { Account(it, ACCOUNT_TYPE) },
        null,
        arrayOf(ACCOUNT_TYPE),
        null,
        null,
        null,
        null,
    )

    /** Opens microG's own Google sign-in and returns the new account's email. */
    suspend fun addAccount(activity: Activity): String {
        val bundle = suspendCancellableCoroutine { cont ->
            AccountManager.get(context).addAccount(
                ACCOUNT_TYPE, null, null, null, activity,
                { future ->
                    try {
                        cont.resume(future.result)
                    } catch (e: Exception) {
                        cont.resumeWithException(e)
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }
        return bundle.getString(AccountManager.KEY_ACCOUNT_NAME)
            ?: throw TokenUnavailable("microG did not add an account")
    }

    /**
     * A Play OAuth token for [email]. With an [activity], microG may show its consent prompt;
     * without one, it fails with [TokenUnavailable] if the user has to confirm something.
     * Pass the old token as [invalidate] to force a new one.
     */
    suspend fun playToken(email: String, activity: Activity?, invalidate: String? = null): String {
        val manager = AccountManager.get(context)
        if (invalidate != null) manager.invalidateAuthToken(ACCOUNT_TYPE, invalidate)
        val account = Account(email, ACCOUNT_TYPE)
        val bundle = suspendCancellableCoroutine { cont ->
            val callback = { future: AccountManagerFuture<Bundle> ->
                try {
                    cont.resume(future.result)
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            }
            val handler = Handler(Looper.getMainLooper())
            if (activity != null) {
                manager.getAuthToken(account, PLAY_SCOPE, Bundle(), activity, callback, handler)
            } else {
                manager.getAuthToken(account, PLAY_SCOPE, Bundle(), false, callback, handler)
            }
        }
        bundle.getString(AccountManager.KEY_AUTHTOKEN)?.takeIf { it.isNotBlank() }?.let { return it }
        if (bundle.containsKey(AccountManager.KEY_INTENT)) throw TokenUnavailable("microG needs the user to confirm")
        throw TokenUnavailable(bundle.getString(AccountManager.KEY_ERROR_MESSAGE) ?: "microG returned no token")
    }

    companion object {
        const val GMS_PACKAGE = "com.google.android.gms"
        const val ACCOUNT_TYPE = "com.google"
        const val PLAY_SCOPE = "oauth2:https://www.googleapis.com/auth/googleplay"
        const val DOWNLOAD_URL = "https://microg.org/download.html"
    }
}
