package com.apkorbit.store.notify

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.apkorbit.store.OrbitApp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.joinAll

/**
 * The background round, every few hours:
 * - auto-update: installs every available update (on Wi-Fi only if the user asked);
 * - otherwise notifies that updates are available;
 * - watches the wishlist and notifies when an app gets cheaper or free.
 */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val graph = (applicationContext as OrbitApp).graph
        val settings = graph.settings
        if (graph.accounts.active.value == null) return Result.success()
        return try {
            val all = graph.store.checkUpdates(graph.installedApps.forUpdateCheck())
            val updates = graph.local.partition(all).first // ignored updates stay out
                .let { list -> if (settings.smallestFirst) list.sortedBy { it.downloadBytes } else list }
            graph.local.saveUpdates(updates)
            com.apkorbit.store.widget.UpdatesWidget.refresh(applicationContext)
            val installNow = inputData.getBoolean(KEY_INSTALL_ALL, false)
            if (updates.isNotEmpty()) {
                if (settings.autoUpdate || installNow) {
                    // From the background only WorkManager may start foreground work: hold it while installing.
                    runCatching { setForeground(foregroundInfo(updates.size)) }
                    updates.map {
                        graph.installs.install(it.app.packageName, it.newVersionCode, it.offerType, it.app.name, it.app.iconUrl, it.newVersionName)
                    }.let { jobs ->
                        // An update waiting for the user's OK must not hold the worker forever.
                        kotlinx.coroutines.withTimeoutOrNull(9 * 60_000L) { jobs.joinAll() }
                    }
                } else if (settings.updateAlerts) {
                    graph.notifier.updatesAvailable(updates.size, updates.map { it.app.name })
                }
            }
            if (!installNow) {
                watchWishlist(graph)
                watchAvailability(graph)
                watchDevelopers(graph)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    /** "Notify me when available": tells the user once an awaited app can be installed. */
    private suspend fun watchAvailability(graph: com.apkorbit.store.AppGraph) {
        graph.local.watched.value.forEach { pkg ->
            val details = runCatching { graph.store.details(pkg) }.getOrNull() ?: return@forEach
            if (details.installable && details.versionCode > 0) {
                graph.notifier.nowAvailable(pkg, details.summary.name)
                graph.local.toggleWatch(pkg)
            }
        }
    }

    /** Followed developers: tells the user about apps that were not on their page before. */
    private suspend fun watchDevelopers(graph: com.apkorbit.store.AppGraph) {
        graph.local.following.value.forEach { dev ->
            val page = runCatching { graph.store.developer(dev.id) }.getOrNull() ?: return@forEach
            val apps = page.sections.flatMap { it.apps }.distinctBy { it.packageName }
            if (apps.isEmpty()) return@forEach
            val firstLook = dev.known.isEmpty()
            val fresh = graph.local.markSeen(dev.id, apps.map { it.packageName }.toSet())
            if (firstLook) return@forEach
            apps.filter { it.packageName in fresh }.take(3).forEach {
                graph.notifier.newFromDeveloper(it.packageName, it.name, page.name.ifBlank { dev.name })
            }
        }
    }

    private suspend fun watchWishlist(graph: com.apkorbit.store.AppGraph) {
        val wishlist = runCatching { graph.store.wishlist() }.getOrNull() ?: return
        wishlist.forEach { app ->
            val now = if (app.isFree) "0" else app.price
            val before = graph.settings.lastPrice(app.packageName)
            if (before != null && before != now && cheaper(now, before)) graph.notifier.priceDrop(app.packageName, app.name, now, before)
            graph.settings.setLastPrice(app.packageName, now)
        }
    }

    /** Background installs share the one ongoing notification with the download service. */
    private fun foregroundInfo(@Suppress("UNUSED_PARAMETER") count: Int): androidx.work.ForegroundInfo {
        val notification = (applicationContext as OrbitApp).graph.notifier.ongoing()
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            androidx.work.ForegroundInfo(Notifier.ID_ONGOING, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            androidx.work.ForegroundInfo(Notifier.ID_ONGOING, notification)
        }
    }

    companion object {
        private const val NAME = "update-check"
        /** Input flag: install every available update now (the widget's button). */
        const val KEY_INSTALL_ALL = "install_all"

        /** Prices are display strings ("US$4.99", "4,99 €"); compare their numbers. */
        internal fun cheaper(now: String, before: String): Boolean {
            fun value(p: String) = Regex("[0-9]+(?:[.,][0-9]+)?").find(p)?.value?.replace(',', '.')?.toDoubleOrNull()
            val a = if (now == "0") 0.0 else value(now) ?: return false
            val b = if (before == "0") 0.0 else value(before) ?: return false
            return a < b
        }

        /** (Re)schedules the round with the current settings; off when nothing needs it. */
        fun schedule(context: Context) {
            val graph = (context.applicationContext as OrbitApp).graph
            val settings = graph.settings
            val work = WorkManager.getInstance(context)
            if (!settings.updateAlerts && !settings.autoUpdate) {
                work.cancelUniqueWork(NAME)
                return
            }
            val network = if (settings.autoUpdate && settings.autoUpdateWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresBatteryNotLow(true).build())
                .build()
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
