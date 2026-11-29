package com.apkorbit.store.data.play

import kotlin.test.assertEquals
import org.junit.Test

class FreshAppsTest {
    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private fun app(id: String) = AppSummary(id, id, "Dev", "", 4f, true, "")

    @Test
    fun launchTimeInSecondsOrMillis() {
        assertEquals(0, Fresh.launchMillis(0))
        assertEquals(1_700_000_000_000L, Fresh.launchMillis(1_700_000_000L))
        assertEquals(1_700_000_000_000L, Fresh.launchMillis(1_700_000_000_000L))
    }

    @Test
    fun picksThisWeekNewestFirst() {
        val list = listOf(app("a") to now - 2 * day, app("b") to now - day, app("c") to now - 6 * day, app("old") to now - 20 * day)
        val f = Fresh.pickFresh(list, now)
        assertEquals(7, f.days)
        assertEquals(listOf("b", "a", "c"), f.apps.map { it.packageName })
    }

    @Test
    fun fallsBackToTheMonthAndSkipsUpcomingLaunches() {
        val list = listOf(app("a") to now - 2 * day, app("b") to now - 20 * day, app("later") to now + 5 * day, app("ancient") to now - 90 * day)
        val f = Fresh.pickFresh(list, now)
        assertEquals(30, f.days)
        assertEquals(listOf("a", "b"), f.apps.map { it.packageName })
    }
}
