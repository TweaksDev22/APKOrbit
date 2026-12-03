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
        val jobs = graph.installs.resumeWaitingForNetwork()
        if (jobs.isEmpty()) return Result.success()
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
        return Result.success()
    }

    companion object {
        private const val NAME = "resume-downloads"

        fun schedule(context: Context) {
            runCatching {
                val request = OneTimeWorkRequestBuilder<ResumeDownloadsWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, request)
            }
        }
    }
}
