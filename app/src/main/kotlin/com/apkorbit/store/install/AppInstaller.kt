package com.apkorbit.store.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Installs one APK or a set of split APKs in a single PackageInstaller session. The system
 * shows its own confirmation; the result comes back to [InstallResultReceiver].
 */
class AppInstaller(private val context: Context) {

    sealed interface Result {
        data object Success : Result
        /** [aborted]: the user said no in Android's dialog. */
        data class Failure(val message: String, val aborted: Boolean = false) : Result
    }

    suspend fun install(packageName: String, apks: List<File>): Result = withContext(Dispatchers.IO) {
        require(apks.isNotEmpty()) { "No APKs to install" }
        val installer = context.packageManager.packageInstaller
        // Linked to the Play Store when the system allows it, so the app behaves as if it came from
        // Google Play (licence checks, in-app billing through microG Companion). Falls back to
        // APKOrbit as the installer if the system refuses.
        val sessionId = try {
            installer.createSession(params(packageName, linkToPlayStore = true))
        } catch (_: SecurityException) {
            installer.createSession(params(packageName, linkToPlayStore = false))
        } catch (_: IllegalArgumentException) {
            installer.createSession(params(packageName, linkToPlayStore = false))
        }
        val result = CompletableDeferred<Result>()
        pending[sessionId] = result
        sessionPackages[sessionId] = packageName
        try {
            installer.openSession(sessionId).use { session ->
                apks.forEach { apk ->
                    session.openWrite(apk.name, 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                }
                val intent = Intent(context, InstallResultReceiver::class.java).putExtra(EXTRA_SESSION, sessionId)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val callback = PendingIntent.getBroadcast(context, sessionId, intent, flags)
                session.commit(callback.intentSender)
            }
            result.await()
        } catch (e: Exception) {
            pending.remove(sessionId)
            runCatching { installer.abandonSession(sessionId) }
            Result.Failure(e.message ?: e.toString())
        } finally {
            sessionPackages.remove(sessionId)
            forget(packageName)
        }
    }

    /** Asks the system to uninstall [packageName] (it shows its own confirmation). */
    /**
     * Uninstalls [packageName] with Android's own confirmation. Tries PackageInstaller first; if
     * the system refuses it (some builds and containers do), falls back to Android's standard
     * uninstall screen and waits for the app to disappear. Never throws.
     */
    suspend fun uninstall(packageName: String): Result {
        val first = runCatching { withTimeoutOrNull(120_000) { uninstallWithInstaller(packageName) } }.getOrNull()
        if (first is Result.Success || !isInstalled(packageName)) return Result.Success
        if (first is Result.Failure && first.aborted) return first
        return uninstallWithSystemScreen(packageName)
    }

    private suspend fun uninstallWithInstaller(packageName: String): Result = withContext(Dispatchers.Main) {
        val id = -(packageName.hashCode() and 0x7fffffff) - 1
        val result = CompletableDeferred<Result>()
        pending[id] = result
        try {
            val intent = Intent(context, InstallResultReceiver::class.java).putExtra(EXTRA_SESSION, id)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            context.packageManager.packageInstaller.uninstall(packageName, PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
            result.await()
        } finally {
            pending.remove(id)
            // The receiver never records uninstall prompts, but a stale entry from any earlier path
            // must not flip this package to WaitingForUser while the user is installing it.
            forget(packageName)
        }
    }

    /** The classic "Do you want to uninstall this app?" screen; done when the package is gone. */
    private suspend fun uninstallWithSystemScreen(packageName: String): Result {
        val opened = runCatching {
            @Suppress("DEPRECATION")
            context.startActivity(
                Intent(Intent.ACTION_UNINSTALL_PACKAGE, android.net.Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.recoverCatching {
            context.startActivity(Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (opened.isFailure) return Result.Failure(opened.exceptionOrNull()?.message ?: "uninstall unavailable")
        val gone = withTimeoutOrNull(180_000) {
            while (isInstalled(packageName)) kotlinx.coroutines.delay(600)
            true
        }
        return if (gone == true) Result.Success else Result.Failure("cancelled", aborted = true)
    }

    private fun isInstalled(packageName: String) = runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

    // setInstallerPackageName exists (hidden) since Android 11 and is public from 14; callers fall back without it.
    @android.annotation.SuppressLint("NewApi")
    private fun params(packageName: String, linkToPlayStore: Boolean) =
        PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            if (linkToPlayStore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setInstallerPackageName(PLAY_STORE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
            }
        }

    internal companion object {
        const val PLAY_STORE = "com.android.vending"
        const val EXTRA_SESSION = "com.apkorbit.store.extra.SESSION"
        val pending = java.util.concurrent.ConcurrentHashMap<Int, CompletableDeferred<Result>>()
        /** Session id -> package, for results whose broadcast carries no package name. */
        val sessionPackages = java.util.concurrent.ConcurrentHashMap<Int, String>()
        private val _awaiting = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Intent>>(emptyMap())
        /**
         * Installs the system is waiting on the user for (package -> the confirmation intent), so
         * the app can reopen a dialog that never surfaced (some containers swallow it).
         */
        val awaiting: kotlinx.coroutines.flow.StateFlow<Map<String, Intent>> = _awaiting.asStateFlow()

        fun awaitUser(packageName: String, confirm: Intent) {
            if (packageName.isNotBlank()) _awaiting.update { it + (packageName to confirm) }
        }

        fun forget(packageName: String) {
            if (packageName.isNotBlank()) _awaiting.update { it - packageName }
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(AppInstaller.EXTRA_SESSION, -1)
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME).orEmpty().ifBlank { AppInstaller.sessionPackages[sessionId].orEmpty() }
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm ?: return
                // Only installs are tracked: uninstall ids are negative (see uninstallWithInstaller),
                // and their prompt must not resurface as a WaitingForUser install later.
                if (sessionId >= 0) AppInstaller.awaitUser(pkg, confirm)
                // Always leave a tappable confirmation notification, so the prompt is never lost if the
                // system dialog does not surface — some containers (e.g. the EasyAbroad layer on
                // HarmonyOS) refuse to show a second install dialog while our own window is up, which
                // left the rest of a batch update stuck until the app was closed.
                (context.applicationContext as com.apkorbit.store.OrbitApp).graph.notifier.confirmInstall(pkg, confirm)
                // When a real window is on screen, also pop the dialog straight away (nicer than making
                // the user reach for the notification). A running download's foreground service keeps
                // process importance high even with no window, so ask the activity tracker, not it.
                if (com.apkorbit.store.system.ForegroundState.hasVisibleActivity) {
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                AppInstaller.forget(pkg)
                AppInstaller.sessionPackages.remove(sessionId)
                AppInstaller.pending.remove(sessionId)?.complete(AppInstaller.Result.Success)
            }
            else -> {
                AppInstaller.forget(pkg)
                AppInstaller.sessionPackages.remove(sessionId)
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                AppInstaller.pending.remove(sessionId)?.complete(
                    AppInstaller.Result.Failure(message, aborted = status == PackageInstaller.STATUS_FAILURE_ABORTED),
                )
            }
        }
    }
}
