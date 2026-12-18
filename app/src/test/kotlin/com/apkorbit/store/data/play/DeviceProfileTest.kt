package com.apkorbit.store.data.play

import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.session.AuthenticatedSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import okhttp3.OkHttpClient

/** The device Play is asked as comes from a lambda, so a settings change applies without a restart. */
class DeviceProfileTest {

    private val noAccount = object : AccountSource {
        override fun currentSession(): AuthenticatedSession? = null
        override suspend fun replaceSession(email: String, session: AuthenticatedSession) = Unit
    }

    @Test
    fun bundledIdsResolveToThemselves() {
        val all = DeviceRegistry.available()
        assertTrue(all.isNotEmpty())
        val sample = all.firstOrNull { it.id == "px_9a" } ?: all.first()
        val found = assertNotNull(DeviceRegistry.byId(sample.id))
        assertEquals(sample.id, found.id)
        assertTrue(found.name.isNotBlank())
        // The production resolver (what AppGraph hands the repository) agrees with the registry.
        assertEquals(sample.id, resolveDevice(sample.id).id)
    }

    @Test
    fun staleIdFallsBackToTheDefaultDevice() {
        assertSame(DeviceRegistry.default, resolveDevice("no_such_device_profile"))
        assertSame(DeviceRegistry.default, resolveDevice(null))
        assertSame(DeviceRegistry.default, resolveDevice(""))
    }

    @Test
    fun repositoryReadsTheDeviceLambdaLive() {
        val all = DeviceRegistry.available()
        assertTrue(all.size >= 2, "need two bundled profiles to tell a snapshot from a live read")
        var current = all[0]
        var reads = 0
        val repo = PlayStoreRepository(OkHttpClient(), null, noAccount, device = { reads++; current })
        // Nothing is read until a Play session is needed...
        assertEquals(0, reads)
        // ...and every read sees the current value: a live lookup, not a snapshot taken on first use.
        assertEquals(current.id, repo.currentDevice().id)
        current = all[1]
        assertEquals(current.id, repo.currentDevice().id)
        assertEquals(2, reads)
    }
}
