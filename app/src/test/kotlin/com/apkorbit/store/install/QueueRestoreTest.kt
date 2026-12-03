package com.apkorbit.store.install

import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.OrbitApp
import java.io.File
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QueueRestoreTest {
    @Test
    fun interruptedDownloadsComeBackWaitingForNetwork() {
        val app = ApplicationProvider.getApplicationContext<OrbitApp>()
        val g = app.graph
        File(app.filesDir, "queue.json").writeText(
            """[{"packageName":"a.b","versionCode":5,"offerType":1,"label":"A","iconUrl":"","versionName":"1.0"},
               {"packageName":"c.d","versionCode":7,"offerType":1,"label":"C","iconUrl":"","versionName":"2.0","pausedByUser":true}]""",
        )
        val manager = InstallManager(
            app, g.scope, g.store, Downloader(g.http, File(app.cacheDir, "dl-test")), AppInstaller(app),
            g.installedApps, g.notifier, g.packageEvents, g.local, g.rollback, g.trackers,
        )
        assertEquals(InstallState.Paused(null, waitingForNetwork = true), manager.stateOf("a.b"))
        assertEquals(InstallState.Paused(null, waitingForNetwork = false), manager.stateOf("c.d"))
        assertEquals(listOf("a.b", "c.d"), manager.queue.value.map { it.packageName })

        // The user cancels one: it is gone from the saved queue too.
        manager.cancel("c.d")
        val saved = File(app.filesDir, "queue.json").readText()
        kotlin.test.assertFalse("c.d" in saved, saved)
    }
}
