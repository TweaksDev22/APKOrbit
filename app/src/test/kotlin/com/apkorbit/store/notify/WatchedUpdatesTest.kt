package com.apkorbit.store.notify

import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.AppUpdate
import kotlin.test.assertEquals
import org.junit.Test

class WatchedUpdatesTest {
    private fun update(pkg: String, version: Long) =
        AppUpdate(AppSummary(pkg, pkg, "", "", 0f, true, ""), 1, version, "v$version", 1, 1000, "")

    @Test
    fun onlyWatchedPackagesNotifyAndOnlyOncePerVersion() {
        val updates = listOf(update("a", 5), update("b", 7), update("c", 2))
        val notified = mutableMapOf("b" to 7L) // b's version 7 was announced already
        val due = UpdateCheckWorker.watchedToNotify(updates, setOf("a", "b")) { notified[it] ?: 0L }
        assertEquals(listOf("a"), due.map { it.app.packageName })
        // A newer version of b notifies again.
        assertEquals(listOf("b"), UpdateCheckWorker.watchedToNotify(listOf(update("b", 8)), setOf("b")) { notified[it] ?: 0L }.map { it.app.packageName })
        assertEquals(emptyList(), UpdateCheckWorker.watchedToNotify(updates, emptySet()) { 0L })
    }
}
