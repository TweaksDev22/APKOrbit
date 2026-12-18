package com.apkorbit.store.install

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RateLimiterTest {
    /** A clock that only moves when the limiter sleeps, so the waits add up exactly. */
    private class FakeTime(start: Long = 0L) {
        var nanos = start
        var slept = 0L
        val clock: () -> Long = { nanos }
        val sleep: suspend (Long) -> Unit = { ms -> slept += ms; nanos += ms * 1_000_000 }
    }

    @Test
    fun oneMegabyteAtHalfAMegabytePerSecondTakesAboutTwoSeconds() = runBlocking {
        val t = FakeTime()
        val limiter = RateLimiter({ 512L * 1024 }, t.clock, t.sleep)
        repeat(16) { limiter.acquire(64 * 1024) } // 1 MB in 64 KB chunks
        assertTrue(t.slept in 1900..2100, "slept ${t.slept} ms")
    }

    @Test
    fun zeroLimitNeverDelays() = runBlocking {
        val t = FakeTime()
        val limiter = RateLimiter({ 0L }, t.clock, t.sleep)
        repeat(100) { limiter.acquire(1024 * 1024) }
        assertEquals(0L, t.slept)
    }

    /**
     * Two "segments" of 1 MB each at 1 MB/s really interleave here: the sleep is a virtual-time
     * delay, so each suspends and lets the other run. Together they need about 2 s, not 1 s each.
     */
    @Test
    fun theLimitIsSharedBetweenConcurrentReaders() = runTest {
        val limiter = RateLimiter({ 1024L * 1024 }, clock = { testScheduler.currentTime * 1_000_000 }, sleep = { delay(it) })
        (0 until 2).map { async { repeat(16) { limiter.acquire(64 * 1024) } } }.awaitAll()
        assertTrue(testScheduler.currentTime in 1900..2100, "took ${testScheduler.currentTime} ms")
    }

    /** An idle pause earns no credit: after 10 quiet seconds the next megabyte still costs a second. */
    @Test
    fun idleTimeDoesNotAllowABurst() = runBlocking {
        val t = FakeTime()
        val limiter = RateLimiter({ 1024L * 1024 }, t.clock, t.sleep)
        limiter.acquire(1024 * 1024)
        assertEquals(1000L, t.slept)
        t.nanos += 10_000_000_000L
        limiter.acquire(1024 * 1024)
        assertEquals(2000L, t.slept)
    }

    /** System.nanoTime may start negative; that must not read as a backlog to wait off. */
    @Test
    fun aClockWithANegativeOriginStartsClean() = runBlocking {
        val t = FakeTime(start = -5_000_000_000L)
        val limiter = RateLimiter({ 1024L * 1024 }, t.clock, t.sleep)
        limiter.acquire(1024 * 1024)
        assertTrue(t.slept in 900..1100, "slept ${t.slept} ms")
    }

    @Test
    fun aChangedLimitAppliesToTheNextChunk() = runBlocking {
        val t = FakeTime()
        var limit = 0L
        val limiter = RateLimiter({ limit }, t.clock, t.sleep)
        limiter.acquire(1024 * 1024)
        assertEquals(0L, t.slept)
        limit = 1024L * 1024
        limiter.acquire(1024 * 1024)
        assertTrue(t.slept in 900..1100, "slept ${t.slept} ms")
    }
}
