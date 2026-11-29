package com.apkorbit.store.install

sealed interface InstallState {
    data object Idle : InstallState
    data object Resolving : InstallState
    /** [progress] is 0..1, or null while the total size is unknown. */
    data class Downloading(val progress: Float?, val downloadedBytes: Long, val totalBytes: Long) : InstallState
    data object Installing : InstallState
    data object Installed : InstallState
    data class Failed(val message: String, val needsPurchase: Boolean = false, val needsAccount: Boolean = false) : InstallState
}
