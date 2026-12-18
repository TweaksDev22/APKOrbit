package com.apkorbit.store.install

import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.data.settings.AppSettings
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The resume wake-up's network constraint follows the Wi-Fi-only setting and parked pre-downloads,
 * and the pending request is only replaced when that constraint changes (replacing would cancel a
 * running worker). OrbitApp is a Configuration.Provider, so WorkManager initialises on demand.
 */
@RunWith(RobolectricTestRunner::class)
class ResumeDownloadsWorkerTest {
    private val app = ApplicationProvider.getApplicationContext<OrbitApp>()
    private val work get() = WorkManager.getInstance(app)

    /** The live request for the unique name (REPLACE leaves the cancelled one in the table). */
    private fun pending(): WorkInfo =
        work.getWorkInfosForUniqueWork("resume-downloads").get().single { !it.state.isFinished }

    @After
    fun cleanUp() {
        work.cancelUniqueWork("resume-downloads").result.get()
        AppSettings(app).lastResumeNetwork = null
    }

    @Test
    fun wifiOnlyDownloadsWaitForAnUnmeteredNetwork() {
        val settings = AppSettings(app)
        settings.downloadWifiOnly = true
        ResumeDownloadsWorker.schedule(app)
        assertEquals(NetworkType.UNMETERED, pending().constraints.requiredNetworkType)
        assertEquals(NetworkType.UNMETERED.name, settings.lastResumeNetwork)
    }

    @Test
    fun plainDownloadsWaitForAnyConnection() {
        AppSettings(app).downloadWifiOnly = false
        ResumeDownloadsWorker.schedule(app)
        assertEquals(NetworkType.CONNECTED, pending().constraints.requiredNetworkType)
    }

    @Test
    fun aParkedPreDownloadForcesWifiWhateverTheSetting() {
        AppSettings(app).downloadWifiOnly = false
        ResumeDownloadsWorker.schedule(app, parkedDownloadOnly = true)
        assertEquals(NetworkType.UNMETERED, pending().constraints.requiredNetworkType)
    }

    @Test
    fun theRequestIsKeptWhileTheConstraintIsUnchangedAndReplacedWhenItChanges() {
        val settings = AppSettings(app)
        settings.downloadWifiOnly = false
        ResumeDownloadsWorker.schedule(app)
        val first = pending()
        assertEquals(NetworkType.CONNECTED, first.constraints.requiredNetworkType)

        // Same constraint again (another package parked): KEEP, the pending request stays as it is.
        ResumeDownloadsWorker.schedule(app)
        assertEquals(first.id, pending().id)

        // The user turns Wi-Fi only on: the constraint changed, so the request is replaced.
        settings.downloadWifiOnly = true
        ResumeDownloadsWorker.schedule(app)
        val second = pending()
        assertNotEquals(first.id, second.id)
        assertEquals(NetworkType.UNMETERED, second.constraints.requiredNetworkType)

        // And off again: back to CONNECTED, so an offline phone resumes on mobile data later.
        settings.downloadWifiOnly = false
        ResumeDownloadsWorker.schedule(app)
        val third = pending()
        assertNotEquals(second.id, third.id)
        assertEquals(NetworkType.CONNECTED, third.constraints.requiredNetworkType)
    }
}
