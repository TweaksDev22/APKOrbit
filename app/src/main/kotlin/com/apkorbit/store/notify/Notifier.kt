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
    /** A running download as shown in the single ongoing notification. */
    private data class Active(
        val packageName: String,
        val title: String,
        val detail: String?,
        val progress: Float?,
        val indeterminate: Boolean,
        val icon: android.graphics.Bitmap?,
    )

    private val active = java.util.LinkedHashMap<String, Active>()

    /**
     * Live progress. There is only ever ONE ongoing notification (the same one the background
     * service shows): one download shows its title, size, icon and bar; several show a list.
     * [update] picks "Updating X" over "Downloading X".
     */
    fun progress(
        packageName: String,
        label: String,
        progress: Float?,
        installing: Boolean,
        update: Boolean = false,
        icon: android.graphics.Bitmap? = null,
        detail: String? = null,
    ) {
        val title = when {
            installing && update -> R.string.notif_installing_update
            installing -> R.string.notif_installing
            update -> R.string.notif_updating
            else -> R.string.notif_downloading
        }
        synchronized(active) {
            active[packageName] = Active(packageName, context.getString(title, label), detail, progress, progress == null || installing, icon)
        }
        postOngoing()
    }

    /** The ongoing notification for the current downloads (also used by the service at start). */
    fun ongoing(): android.app.Notification {
        val list = synchronized(active) { active.values.toList() }
        val builder = themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        when (list.size) {
            0 -> builder
                .setContentTitle(context.getString(R.string.service_title, 1))
                .setProgress(0, 0, true)
                .setContentIntent(downloadsScreen())
            1 -> {
                val a = list.single()
                builder.setContentTitle(a.title)
                    .setContentText(a.detail)
                    .setLargeIcon(a.icon)
                    .setProgress(100, ((a.progress ?: 0f) * 100).toInt(), a.indeterminate)
                    .setContentIntent(open(a.packageName))
                    .apply { if (!a.indeterminate && a.progress != null) setSubText("${(a.progress * 100).toInt()}%") }
            }
            else -> {
                val known = list.mapNotNull { it.progress }
                builder.setContentTitle(context.getString(R.string.notif_group_title, list.size))
                    .setContentText(list.joinToString(AppSettings(appContext).language.comma) { it.title })
                    .setStyle(
                        NotificationCompat.InboxStyle().also { style ->
                            list.take(6).forEach { a -> style.addLine(a.title + (a.progress?.let { " · ${(it * 100).toInt()}%" } ?: "")) }
                        },
                    )
                    .setProgress(100, if (known.isEmpty()) 0 else (known.average() * 100).toInt(), known.isEmpty())
                    .setContentIntent(downloadsScreen())
            }
        }
        return builder.build()
    }

    private fun postOngoing() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching { manager.notify(ID_ONGOING, ongoing()) }
    }

    private fun done(packageName: String) {
        val left = synchronized(active) { active.remove(packageName); active.size }
        if (left > 0) postOngoing() else manager.cancel(ID_ONGOING)
    }

    private fun downloadsScreen(): PendingIntent = PendingIntent.getActivity(
        context, ID_ONGOING,
        Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun installed(packageName: String, label: String, update: Boolean = false, icon: android.graphics.Bitmap? = null) = post(packageName.hashCode()) {
        done(packageName)
        val launch = appContext.packageManager.getLaunchIntentForPackage(packageName)
        themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS))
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
        themed(NotificationCompat.Builder(context, CHANNEL_DOWNLOADS))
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

    fun needsApproval(packageName: String, label: String, count: Int, trackers: Int = 0) = post(packageName.hashCode()) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setContentTitle(context.getString(R.string.perm_notif_title, label))
            .setContentText(
                if (count > 0) context.getString(R.string.perm_notif_body, count)
                else context.getString(R.string.trackers_notif_body, trackers),
            )
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    /** A newer APKOrbit is on GitHub. */
    fun selfUpdate(version: String) = post(ID_SELF_UPDATE) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setContentTitle(context.getString(R.string.self_update_title, version))
            .setContentText(context.getString(R.string.self_update_body))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, ID_SELF_UPDATE,
                    Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
    }

    fun nowAvailable(packageName: String, label: String) = post(("avail" + packageName).hashCode()) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setContentTitle(context.getString(R.string.watch_available, label))
            .setContentText(context.getString(R.string.watch_available_body))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    /** A watched installed app has a new version (independent of the general "updates available" alert). */
    fun appUpdateAvailable(packageName: String, label: String, versionName: String) = post(("watch" + packageName).hashCode()) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setContentTitle(context.getString(R.string.watch_update_title, label))
            .setContentText(context.getString(R.string.watch_update_body, versionName))
            .setAutoCancel(true)
            .setContentIntent(open(packageName))
    }

    fun newFromDeveloper(packageName: String, label: String, developer: String) = post(("dev" + packageName).hashCode()) {
        themed(NotificationCompat.Builder(context, CHANNEL_UPDATES))
            .setContentTitle(context.getString(R.string.follow_new_app, developer))
            .setContentText(context.getString(R.string.follow_new_app_body, label))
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
            .setNumber(count)
            .setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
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
    private fun themed(builder: NotificationCompat.Builder): NotificationCompat.Builder = builder
        .setSmallIcon(R.drawable.ic_notif_orbit)
        .setColor(accent())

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
        /** Shared with DownloadService and the update worker: the one ongoing notification. */
        const val ID_ONGOING = 4242
        private const val ID_SELF_UPDATE = 1003
    }
}
