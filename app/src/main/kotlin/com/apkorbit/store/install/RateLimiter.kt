package com.apkorbit.store.install

import kotlinx.coroutines.delay

/**
 * Caps the bytes per second shared by every read loop that calls [acquire]: each chunk pushes a
 * "next byte allowed at" clock forward by its cost, and a caller that is ahead of it sleeps the
 * difference. [limitBytesPerSecond] is read once per chunk, so a changed setting applies at once;
 * 0 (or less) means unlimited. [clock] and [sleep] are injectable for tests.
 */
class RateLimiter(
    private val limitBytesPerSecond: () -> Long,
    private val clock: () -> Long = System::nanoTime,
    private val sleep: suspend (millis: Long) -> Unit = { delay(it) },
) {
    private val lock = Any()
    // Far in the past, so a clock with a negative origin (nanoTime may be) does not read as a backlog.
    private var allowedAt = Long.MIN_VALUE

    /** Accounts [bytes] just transferred and waits as long as the limit requires. Cancellation-safe. */
    suspend fun acquire(bytes: Int) {
        val limit = limitBytesPerSecond()
        if (limit <= 0 || bytes <= 0) return
        val waitNs = synchronized(lock) {
            val now = clock()
            val start = maxOf(allowedAt, now)
            allowedAt = start + bytes * 1_000_000_000L / limit
            allowedAt - now
        }
        val ms = waitNs / 1_000_000
        if (ms > 0) sleep(ms)
    }
}
