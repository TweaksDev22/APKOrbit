package com.apkorbit.store.data.device

import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SignerMatchTest {
    private fun apps() = InstalledApps(ApplicationProvider.getApplicationContext())

    @Test
    fun noPlayCertificatesMeansUnknown() {
        assertNull(apps().matchesOfficialSigner("com.example.absent", emptyList()))
    }

    @Test
    fun uninstalledAppIsUnknownNotFake() {
        // Play has a cert, but the app isn't on the device: can't tell, must not be flagged false.
        assertNull(apps().matchesOfficialSigner("com.example.not.installed", listOf("a".repeat(64))))
    }
}
