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
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.BundleCompat
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Google accounts through microG. microG registers the `com.google` account type with Android's
 * AccountManager, so APKOrbit never sees a password.
 *
 * Google only hands Play tokens to the Play Store's own signature, so the token is requested
 * *on behalf of* the Play Store: microG's authenticator accepts `overridePackage` +
 * `overrideCertificate` and asks the user once ("allow APKOrbit to act as Google Play Store?").
 * After that approval tokens come back silently, for this account, forever.
 */
class MicrogAccounts(private val context: Context) {

    class TokenUnavailable(message: String) : Exception(message)

    fun isInstalled(): Boolean = isPackageInstalled(GMS_PACKAGE)

    /** microG Companion: the stand-in for the Play Store that serves in-app billing to other apps. */
    fun isCompanionInstalled(): Boolean = isPackageInstalled(VENDING_PACKAGE)

    /**
     * microG's own settings (in 卓易通: "Framework Settings"). Opened directly, not through the
     * Companion, which in some builds only forwards here with a "cannot be used standalone" toast.
     * microG has no link to the Play Store services page itself, so the user taps through.
     */
    fun companionSettingsIntent(): Intent? = context.packageManager.getLaunchIntentForPackage(GMS_PACKAGE)
        ?: context.packageManager.getLaunchIntentForPackage(VENDING_PACKAGE)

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
                { future -> resume(cont, future) },
                Handler(Looper.getMainLooper()),
            )
        }
        return bundle.getString(AccountManager.KEY_ACCOUNT_NAME)
            ?: throw TokenUnavailable("microG did not add an account")
    }

    /**
     * A Play OAuth token for [email], requested as the Play Store. With an [activity], microG's
     * one-time approval screen is shown when needed; without one, a request that still needs
     * approval fails with [TokenUnavailable]. Pass the old token as [invalidate] to force a new one.
     */
    suspend fun playToken(email: String, activity: Activity?, invalidate: String? = null): String {
        val first = request(email, invalidate)
        first.getString(AccountManager.KEY_AUTHTOKEN)?.takeIf { it.isNotBlank() }?.let { return it }

        val consent = BundleCompat.getParcelable(first, AccountManager.KEY_INTENT, Intent::class.java)
        val host = activity as? ComponentActivity
        if (consent == null || host == null) {
            throw TokenUnavailable(first.getString(AccountManager.KEY_ERROR_MESSAGE) ?: "microG needs the user to approve")
        }
        awaitResult(host, consent)
        return request(email, null).getString(AccountManager.KEY_AUTHTOKEN)?.takeIf { it.isNotBlank() }
            ?: throw TokenUnavailable("microG approval was not given")
    }

    private suspend fun request(email: String, invalidate: String?): Bundle = suspendCancellableCoroutine { cont ->
        val manager = AccountManager.get(context)
        if (invalidate != null) manager.invalidateAuthToken(ACCOUNT_TYPE, invalidate)
        val options = Bundle().apply {
            putString(KEY_OVERRIDE_PACKAGE, VENDING_PACKAGE)
            putByteArray(KEY_OVERRIDE_CERTIFICATE, Base64.decode(PLAY_STORE_CERT, Base64.DEFAULT))
        }
        manager.getAuthToken(
            Account(email, ACCOUNT_TYPE), PLAY_SCOPE, options, false,
            { future -> resume(cont, future) },
            Handler(Looper.getMainLooper()),
        )
    }

    /** microG may return a non-exported consent activity; launching it ourselves surfaces failures. */
    private suspend fun awaitResult(activity: ComponentActivity, intent: Intent) = suspendCancellableCoroutine { cont ->
        var launcher: androidx.activity.result.ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register(
            "microg-consent-${System.nanoTime()}",
            ActivityResultContracts.StartActivityForResult(),
        ) {
            launcher?.unregister()
            if (cont.isActive) cont.resume(Unit)
        }
        cont.invokeOnCancellation { launcher.unregister() }
        try {
            launcher.launch(intent)
        } catch (e: SecurityException) {
            launcher.unregister()
            cont.resumeWithException(e)
        }
    }

    private fun resume(cont: kotlinx.coroutines.CancellableContinuation<Bundle>, future: AccountManagerFuture<Bundle>) {
        try {
            cont.resume(future.result)
        } catch (e: Exception) {
            if (cont.isActive) cont.resumeWithException(e)
        }
    }

    private fun isPackageInstalled(name: String) = try {
        context.packageManager.getPackageInfo(name, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    companion object {
        const val GMS_PACKAGE = "com.google.android.gms"
        const val VENDING_PACKAGE = "com.android.vending"
        const val ACCOUNT_TYPE = "com.google"
        const val PLAY_SCOPE = "oauth2:https://www.googleapis.com/auth/googleplay"
        const val DOWNLOAD_URL = "https://microg.org/download.html"

        /** Keys microG's AccountAuthenticator reads to request a token for another package. */
        private const val KEY_OVERRIDE_PACKAGE = "overridePackage"
        private const val KEY_OVERRIDE_CERTIFICATE = "overrideCertificate"

        /** The Play Store's public signing certificate (SHA-1 38918a453d07199354f8b19af05ec6562ced5788). */
        private const val PLAY_STORE_CERT =
            "MIIEQzCCAyugAwIBAgIJAMLgh0ZkSjCNMA0GCSqGSIb3DQEBBAUAMHQxCzAJBgNVBAYTAlVTMRMwEQYDVQQIEwpDYWxpZm9ybmlhMRYwFAYDVQQHEw1Nb3VudGFpbiBWaWV3MRQwEgYDVQQKEwtHb29nbGUgSW5jLjEQMA4GA1UECxMHQW5kcm9pZDEQMA4GA1UEAxMHQW5kcm9pZDAeFw0wODA4MjEyMzEzMzRaFw0zNjAxMDcyMzEzMzRaMHQxCzAJBgNVBAYTAlVTMRMwEQYDVQQIEwpDYWxpZm9ybmlhMRYwFAYDVQQHEw1Nb3VudGFpbiBWaWV3MRQwEgYDVQQKEwtHb29nbGUgSW5jLjEQMA4GA1UECxMHQW5kcm9pZDEQMA4GA1UEAxMHQW5kcm9pZDCCASAwDQYJKoZIhvcNAQEBBQADggENADCCAQgCggEBAKtWLgDYO6IIrgqWbxJOKdoR8qtW0I9Y4sypEwPpt1TTcvZApxsdyxMJZ2JORland2qSGT2y5b+3JKkedxiLDmpHpDsz2WCbdxgxRczfey5YZnTJ4VZbH0xqWVW/8lGmPav5xVwnIiJS6HXk+BVKZF+JcWjAsb/GEuq/eFdpuzSqeYTcfi6idkyugwfYwXFU1+5fZKUaRKYCwkkFQVfcAs1fXA5V+++FGfvjJ/CxURaSxaBvGdGDhfXE28LWuT9ozCl5xw4Yq5OGazvV24mZVSoOO0yZ31j7kYvtwYK6NeADwbSxDdJEqO4k//0zOHKrUiGYXtqw/A0LFFtqoZKFjnkCAQOjgdkwgdYwHQYDVR0OBBYEFMd9jMIhF1Ylmn/Tgt9r45jk14alMIGmBgNVHSMEgZ4wgZuAFMd9jMIhF1Ylmn/Tgt9r45jk14aloXikdjB0MQswCQYDVQQGEwJVUzETMBEGA1UECBMKQ2FsaWZvcm5pYTEWMBQGA1UEBxMNTW91bnRhaW4gVmlldzEUMBIGA1UEChMLR29vZ2xlIEluYy4xEDAOBgNVBAsTB0FuZHJvaWQxEDAOBgNVBAMTB0FuZHJvaWSCCQDC4IdGZEowjTAMBgNVHRMEBTADAQH/MA0GCSqGSIb3DQEBBAUAA4IBAQBt0lLO74UwLDYKqs6Tm8/yzKkEu116FmH4rkaymUIE0P9KaMftGlMexFlaYjzmB2OxZyl6euNXEsQH8gjwyxCUKRJNexBiGcCEyj6z+a1fuHHvkiaai+KL8W1EyNmgjmyy8AW7P+LLlkR+ho5zEHatRbM/YAnqGcFh5iZBqpknHf1SKMXFh4dd239FJ1jWYfbMDMy3NS5CTMQ2XFI1MvcyUTdZPErjQfTbQe3aDQsQcafEQPD+nqActifKZ0Np0IS9L9kR/wbNvyz6ENwPiTrjV2KRkEjH78ZMcUQXg0L3BYHJ3lc69Vs5Ddf9uUGGMYldX3WfMBEmh/9iFBDAaTCK"
    }
}
