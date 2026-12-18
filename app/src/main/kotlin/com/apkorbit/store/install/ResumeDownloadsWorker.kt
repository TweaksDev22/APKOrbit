package com.apkorbit.store.install

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.notify.Notifier
import kotlinx.coroutines.joinAll

/**
 * Continues downloads that a lost connection, a closed app or a restarted phone interrupted, as
 * soon as the device is online. WorkManager keeps it scheduled across restarts.
 */
class ResumeDownloadsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OrbitApp ?: return Result.success()
        if (!runCatching { app.graph }.isSuccess) return Result.success()
        val graph = app.graph
        // Re-arming is done here, after the downloads: done from inside resumeWaitingForNetwork() a
        // changed constraint would REPLACE, and so cancel, this very worker while it holds the foreground.
        val jobs = graph.installs.resumeWaitingForNetwork(rearm = false)
        if (jobs.isEmpty()) {
            if (graph.installs.hasParkedForNetwork()) schedule(applicationContext, graph.installs.hasParkedDownloadOnly())
            return Result.success()
        }
        // From the background only WorkManager may start foreground work: hold it while downloading.
        runCatching {
            val notification = graph.notifier.ongoing()
            setForeground(
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    androidx.work.ForegroundInfo(Notifier.ID_ONGOING, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    androidx.work.ForegroundInfo(Notifier.ID_ONGOING, notification)
                },
            )
        }
        kotlinx.coroutines.withTimeoutOrNull(9 * 60_000L) { jobs.joinAll() }
        if (graph.installs.hasParkedForNetwork()) schedule(applicationContext, graph.installs.hasParkedDownloadOnly())
        return Result.success()
    }

    companion object {
        private const val NAME = "resume-downloads"

        /**
         * Makes sure a wake-up is pending for the parked downloads. The network constraint is
         * UNMETERED when downloads are Wi-Fi only, or when a parked request is a pre-download (those
         * only ever run on Wi-Fi), [parkedDownloadOnly]; CONNECTED otherwise. The pending request is
         * only replaced when that constraint changed: replacing cancels a worker that is already
         * running and holding the foreground for the resumed downloads, so the policy is KEEP as
         * long as the constraint is the same. Never throws.
         */
        fun schedule(context: Context, parkedDownloadOnly: Boolean = hasParkedDownloadOnly(context)) {
            runCatching {
                val settings = com.apkorbit.store.data.settings.AppSettings(context)
                val network = if (settings.downloadWifiOnly || parkedDownloadOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                val policy = if (settings.lastResumeNetwork == network.name) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
                val request = OneTimeWorkRequestBuilder<ResumeDownloadsWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
                settings.lastResumeNetwork = network.name
            }
        }

        /** Whether a parked request is a pre-download; false while the graph is still being built. */
        private fun hasParkedDownloadOnly(context: Context): Boolean =
            runCatching { (context.applicationContext as? OrbitApp)?.graph?.installs?.hasParkedDownloadOnly() }.getOrNull() ?: false
    }
}
