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

    /**
     * The live download notification. [update] picks "Updating X" over "Downloading X";
     * [icon] is the app's own icon, shown large like Google Play does.
     */
    fun progress(
        packageName: String,
        label: String,
        progress: Float?,
        installing: Boolean,
        update: Boolean = false,
        icon: android.graphics.Bitmap? = null,
        detail: String? = null,
    ) = post(packageName.hashCode()) {
        val title = when {
            installing && update -> R.string.notif_installing_update
            installing -> R.string.notif_installing
            update -> R.string.notif_updating
            else -> R.string.notif_downloading
        }
        running(packageName, context.getString(title, label) + (progress?.let { " · ${(it * 100).toInt()}%" } ?: ""))
        themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS), downloads = true)
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setLargeIcon(icon)
            .setContentText(detail)
            .setContentTitle(context.getString(title, label))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, ((progress ?: 0f) * 100).toInt(), progress == null || installing)
            .setContentIntent(open(packageName))
            .apply { if (progress != null && !installing) setSubText("${(progress * 100).toInt()}%") }
    }

    fun installed(packageName: String, label: String, update: Boolean = false, icon: android.graphics.Bitmap? = null) = post(packageName.hashCode()) {
        done(packageName)
        val launch = appContext.packageManager.getLaunchIntentForPackage(packageName)
        themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS), downloads = true)
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setLargeIcon(icon)
            .apply {
                // "Open" right from the notification.
                if (launch != null) {
                    addAction(
                        0, context.getString(R.string.details_open),
                        PendingIntent.getActivity(appContext, ("open$packageName").hashCode(), launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                    )
                }
            }
            .setContentTitle(context.getString(if (update) R.string.notif_updated else R.string.notif_installed, label))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun failed(packageName: String, label: String, reason: String) = post(packageName.hashCode()) {
        done(packageName)
        themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS), downloads = true)
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setContentTitle(context.getString(R.string.notif_failed, label))
            .setContentText(reason)
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun cancel(packageName: String) {
        manager.cancel(packageName.hashCode())
        done(packageName)
    }

    // ---- Grouping: several downloads fold into one expandable notification ----------------

    private val active = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun grouped() = AppSettings(appContext).groupNotifications

    /** Records a running download and refreshes the group's summary. */
    private fun running(packageName: String, line: String) {
        active[packageName] = line
        summary()
    }

    private fun done(packageName: String) {
        if (active.remove(packageName) != null) summary()
    }

    private fun summary() {
        if (!grouped() || active.size < 2) {
            manager.cancel(ID_SUMMARY)
            return
        }
        val lines = active.values.toList()
        post(ID_SUMMARY) {
            themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS), downloads = true)
                .setContentTitle(context.getString(R.string.notif_group_title, lines.size))
                .setStyle(NotificationCompat.InboxStyle().also { style -> lines.take(6).forEach(style::addLine) })
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
        }
    }

    /** Android needs the user to confirm an install while APKOrbit is in the background. */
    fun confirmInstall(packageName: String, confirm: Intent) = post(packageName.hashCode()) {
        val label = runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).loadLabel(context.packageManager).toString()
        }.getOrDefault(packageName)
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setSmallIcon(R.drawable.ic_notif_orbit)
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
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setContentTitle(context.getString(R.string.perm_notif_title, label))
            .setContentText(context.getString(R.string.perm_notif_body, count))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun priceDrop(packageName: String, label: String, now: String, before: String) = post(("price" + packageName).hashCode()) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setContentTitle(
                if (now == "0") context.getString(R.string.notif_now_free, label)
                else context.getString(R.string.notif_price_drop, label, now),
            )
            .setContentText(context.getString(R.string.notif_price_before, before))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun updatesAvailable(count: Int, names: List<String>) = post(ID_UPDATES) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setSmallIcon(R.drawable.ic_notif_orbit)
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

    /** Every notification wears the theme: the orbit glyph tinted with the theme's accent. */
    private fun themed(builder: NotificationCompat.Builder, downloads: Boolean = false): NotificationCompat.Builder = builder
        .setSmallIcon(R.drawable.ic_notif_orbit)
        .setColor(accent())
        .apply { if (downloads && grouped()) setGroup(GROUP) }

    fun accent(): Int = com.apkorbit.store.ui.theme.ThemeState.palette.primary.let {
        android.graphics.Color.argb((it.alpha * 255).toInt(), (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
    }

    private val icons = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()

    /** The app's icon as a bitmap for notifications, loaded once through the image cache. */
    suspend fun appIcon(packageName: String, url: String): android.graphics.Bitmap? {
        icons[packageName]?.let { return it }
        if (url.isBlank()) return null
        return runCatching {
            val request = coil3.request.ImageRequest.Builder(appContext)
                .data(com.apkorbit.store.ui.components.playImage(url, 192)).size(192)
                .build()
            val result = coil3.SingletonImageLoader.get(appContext).execute(request)
            (result.image as? coil3.BitmapImage)?.bitmap?.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        }.getOrNull()?.also { icons[packageName] = it }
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
        private const val ID_SUMMARY = 1002
        private const val GROUP = "com.apkorbit.store.downloads"
    }
}
