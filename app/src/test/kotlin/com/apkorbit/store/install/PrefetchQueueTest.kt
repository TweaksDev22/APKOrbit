package com.apkorbit.store.install

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import com.apkorbit.store.OrbitApp
import com.apkorbit.store.notify.UpdateCheckWorker
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PrefetchQueueTest {
    private val dispatcher = StandardTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }

    private fun manager(app: OrbitApp) = InstallManager(
        app, CoroutineScope(dispatcher), app.graph.store, Downloader(app.graph.http, File(app.cacheDir, "dl-prefetch-test")),
        AppInstaller(app), app.graph.installedApps, app.graph.notifier, app.graph.packageEvents,
        app.graph.local, app.graph.rollback, app.graph.trackers,
    )

    private fun queueFile(app: OrbitApp) = File(app.filesDir, "queue.json")

    /** Lets cancelled, never-started runs wind down so the queue (and queue.json) settle. */
    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    @Test
    fun savedRecordRoundTripsWithAndWithoutDownloadOnly() {
        // An old queue.json has no downloadOnly/ready fields: they default to a real install.
        val old = json.decodeFromString<InstallManager.Saved>("""{"packageName":"a.b","versionCode":5,"offerType":1,"label":"A","iconUrl":"","versionName":"1.0"}""")
        assertFalse(old.downloadOnly)
        assertFalse(old.ready)

        val prefetched = InstallManager.Saved("c.d", 7, 1, "C", "", "2.0", downloadOnly = true, ready = true)
        val back = json.decodeFromString<InstallManager.Saved>(json.encodeToString(prefetched))
        assertEquals(prefetched, back)
        assertTrue(back.downloadOnly && back.ready)
    }

    private fun writeReady(app: OrbitApp) = queueFile(app).writeText(
        """[{"packageName":"c.d","versionCode":7,"offerType":1,"label":"C","iconUrl":"","versionName":"2.0","downloadOnly":true,"ready":true}]""",
    )

    @Test
    fun readyPrefetchComesBackReadyAndInstallsOnRequest() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        writeReady(app)
        val m = manager(app)
        assertEquals(InstallState.Ready, m.stateOf("c.d"))
        assertEquals(listOf("c.d"), m.queue.value.map { it.packageName })
        // The same version is not fetched twice.
        assertTrue(m.prefetch("c.d", 7, 1).isCompleted)
        assertEquals(InstallState.Ready, m.stateOf("c.d"))

        // Installing what is ready queues a real install and leaves the Ready entry.
        val job = m.installReady("c.d")
        assertNotNull(job)
        assertEquals(InstallState.Queued, m.stateOf("c.d"))
        assertEquals(1, m.queue.value.count { it.packageName == "c.d" })
        assertNull(m.installReady("c.d"))
        m.cancel("c.d")
        settle()
        assertFalse(queueFile(app).exists())
    }

    @Test
    fun aNewerVersionIsPrefetchedAgainAndCancelClearsAReadyOne() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        writeReady(app)
        val m = manager(app)
        assertEquals(InstallState.Ready, m.stateOf("c.d"))
        // A newer version replaces the Ready entry with a fresh download.
        val newer = m.prefetch("c.d", 8, 1)
        assertFalse(newer.isCompleted)
        assertEquals(InstallState.Queued, m.stateOf("c.d"))
        assertEquals(1, m.queue.value.count { it.packageName == "c.d" })
        assertTrue("\"ready\":true" !in queueFile(app).readText())
        assertNull(m.installReady("c.d"))
        m.cancel("c.d")
        settle()
        assertEquals(InstallState.Idle, m.stateOf("c.d"))
        assertTrue(newer.isCompleted)
        assertFalse(queueFile(app).exists())

        // Cancelling a Ready entry: gone from the queue, on disk too.
        writeReady(app)
        val m2 = manager(app)
        assertEquals(InstallState.Ready, m2.stateOf("c.d"))
        m2.cancel("c.d")
        assertEquals(InstallState.Idle, m2.stateOf("c.d"))
        assertTrue(m2.queue.value.isEmpty())
        assertFalse(queueFile(app).exists())
    }

    @Test
    fun prefetchQueuesAndIsReplacedByARealInstall() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        queueFile(app).delete()
        val m = manager(app)
        val first = m.prefetch("x.y", 3, 1, label = "X")
        assertEquals(InstallState.Queued, m.stateOf("x.y"))
        // Prefetching again, or installing for real, shares the same job rather than duplicating it.
        assertEquals(first, m.prefetch("x.y", 3, 1, label = "X"))
        assertEquals(first, m.install("x.y", 3, 1, label = "X"))
        assertEquals(1, m.queue.value.count { it.packageName == "x.y" })
        val saved = queueFile(app).readText()
        assertTrue("\"downloadOnly\":true" !in saved, "promoted to a real install: $saved")
        m.cancel("x.y")
        assertEquals(InstallState.Idle, m.stateOf("x.y"))
        settle()
    }

    /** The promotion of a prefetch that is still waiting for a slot reaches queue.json at once. */
    @Test
    fun promotingAWaitingPrefetchIsSavedToDisk() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        queueFile(app).delete()
        val m = manager(app)
        m.prefetch("a.a", 1, 1, label = "A")
        m.prefetch("b.b", 1, 1, label = "B")
        val third = m.prefetch("c.c", 1, 1, label = "C") // MAX_PARALLEL run; this one waits for a slot
        assertEquals(listOf("a.a", "b.b", "c.c"), m.queue.value.map { it.packageName })
        assertEquals(third, m.install("c.c", 1, 1, label = "C"))
        val record = Regex("""\{[^}]*"packageName":"c\.c"[^}]*\}""").find(queueFile(app).readText())?.value
        assertNotNull(record, "c.c is saved")
        assertTrue("\"downloadOnly\":true" !in record, "still a prefetch on disk: $record")
        listOf("a.a", "b.b", "c.c").forEach { m.cancel(it) }
        settle()
        assertFalse(queueFile(app).exists())
    }

    /** confirm() reopens the installer's confirmation while one is pending, and nothing afterwards. */
    @Test
    fun confirmReopensTheSystemDialogOnlyWhileTheInstallerWaits() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        val m = manager(app)
        assertFalse(m.confirm("nothing.waiting"))
        try {
            AppInstaller.awaitUser("w.x", Intent("com.apkorbit.test.CONFIRM_INSTALL"))
            assertTrue(m.confirm("w.x"))
            val started = shadowOf(app).nextStartedActivity
            assertNotNull(started, "the confirmation intent is started")
            assertEquals("com.apkorbit.test.CONFIRM_INSTALL", started.action)
            assertTrue(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0, "started from outside an activity")
            // Cancelling the install forgets the pending confirmation.
            m.cancel("w.x")
            assertFalse("w.x" in AppInstaller.awaiting.value)
            assertFalse(m.confirm("w.x"))
            assertNull(shadowOf(app).nextStartedActivity)
        } finally {
            AppInstaller.forget("w.x")
        }
    }

    @Test
    fun updateCheckScheduleFollowsPrefetch() {
        // Only auto-update asks for Wi-Fi up front; prefetching checks the network when it runs, so
        // alerts and watches keep working on mobile data.
        assertEquals(NetworkType.UNMETERED, UpdateCheckWorker.requiredNetwork(autoUpdate = true, autoUpdateWifiOnly = true, prefetchUpdates = false))
        assertEquals(NetworkType.UNMETERED, UpdateCheckWorker.requiredNetwork(autoUpdate = true, autoUpdateWifiOnly = true, prefetchUpdates = true))
        assertEquals(NetworkType.CONNECTED, UpdateCheckWorker.requiredNetwork(autoUpdate = true, autoUpdateWifiOnly = false, prefetchUpdates = false))
        assertEquals(NetworkType.CONNECTED, UpdateCheckWorker.requiredNetwork(autoUpdate = true, autoUpdateWifiOnly = false, prefetchUpdates = true))
        assertEquals(NetworkType.CONNECTED, UpdateCheckWorker.requiredNetwork(autoUpdate = false, autoUpdateWifiOnly = true, prefetchUpdates = false))
        assertEquals(NetworkType.CONNECTED, UpdateCheckWorker.requiredNetwork(autoUpdate = false, autoUpdateWifiOnly = true, prefetchUpdates = true))
        assertEquals(NetworkType.CONNECTED, UpdateCheckWorker.requiredNetwork(autoUpdate = false, autoUpdateWifiOnly = false, prefetchUpdates = true))
        // The round runs when anything needs it: alerts, auto-update, prefetch or a per-app bell.
        assertTrue(UpdateCheckWorker.needed(updateAlerts = true, autoUpdate = false, prefetchUpdates = false))
        assertTrue(UpdateCheckWorker.needed(updateAlerts = false, autoUpdate = true, prefetchUpdates = false))
        assertTrue(UpdateCheckWorker.needed(updateAlerts = false, autoUpdate = false, prefetchUpdates = true))
        assertFalse(UpdateCheckWorker.needed(updateAlerts = false, autoUpdate = false, prefetchUpdates = false))
        assertTrue(UpdateCheckWorker.needed(updateAlerts = false, autoUpdate = false, prefetchUpdates = false, watchingAny = true))
    }
}
