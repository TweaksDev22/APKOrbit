package com.apkorbit.store.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.apkorbit.store.MainActivity
import com.apkorbit.store.R
import com.apkorbit.store.data.settings.AppSettings

/** Download progress, install results and "updates available", in the app's language. */
class Notifier(appContext: Context) {
    private val appContext = appContext
    private val context get() = AppSettings.localized(appContext)
    private val manager = NotificationManagerCompat.from(appContext)

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val system = appContext.getSystemService(NotificationManager::class.java)
            system.createNotificationChannel(
                NotificationChannel(CHANNEL_DOWNLOADS, context.getString(R.string.notif_channel_downloads), NotificationManager.IMPORTANCE_LOW),
            )
            system.createNotificationChannel(
                NotificationChannel(CHANNEL_UPDATES, context.getString(R.string.notif_channel_updates), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    fun progress(packageName: String, label: String, progress: Float?, installing: Boolean) = post(packageName.hashCode()) {
        NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(if (installing) R.string.notif_installing else R.string.notif_downloading, label))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, ((progress ?: 0f) * 100).toInt(), progress == null || installing)
            .setContentIntent(open(packageName))
            .apply { if (progress != null && !installing) setSubText("${(progress * 100).toInt()}%") }
    }

    fun installed(packageName: String, label: String) = post(packageName.hashCode()) {
        NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.notif_installed, label))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun failed(packageName: String, label: String, reason: String) = post(packageName.hashCode()) {
        NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.notif_failed, label))
            .setContentText(reason)
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun cancel(packageName: String) = manager.cancel(packageName.hashCode())

    /** Android needs the user to confirm an install while APKOrbit is in the background. */
    fun confirmInstall(packageName: String, confirm: Intent) = post(packageName.hashCode()) {
        val label = runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).loadLabel(context.packageManager).toString()
        }.getOrDefault(packageName)
        NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.notif_confirm, label))
            .setContentText(context.getString(R.string.notif_confirm_body))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, packageName.hashCode(), confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
    }

    fun needsApproval(packageName: String, label: String, count: Int) = post(packageName.hashCode()) {
        NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(context.getString(R.string.perm_notif_title, label))
            .setContentText(context.getString(R.string.perm_notif_body, count))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun priceDrop(packageName: String, label: String, now: String, before: String) = post(("price" + packageName).hashCode()) {
        NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle(
                if (now == "0") context.getString(R.string.notif_now_free, label)
                else context.getString(R.string.notif_price_drop, label, now),
            )
            .setContentText(context.getString(R.string.notif_price_before, before))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun updatesAvailable(count: Int, names: List<String>) = post(ID_UPDATES) {
        NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.notif_updates_title, count))
            .setContentText(names.take(4).joinToString(AppSettings(appContext).language.comma))
            .setStyle(NotificationCompat.BigTextStyle().bigText(names.joinToString(AppSettings(appContext).language.comma)))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, ID_UPDATES,
                    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
    }

    private fun open(packageName: String): PendingIntent = PendingIntent.getActivity(
        context, packageName.hashCode(),
        Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=$packageName"), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun post(id: Int, build: () -> NotificationCompat.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            manager.notify(id, build().build())
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "downloads"
        const val CHANNEL_UPDATES = "updates"
        private const val ID_UPDATES = 1001
    }
}
