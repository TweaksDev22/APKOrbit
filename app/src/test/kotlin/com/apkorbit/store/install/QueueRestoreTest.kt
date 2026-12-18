package com.apkorbit.store.install

import android.net.ConnectivityManager
import android.net.NetworkInfo
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.data.settings.AppSettings
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkInfo

@RunWith(RobolectricTestRunner::class)
class QueueRestoreTest {
    private val dispatcher = StandardTestDispatcher()

    /** A manager whose runs never actually start: the dispatcher is not advanced. */
    private fun manager(app: OrbitApp): InstallManager {
        val g = app.graph
        return InstallManager(
            app, CoroutineScope(dispatcher), g.store, Downloader(g.http, File(app.cacheDir, "dl-test")), AppInstaller(app),
            g.installedApps, g.notifier, g.packageEvents, g.local, g.rollback, g.trackers,
        )
    }

    private fun queueFile(app: OrbitApp) = File(app.filesDir, "queue.json")

    private fun record(pkg: String, extra: String = "") =
        """{"packageName":"$pkg","versionCode":5,"offerType":1,"label":"${pkg.uppercase()}","iconUrl":"","versionName":"1.0"$extra}"""

    /** Puts the device on mobile data (metered) or Wi-Fi, as InstallManager sees it. */
    private fun network(app: OrbitApp, type: Int) {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        shadowOf(cm).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, type, 0, true, NetworkInfo.State.CONNECTED))
    }

    private val parked = InstallState.Paused(null, waitingForNetwork = true)

    @Test
    fun interruptedDownloadsComeBackWaitingForNetwork() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        val g = app.graph
        queueFile(app).writeText("[${record("a.b")}, ${record("c.d", ""","pausedByUser":true""")}]")
        val manager = InstallManager(
            app, g.scope, g.store, Downloader(g.http, File(app.cacheDir, "dl-test")), AppInstaller(app),
            g.installedApps, g.notifier, g.packageEvents, g.local, g.rollback, g.trackers,
        )
        assertEquals(parked, manager.stateOf("a.b"))
        assertEquals(InstallState.Paused(null, waitingForNetwork = false), manager.stateOf("c.d"))
        assertEquals(listOf("a.b", "c.d"), manager.queue.value.map { it.packageName })

        // The user cancels one: it is gone from the saved queue too.
        manager.cancel("c.d")
        val saved = queueFile(app).readText()
        assertFalse("c.d" in saved, saved)
        manager.cancel("a.b")
        queueFile(app).delete()
    }

    /** Wi-Fi only: a parked download stays parked on mobile data and goes once Wi-Fi is there. */
    @Test
    fun wifiOnlyDownloadsStayParkedOnMobileDataAndResumeOnWifi() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        val settings = AppSettings(app)
        queueFile(app).writeText("[${record("a.b")}]")
        settings.downloadWifiOnly = true
        network(app, ConnectivityManager.TYPE_MOBILE)
        try {
            val m = manager(app)
            assertEquals(parked, m.stateOf("a.b"))
            assertTrue(m.resumeWaitingForNetwork().isEmpty(), "nothing continues on mobile data")
            assertEquals(parked, m.stateOf("a.b"))
            assertFalse(m.hasParkedDownloadOnly(), "a plain download, not a prefetch")

            network(app, ConnectivityManager.TYPE_WIFI)
            val jobs = m.resumeWaitingForNetwork()
            assertEquals(1, jobs.size)
            assertFalse(jobs.single().isCompleted, "the job completes with the install, not with the park")
            assertEquals(InstallState.Queued, m.stateOf("a.b"))
            assertTrue(m.resumeWaitingForNetwork().isEmpty(), "nothing left waiting")
            m.cancel("a.b")
            dispatcher.scheduler.advanceUntilIdle()
            assertTrue(jobs.single().isCompleted, "cancel ends the job")
        } finally {
            settings.downloadWifiOnly = false
            queueFile(app).delete()
        }
    }

    /** Without Wi-Fi only, mobile data is fine for a download; a prefetch still waits for Wi-Fi. */
    @Test
    fun onMobileDataOnlyThePrefetchStaysParked() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        val settings = AppSettings(app)
        settings.downloadWifiOnly = false
        queueFile(app).writeText("[${record("a.b")}, ${record("p.q", ""","downloadOnly":true""")}]")
        network(app, ConnectivityManager.TYPE_MOBILE)
        try {
            val m = manager(app)
            assertEquals(parked, m.stateOf("a.b"))
            assertEquals(parked, m.stateOf("p.q"))
            assertTrue(m.hasParkedDownloadOnly())
            val jobs = m.resumeWaitingForNetwork()
            assertEquals(1, jobs.size, "the plain download continues")
            assertEquals(InstallState.Queued, m.stateOf("a.b"))
            assertEquals(parked, m.stateOf("p.q"))
            assertTrue(m.hasParkedDownloadOnly(), "the prefetch is still parked for Wi-Fi")
            m.cancel("a.b")
            m.cancel("p.q")
            dispatcher.scheduler.advanceUntilIdle()
            assertFalse(queueFile(app).exists())
        } finally {
            queueFile(app).delete()
        }
    }

    /** An interrupted prefetch comes back parked and stays a prefetch: it ends Ready, not installed. */
    @Test
    fun interruptedPrefetchComesBackParkedAndStaysAPrefetch() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        queueFile(app).writeText("""[{"packageName":"p.q","versionCode":3,"offerType":1,"label":"P","iconUrl":"","versionName":"1","downloadOnly":true}]""")
        network(app, ConnectivityManager.TYPE_WIFI)
        try {
            val m = manager(app)
            assertEquals(parked, m.stateOf("p.q"))
            assertTrue("\"downloadOnly\":true" in queueFile(app).readText())
            // Asking for the same prefetch again joins the parked one instead of starting over.
            val j = m.prefetch("p.q", 3, 1)
            assertFalse(j.isCompleted)
            assertEquals(parked, m.stateOf("p.q"))
            assertEquals(1, m.queue.value.count { it.packageName == "p.q" })

            val jobs = m.resumeWaitingForNetwork()
            assertEquals(listOf(j), jobs)
            assertEquals(InstallState.Queued, m.stateOf("p.q"))
            assertTrue("\"downloadOnly\":true" in queueFile(app).readText(), "still a prefetch after the resume")
            m.cancel("p.q")
            dispatcher.scheduler.advanceUntilIdle()
            assertTrue(j.isCompleted)
            assertFalse(queueFile(app).exists())
        } finally {
            queueFile(app).delete()
        }
    }

    /** Installing a parked prefetch for real: it becomes a plain install and the old job is released. */
    @Test
    fun installingAParkedPrefetchMakesItARealInstall() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        queueFile(app).writeText("""[{"packageName":"p.q","versionCode":3,"offerType":1,"label":"P","iconUrl":"","versionName":"1","downloadOnly":true}]""")
        try {
            val m = manager(app)
            val old = m.prefetch("p.q", 3, 1)
            val job = m.install("p.q", 3, 1, label = "P")
            assertTrue(old.isCompleted, "whoever waited on the prefetch moves on")
            assertFalse(job.isCompleted)
            assertEquals(InstallState.Queued, m.stateOf("p.q"))
            assertFalse(m.hasParkedDownloadOnly())
            assertTrue("\"downloadOnly\":true" !in queueFile(app).readText())
            assertEquals(1, m.queue.value.count { it.packageName == "p.q" })
            m.cancel("p.q")
            dispatcher.scheduler.advanceUntilIdle()
        } finally {
            queueFile(app).delete()
        }
    }
}
