package com.apkorbit.store.install

sealed interface InstallState {
    data object Idle : InstallState
    /** Waiting for a free download slot. */
    data object Queued : InstallState
    data object Resolving : InstallState
    /** [progress] is 0..1, or null while the total size is unknown. */
    data class Downloading(
        val progress: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long = 0,
        /** True when this update is fetched as a small delta patch. */
        val delta: Boolean = false,
    ) : InstallState {
        /** Seconds left at the current speed, or null while unknown. */
        val secondsLeft: Long? get() = if (bytesPerSecond > 0 && totalBytes > 0) (totalBytes - downloadedBytes) / bytesPerSecond else null
    }
    /**
     * Stopped part-way. [waitingForNetwork]: the connection dropped (or the app was closed), and it
     * continues on its own once the device is online again; otherwise the user paused it.
     */
    data class Paused(val progress: Float?, val waitingForNetwork: Boolean = false) : InstallState
    /** The update asks for sensitive permissions the installed version did not have. */
    data class NeedsApproval(
        val newPermissions: List<String>,
        /** Tracking libraries found in the download (only when the user asked to be told). */
        val trackers: List<String> = emptyList(),
    ) : InstallState
    data object Installing : InstallState
    /** Downloaded and handed to the system installer, which now needs the user's OK. */
    data object WaitingForUser : InstallState
    /** Downloaded ahead of time (prefetch); installs when the user asks. */
    data object Ready : InstallState
    data object Installed : InstallState
    data class Failed(
        val message: String,
        val needsPurchase: Boolean = false,
        val needsAccount: Boolean = false,
        val signatureMismatch: Boolean = false,
        val noSpace: Boolean = false,
    ) : InstallState
}

/** One entry of the download queue, for the Downloads screen. */
data class QueueEntry(val packageName: String, val label: String, val iconUrl: String, val versionName: String)
