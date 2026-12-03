package com.apkorbit.store.install

import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.OrbitApp
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InstallManagerStateTest {

    // A dispatcher that holds queued work until advanced, so the synchronous queue state is stable.
    private val dispatcher = StandardTestDispatcher()

    private fun manager(app: OrbitApp) = InstallManager(
        app, CoroutineScope(dispatcher), app.graph.store, Downloader(app.graph.http, File(app.cacheDir, "dl-state-test")),
        AppInstaller(app), app.graph.installedApps, app.graph.notifier, app.graph.packageEvents,
        app.graph.local, app.graph.rollback, app.graph.trackers,
    )

    @Test
    fun queuingReportsStatesAndIsIdempotent() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        File(app.filesDir, "queue.json").delete()
        val m = manager(app)
        val first = m.install("a.b.c", 1, 1, label = "App")
        val again = m.install("a.b.c", 1, 1, label = "App")
        assertTrue(m.stateOf("a.b.c") !is InstallState.Idle)
        assertEquals(first, again, "the same package returns the same job, not a duplicate")
        assertEquals(1, m.queue.value.count { it.packageName == "a.b.c" })
    }

    @Test
    fun cancelClearsTheEntry() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        File(app.filesDir, "queue.json").delete()
        val m = manager(app)
        m.install("x.y.z", 1, 1, label = "X")
        m.cancel("x.y.z")
        assertEquals(InstallState.Idle, m.stateOf("x.y.z"))
        // The running entry is dropped in the job's completion handler.
        dispatcher.scheduler.advanceUntilIdle()
        assertTrue(m.queue.value.none { it.packageName == "x.y.z" })
    }

    @Test
    fun approvalAnswerIsASafeNoOpWhenNothingWaits() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        val m = manager(app)
        m.approve("not.waiting", true)
        assertEquals(InstallState.Idle, m.stateOf("not.waiting"))
    }
}
