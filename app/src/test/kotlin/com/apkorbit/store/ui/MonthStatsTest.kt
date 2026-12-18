package com.apkorbit.store.ui

import com.apkorbit.store.data.local.HistoryEntry
import com.apkorbit.store.ui.screens.MonthStats
import java.util.Calendar
import kotlin.test.assertEquals
import org.junit.Test

class MonthStatsTest {
    private fun entry(time: Long, kind: HistoryEntry.Kind, size: Long, saved: Long = 0, ok: Boolean = true) =
        HistoryEntry("p", "P", timeMillis = time, kind = kind, success = ok, sizeBytes = size, savedBytes = saved)

    /** A deterministic instant: clear() first, or the wall-clock millisecond field leaks in. */
    private fun at(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0, second: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(year, month, day, hour, minute, second) }.timeInMillis

    @Test
    fun countsOnlySuccessfulLinesOfTheCurrentMonth() {
        val now = at(2026, Calendar.MARCH, 15, 12)
        val thisMonth = at(2026, Calendar.MARCH, 1, 0, 0, 1)
        val lastMonth = at(2026, Calendar.FEBRUARY, 28, 23, 59)
        val stats = MonthStats.of(
            listOf(
                entry(thisMonth, HistoryEntry.Kind.UPDATE, 100, saved = 400),
                entry(now, HistoryEntry.Kind.INSTALL, 50),
                entry(now, HistoryEntry.Kind.UPDATE, 10, ok = false),
                entry(lastMonth, HistoryEntry.Kind.UPDATE, 1000, saved = 1000),
                entry(now + 86_400_000L, HistoryEntry.Kind.INSTALL, 5), // the future is not this month yet
            ),
            now,
        )
        assertEquals(MonthStats(updates = 1, installs = 1, downloadedBytes = 150, savedBytes = 400), stats)
    }

    /** Both ends are inclusive: the first millisecond of the month counts, the one before it does not. */
    @Test
    fun theMonthStartsAtMidnightOnTheFirstInclusive() {
        val start = at(2026, Calendar.MARCH, 1)
        val stats = MonthStats.of(
            listOf(
                entry(start, HistoryEntry.Kind.UPDATE, 1),
                entry(start - 1, HistoryEntry.Kind.UPDATE, 10),
                entry(start, HistoryEntry.Kind.INSTALL, 100),
            ),
            now = start,
        )
        assertEquals(MonthStats(updates = 1, installs = 1, downloadedBytes = 101, savedBytes = 0), stats)
    }

    /** `now` itself is in the month, and the month boundary is computed from `now`, not from today. */
    @Test
    fun nowIsIncludedAndTheBoundaryFollowsNow() {
        val now = at(2026, Calendar.MARCH, 31, 23, 59, 59) + 999
        val stats = MonthStats.of(
            listOf(
                entry(now, HistoryEntry.Kind.INSTALL, 7),
                entry(now + 1, HistoryEntry.Kind.INSTALL, 70), // April
                entry(at(2026, Calendar.MARCH, 1), HistoryEntry.Kind.UPDATE, 700),
            ),
            now,
        )
        assertEquals(MonthStats(updates = 1, installs = 1, downloadedBytes = 707, savedBytes = 0), stats)
    }
}
