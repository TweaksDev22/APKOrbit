package com.apkorbit.store.ui

import com.apkorbit.store.ui.components.isLargeDownload
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** The "big download on mobile data" guard: metered, a threshold above 0, and strictly more than it in MiB. */
class LargeDownloadTest {
    private val mb = 1024L * 1024

    @Test
    fun onlyWarnsOnMeteredNetworks() {
        assertFalse(isLargeDownload(10 * mb, 5, metered = false))
        assertTrue(isLargeDownload(10 * mb, 5, metered = true))
    }

    @Test
    fun zeroThresholdTurnsTheWarningOff() {
        assertFalse(isLargeDownload(10 * mb, 0, metered = true))
        assertFalse(isLargeDownload(10_000 * mb, 0, metered = true))
        assertFalse(isLargeDownload(10 * mb, -1, metered = true))
    }

    @Test
    fun theThresholdIsStrictAndInMebibytes() {
        assertFalse(isLargeDownload(100 * mb, 100, metered = true)) // exactly the threshold: no warning
        assertTrue(isLargeDownload(100 * mb + 1, 100, metered = true))
        assertFalse(isLargeDownload(100 * 1000L * 1000, 100, metered = true)) // 100 MB (decimal) < 100 MiB
        assertFalse(isLargeDownload(0, 100, metered = true))
    }
}
