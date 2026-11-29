package com.apkorbit.store.install

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.R
import com.apkorbit.store.data.settings.AppSettings
import com.apkorbit.store.notify.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps APKOrbit alive while anything is downloading or installing, so leaving the app does not
 * stop it. Android only lets a backgrounded app keep working inside a foreground service, which
 * must show a notification: it shows the queue's overall progress and stops itself when empty.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val graph = (application as OrbitApp).graph
        goForeground(build(graph.installs.queue.value.size, null))
        holdLocks()
        if (watcher == null) {
            watcher = scope.launch {
                graph.installs.queue.combine(graph.installs.states) { queue, states -> queue to states }.collect { (queue, states) ->
                    if (queue.isEmpty()) {
                        stopSelfCleanly()
                        return@collect
                    }
                    val progress = queue.mapNotNull { (states[it.packageName] as? InstallState.Downloading)?.progress }
                    val overall = if (progress.isEmpty()) null else progress.average().toFloat()
                    val manager = androidx.core.app.NotificationManagerCompat.from(this@DownloadService)
                    runCatching { manager.notify(ID, build(queue.size, overall)) }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun goForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, ID, notification, type)
    }

    private fun build(count: Int, progress: Float?): Notification {
        val text = AppSettings.localized(this)
        return NotificationCompat.Builder(this, Notifier.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_notif_orbit)
            .setColor((application as OrbitApp).graph.notifier.accent())
            .setContentTitle(text.getString(R.string.service_title, count))
            .setContentText(text.getString(R.string.service_body))
            .setProgress(100, ((progress ?: 0f) * 100).toInt(), progress == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(
                android.app.PendingIntent.getActivity(
                    this, ID,
                    Intent(Intent.ACTION_VIEW, null, this, com.apkorbit.store.MainActivity::class.java)
                        .setAction(com.apkorbit.store.MainActivity.ACTION_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()
    }

    /** Keep the CPU and Wi-Fi awake while the screen is off, or downloads crawl or stall. */
    private fun holdLocks() {
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "APKOrbit:downloads").apply { acquire(60 * 60 * 1000L) }
        }
        if (wifiLock == null) {
            @Suppress("DEPRECATION")
            wifiLock = applicationContext.getSystemService(WifiManager::class.java)
                ?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "APKOrbit:downloads")?.apply { acquire() }
        }
    }

    private fun stopSelfCleanly() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wifiLock?.takeIf { it.isHeld }?.release()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ID = 4242

        /** Starts the service if it is not running. From the background Android may refuse; the worker covers that case. */
        fun ensureRunning(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
        }
    }
}
