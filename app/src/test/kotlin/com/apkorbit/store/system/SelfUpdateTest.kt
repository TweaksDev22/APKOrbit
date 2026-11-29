package com.apkorbit.store.system

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class SelfUpdateTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(SelfUpdate.isNewer("0.13.0", "0.12.0"))
        assertTrue(SelfUpdate.isNewer("1.0", "0.99.9"))
        assertTrue(SelfUpdate.isNewer("0.10.0", "0.9.0")) // not string order
        assertFalse(SelfUpdate.isNewer("0.12.0", "0.12.0"))
        assertFalse(SelfUpdate.isNewer("0.12.0", "0.13.1"))
        assertTrue(SelfUpdate.isNewer("0.13.1", "0.13"))
    }
}
