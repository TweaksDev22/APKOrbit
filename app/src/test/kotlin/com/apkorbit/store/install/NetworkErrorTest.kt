package com.apkorbit.store.install

import java.io.IOException
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class NetworkErrorTest {
    @Test
    fun lostConnectionsAreRetried() {
        assertTrue(InstallManager.isNetworkError(java.net.UnknownHostException("play.googleapis.com")))
        assertTrue(InstallManager.isNetworkError(java.net.SocketTimeoutException("timeout")))
        assertTrue(InstallManager.isNetworkError(java.net.SocketException("Connection reset")))
        assertTrue(InstallManager.isNetworkError(IOException("unexpected end of stream on https://…")))
        assertTrue(InstallManager.isNetworkError(RuntimeException("wrapped", java.net.ConnectException())))
    }

    @Test
    fun answersAndBrokenFilesAreNot() {
        assertFalse(InstallManager.isNetworkError(IOException("HTTP 403 for base.apk")))
        assertFalse(InstallManager.isNetworkError(IOException("Checksum mismatch for base.apk")))
        assertFalse(InstallManager.isNetworkError(IllegalStateException("boom")))
        assertFalse(InstallManager.isNetworkError(kotlinx.coroutines.CancellationException("paused")))
    }
}
