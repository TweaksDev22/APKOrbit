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
import kotlinx.coroutines.withContext

/**
 * Installs one APK or a set of split APKs in a single PackageInstaller session. The system
 * shows its own confirmation; the result comes back to [InstallResultReceiver].
 */
class AppInstaller(private val context: Context) {

    sealed interface Result {
        data object Success : Result
        data class Failure(val message: String) : Result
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
        }
    }

    /** Asks the system to uninstall [packageName] (it shows its own confirmation). */
    suspend fun uninstall(packageName: String): Result = withContext(Dispatchers.Main) {
        val id = -(packageName.hashCode() and 0x7fffffff) - 1
        val result = CompletableDeferred<Result>()
        pending[id] = result
        val intent = Intent(context, InstallResultReceiver::class.java).putExtra(EXTRA_SESSION, id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        context.packageManager.packageInstaller.uninstall(packageName, PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        result.await()
    }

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
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(AppInstaller.EXTRA_SESSION, -1)
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm ?: return
                // From the background Android blocks activity starts: ask through a notification.
                val info = android.app.ActivityManager.RunningAppProcessInfo()
                android.app.ActivityManager.getMyMemoryState(info)
                val foreground = info.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME).orEmpty()
                if (foreground) {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else {
                    (context.applicationContext as com.apkorbit.store.OrbitApp).graph.notifier.confirmInstall(pkg, confirm)
                }
            }
            PackageInstaller.STATUS_SUCCESS ->
                AppInstaller.pending.remove(sessionId)?.complete(AppInstaller.Result.Success)
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                AppInstaller.pending.remove(sessionId)?.complete(AppInstaller.Result.Failure(message))
            }
        }
    }
}
