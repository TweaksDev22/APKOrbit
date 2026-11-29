package com.apkorbit.store.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.AppUpdate
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun update(pkg: String, version: Long) =
        AppUpdate(AppSummary(pkg, pkg, "", "", 0f, true, ""), 1, version, "v$version", 1, 1000, "")

    @Test
    fun ignoringAVersionHidesOnlyThatVersion() {
        val store = LocalStore(context)
        store.ignoreVersion("a", 5)
        store.ignoreApp("b")
        val (show, hidden) = store.partition(listOf(update("a", 5), update("b", 9), update("c", 2)))
        assertEquals(listOf("c"), show.map { it.app.packageName })
        assertEquals(listOf("a", "b"), hidden.map { it.app.packageName })
        // A newer version of "a" shows again; "b" stays off.
        assertEquals(listOf("a"), store.partition(listOf(update("a", 6), update("b", 10))).first.map { it.app.packageName })
        // Survives a restart.
        assertEquals(mapOf("a" to 5L, "b" to LocalStore.ALL_VERSIONS), LocalStore(context).ignored.value)
        store.unignore("b")
        assertEquals(listOf("b"), store.partition(listOf(update("b", 10))).first.map { it.app.packageName })
    }

    @Test
    fun historyKeepsNewestFirstAndPersists() {
        val store = LocalStore(context)
        store.record(HistoryEntry("a", "A", timeMillis = 1, kind = HistoryEntry.Kind.INSTALL, success = true))
        store.record(HistoryEntry("b", "B", timeMillis = 2, kind = HistoryEntry.Kind.UPDATE, success = false, error = "x"))
        assertEquals(listOf("b", "a"), LocalStore(context).history.value.map { it.packageName })
        store.clearHistory()
        assertEquals(0, LocalStore(context).history.value.size)
    }

    @Test
    fun watchListTogglesAndPersists() {
        val store = LocalStore(context)
        store.toggleWatch("com.game.soon")
        assertEquals(setOf("com.game.soon"), LocalStore(context).watched.value)
        store.toggleWatch("com.game.soon")
        assertEquals(emptySet(), LocalStore(context).watched.value)
    }

    @Test
    fun pendingUpdatesRoundTrip() {
        val store = LocalStore(context)
        store.saveUpdates(listOf(update("a", 5)))
        assertEquals(listOf(PendingUpdate("a", "a", 5, 1)), LocalStore(context).pendingUpdates())
    }
}
