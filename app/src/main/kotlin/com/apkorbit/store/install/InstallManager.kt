package com.apkorbit.store.install

import com.apkorbit.store.data.device.InstalledApps
import com.apkorbit.store.data.play.DownloadFile
import com.apkorbit.store.data.play.PlayStoreRepository
import com.apkorbit.store.data.play.StoreError
import com.apkorbit.store.data.local.HistoryEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Resolve -> download -> install, one job per package, with state screens can observe. */
class InstallManager(
    private val scope: CoroutineScope,
    private val store: PlayStoreRepository,
    private val downloader: Downloader,
    private val installer: AppInstaller,
    private val installed: InstalledApps,
    private val notifier: com.apkorbit.store.notify.Notifier,
    private val events: com.apkorbit.store.data.device.PackageEvents,
    private val local: com.apkorbit.store.data.local.LocalStore,
) {
    private val _states = MutableStateFlow<Map<String, InstallState>>(emptyMap())
    val states: StateFlow<Map<String, InstallState>> = _states.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    fun stateOf(packageName: String): InstallState = _states.value[packageName] ?: InstallState.Idle

    /** Starts (or joins) the job for [packageName]; returns it so callers can wait for it. */
    fun install(
        packageName: String,
        versionCode: Long,
        offerType: Int,
        label: String = packageName,
        iconUrl: String = "",
        versionName: String = "",
    ): Job? {
        jobs[packageName]?.takeIf { it.isActive }?.let { return it }
        val kind = if (installed.versionCode(packageName) != null) HistoryEntry.Kind.UPDATE else HistoryEntry.Kind.INSTALL
        var bytes = 0L
        fun history(success: Boolean, error: String = "") = local.record(
            HistoryEntry(packageName, label, iconUrl, versionName, bytes, System.currentTimeMillis(), kind, success, error),
        )
        val job = scope.launch {
            set(packageName, InstallState.Resolving)
            notifier.progress(packageName, label, null, installing = false)
            try {
                val files = store.resolveFiles(
                    packageName = packageName,
                    versionCode = versionCode,
                    offerType = offerType,
                    certificateHash = installed.certificateSha256(packageName),
                )
                // OBB expansion files go to shared storage, which needs extra permissions; APKs only for now.
                val apks = files.filter { it.kind == DownloadFile.Kind.BASE || it.kind == DownloadFile.Kind.SPLIT }
                bytes = apks.sumOf { it.size }
                var lastTime = System.nanoTime()
                var lastBytes = 0L
                var speed = 0.0
                val local = downloader.download(packageName, versionCode, apks) { done, total ->
                    val now = System.nanoTime()
                    val elapsed = (now - lastTime) / 1e9
                    if (elapsed < 0.25 && done < total) return@download // ~4 updates a second is plenty
                    val instant = (done - lastBytes) / elapsed.coerceAtLeast(1e-3)
                    speed = if (speed == 0.0) instant else speed * 0.7 + instant * 0.3 // smoothed
                    lastTime = now
                    lastBytes = done
                    val fraction = if (total > 0) done.toFloat() / total else null
                    set(packageName, InstallState.Downloading(fraction, done, total, speed.toLong()))
                    notifier.progress(packageName, label, fraction, installing = false)
                }
                set(packageName, InstallState.Installing)
                notifier.progress(packageName, label, null, installing = true)
                val result = installer.install(packageName, local)
                // Trust the device over the callback: if the new version is there, it worked.
                val landed = (installed.versionCode(packageName) ?: -1) >= versionCode
                when (if (landed) AppInstaller.Result.Success else result) {
                    AppInstaller.Result.Success -> {
                        installed.markStoreApp(packageName)
                        downloader.clear(packageName)
                        set(packageName, InstallState.Installed)
                        notifier.installed(packageName, label)
                        history(success = true)
                        events.poke()
                    }
                    is AppInstaller.Result.Failure -> {
                        val reason = (result as? AppInstaller.Result.Failure)?.message ?: ""
                        set(packageName, InstallState.Failed(reason))
                        notifier.failed(packageName, label, reason)
                        history(success = false, error = reason)
                    }
                }
            } catch (e: StoreError.NotPurchased) {
                notifier.cancel(packageName)
                set(packageName, InstallState.Failed(e.message.orEmpty(), needsPurchase = true))
            } catch (e: StoreError.NeedsAccount) {
                notifier.cancel(packageName)
                set(packageName, InstallState.Failed(e.message.orEmpty(), needsAccount = true))
            } catch (e: kotlinx.coroutines.CancellationException) {
                notifier.cancel(packageName)
                set(packageName, InstallState.Idle)
                throw e
            } catch (e: Exception) {
                set(packageName, InstallState.Failed(e.message ?: e.toString()))
                notifier.failed(packageName, label, e.message ?: e.toString())
                history(success = false, error = e.message ?: e.toString())
            }
        }
        jobs[packageName] = job
        return job
    }

    /** Installs APKs from a file the user picked (restore from backup). */
    fun installLocal(packageName: String, apks: List<java.io.File>, label: String): Job = scope.launch {
        set(packageName, InstallState.Installing)
        notifier.progress(packageName, label, null, installing = true)
        when (val result = installer.install(packageName, apks)) {
            AppInstaller.Result.Success -> {
                set(packageName, InstallState.Installed)
                notifier.installed(packageName, label)
                local.record(HistoryEntry(packageName, label, "", "", apks.sumOf { it.length() }, System.currentTimeMillis(), HistoryEntry.Kind.RESTORE, true))
                events.poke()
            }
            is AppInstaller.Result.Failure -> {
                set(packageName, InstallState.Failed(result.message))
                notifier.failed(packageName, label, result.message)
                local.record(HistoryEntry(packageName, label, "", "", 0, System.currentTimeMillis(), HistoryEntry.Kind.RESTORE, false, result.message))
            }
        }
    }

    fun cancel(packageName: String) {
        notifier.cancel(packageName)
        jobs.remove(packageName)?.cancel()
        set(packageName, InstallState.Idle)
    }

    fun clear(packageName: String) = set(packageName, InstallState.Idle)

    private fun set(packageName: String, state: InstallState) = _states.update { it + (packageName to state) }
}
