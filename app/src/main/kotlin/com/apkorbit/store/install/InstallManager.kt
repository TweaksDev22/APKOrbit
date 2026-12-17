package com.apkorbit.store.install

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import com.apkorbit.store.data.device.InstalledApps
import com.apkorbit.store.data.local.HistoryEntry
import com.apkorbit.store.data.play.DownloadFile
import com.apkorbit.store.data.play.PlayStoreRepository
import com.apkorbit.store.data.play.StoreError
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The download queue: resolve -> download (delta when possible) -> checks -> install.
 * At most [MAX_PARALLEL] run at once; the rest wait in order and can be moved to the top,
 * paused and resumed (finished files are kept, so a resume continues where it stopped).
 */
class InstallManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: PlayStoreRepository,
    private val downloader: Downloader,
    private val installer: AppInstaller,
    private val installed: InstalledApps,
    private val notifier: com.apkorbit.store.notify.Notifier,
    private val events: com.apkorbit.store.data.device.PackageEvents,
    private val local: com.apkorbit.store.data.local.LocalStore,
    private val rollback: RollbackStore,
    private val trackers: com.apkorbit.store.security.TrackerReports,
) {
    private data class Request(
        val packageName: String,
        val versionCode: Long,
        val offerType: Int,
        val label: String,
        val iconUrl: String,
        val versionName: String,
        val done: CompletableJob = Job(),
    )

    private val _states = MutableStateFlow<Map<String, InstallState>>(emptyMap())
    val states: StateFlow<Map<String, InstallState>> = _states.asStateFlow()

    /** Everything in the queue, running first, in order. */
    private val _queue = MutableStateFlow<List<QueueEntry>>(emptyList())
    val queue: StateFlow<List<QueueEntry>> = _queue.asStateFlow()

    /** Waits that end by themselves when the device is back online (not paused by the user). */
    private val waitingForNetwork = mutableSetOf<String>()
    private val queueFile = File(context.filesDir, "queue.json")
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    @kotlinx.serialization.Serializable
    internal data class Saved(
        val packageName: String,
        val versionCode: Long,
        val offerType: Int,
        val label: String,
        val iconUrl: String,
        val versionName: String,
        val pausedByUser: Boolean = false,
    )

    private val waiting = mutableListOf<Request>()
    private val running = mutableMapOf<String, Pair<Request, Job>>()
    private val paused = mutableMapOf<String, Request>()
    // Written from the install coroutine (Dispatchers.Default) and read/removed from the UI thread
    // (approve) and under lock (cancel), so it must be thread-safe.
    private val approvals = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    // Downloads may overlap (MAX_PARALLEL), but only one install runs at a time: two system
    // confirmation dialogs at once collide on some devices (e.g. the EasyAbroad container), so the
    // second install would stall. This serialises just the install step, not the download.
    private val installLock = Mutex()

    /** Runs [AppInstaller.install] one at a time; concurrent system confirmations collide otherwise. */
    private suspend fun installSerialized(packageName: String, apks: List<File>): AppInstaller.Result =
        installLock.withLock {
            val result = installer.install(packageName, apks)
            // Breathe before the next queued install opens its own confirmation. On the EasyAbroad
            // container, back-to-back install prompts get swallowed and only reappear — all at once —
            // when the app is reopened; a short settle lets the system installer reset between them.
            kotlinx.coroutines.delay(INSTALL_SETTLE_MS)
            result
        }

    init {
        restore()
        // Back online: continue whatever the lost connection stopped (the worker covers a dead process).
        runCatching {
            context.getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(
                object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) { resumeWaitingForNetwork() }
                },
            )
        }
    }

    /**
     * Downloads that were running or waiting when APKOrbit was closed (or the phone restarted) come
     * back paused-for-network, so they continue where they stopped; ones the user paused stay paused.
     */
    private fun restore() {
        val saved = runCatching { json.decodeFromString<List<Saved>>(queueFile.readText()) }.getOrNull().orEmpty()
        if (saved.isEmpty()) return
        synchronized(this) {
            saved.forEach {
                paused[it.packageName] = Request(it.packageName, it.versionCode, it.offerType, it.label, it.iconUrl, it.versionName)
                if (!it.pausedByUser) waitingForNetwork += it.packageName
                _states.update { m -> m + (it.packageName to InstallState.Paused(null, waitingForNetwork = !it.pausedByUser)) }
            }
            publish()
        }
        if (waitingForNetwork.isNotEmpty()) ResumeDownloadsWorker.schedule(context)
    }

    /** Continues every download that stopped for want of a connection. Returns their jobs. */
    @Synchronized
    fun resumeWaitingForNetwork(): List<Job> = waitingForNetwork.toList().mapNotNull { pkg ->
        waitingForNetwork.remove(pkg)
        val r = paused[pkg] ?: return@mapNotNull null
        resume(pkg)
        r.done
    }

    fun stateOf(packageName: String): InstallState = _states.value[packageName] ?: InstallState.Idle

    /** Queues [packageName]; returns a job that completes when it is installed, failed or cancelled. */
    @Synchronized
    fun install(
        packageName: String,
        versionCode: Long,
        offerType: Int,
        label: String = packageName,
        iconUrl: String = "",
        versionName: String = "",
    ): Job {
        running[packageName]?.let { return it.first.done }
        waiting.firstOrNull { it.packageName == packageName }?.let { return it.done }
        paused.remove(packageName)
        val request = Request(packageName, versionCode, offerType, label, iconUrl, versionName)
        waiting += request
        set(packageName, InstallState.Queued)
        pump()
        DownloadService.ensureRunning(context) // keep going when the user leaves the app
        return request.done
    }

    /** Moves a waiting download to the front of the line. */
    @Synchronized
    fun moveToTop(packageName: String) {
        val r = waiting.firstOrNull { it.packageName == packageName } ?: return
        waiting.remove(r)
        waiting.add(0, r)
        publish()
    }

    @Synchronized
    fun pause(packageName: String) {
        val (request, job) = running[packageName] ?: return
        val progress = (stateOf(packageName) as? InstallState.Downloading)?.progress
        waitingForNetwork.remove(packageName)
        paused[packageName] = request
        job.cancel(PauseSignal())
        set(packageName, InstallState.Paused(progress))
        notifier.cancel(packageName)
    }

    @Synchronized
    fun resume(packageName: String) {
        waitingForNetwork.remove(packageName)
        val r = paused.remove(packageName) ?: return
        waiting.add(0, r.copy(done = r.done))
        set(packageName, InstallState.Queued)
        pump()
        DownloadService.ensureRunning(context)
    }

    @Synchronized
    fun cancel(packageName: String) {
        notifier.cancel(packageName)
        waiting.removeAll { (it.packageName == packageName).also { hit -> if (hit) it.done.complete() } }
        paused.remove(packageName)?.done?.complete()
        waitingForNetwork.remove(packageName)
        approvals.remove(packageName)?.complete(false)
        running[packageName]?.second?.cancel()
        downloader.clear(packageName)
        set(packageName, InstallState.Idle)
    }

    /** The user's answer to a [InstallState.NeedsApproval]. */
    fun approve(packageName: String, allow: Boolean) {
        approvals.remove(packageName)?.complete(allow)
    }

    fun clear(packageName: String) = set(packageName, InstallState.Idle)

    @Synchronized
    private fun pump() {
        while (running.size < MAX_PARALLEL && waiting.isNotEmpty()) {
            val r = waiting.removeAt(0)
            val job = scope.launch { run(r) }
            running[r.packageName] = r to job
            job.invokeOnCompletion { cause ->
                synchronized(this) {
                    running.remove(r.packageName)
                    if (cause !is PauseSignal) r.done.complete()
                    pump()
                }
            }
        }
        publish()
    }

    private fun publish() {
        val all = running.values.map { it.first } + waiting + paused.values
        _queue.value = all.map { QueueEntry(it.packageName, it.label, it.iconUrl, it.versionName) }
        persist(all)
    }

    /** The queue on disk, so a closed app or a restarted phone does not lose it. */
    private fun persist(all: List<Request>) {
        runCatching {
            if (all.isEmpty()) { queueFile.delete(); return }
            val saved = all.map {
                Saved(it.packageName, it.versionCode, it.offerType, it.label, it.iconUrl, it.versionName,
                    pausedByUser = it.packageName in paused && it.packageName !in waitingForNetwork)
            }
            queueFile.writeText(json.encodeToString(saved))
        }
    }

    private suspend fun run(r: Request) {
        val pkg = r.packageName
        val updating = installed.versionCode(pkg) != null
        val kind = if (updating) HistoryEntry.Kind.UPDATE else HistoryEntry.Kind.INSTALL
        var fetched = 0L
        fun history(success: Boolean, error: String = "") =
            local.record(HistoryEntry(pkg, r.label, r.iconUrl, r.versionName, fetched, System.currentTimeMillis(), kind, success, error))

        set(pkg, InstallState.Resolving)
        val icon = notifier.appIcon(pkg, r.iconUrl)
        notifier.progress(pkg, r.label, null, installing = false, update = updating, icon = icon)
        try {
            val base = if (updating) withContext(Dispatchers.IO) { installed.patchBase(pkg) } else null
            val files = store.resolveFiles(pkg, r.versionCode, r.offerType, installed.certificateSha256(pkg), base)
            // OBB expansion files go to shared storage, which needs extra permissions; APKs only for now.
            val apks = files.filter { it.kind == DownloadFile.Kind.BASE || it.kind == DownloadFile.Kind.SPLIT }
            val delta = base != null && apks.any { it.patch != null }

            // Room for the download plus the installed copy Android makes (about twice the APKs).
            val need = apks.sumOf { it.size } * 2 + 100L * 1024 * 1024
            val free = context.filesDir.usableSpace
            if (free in 1 until need) throw NoSpace(need, free)

            var lastTime = System.nanoTime()
            var lastBytes = 0L
            var speed = 0.0
            val local = downloader.download(pkg, r.versionCode, apks, base) { done, total ->
                val now = System.nanoTime()
                val elapsed = (now - lastTime) / 1e9
                if (elapsed < 0.25 && done < total) return@download // ~4 updates a second is plenty
                val instant = (done - lastBytes) / elapsed.coerceAtLeast(1e-3)
                speed = if (speed == 0.0) instant else speed * 0.7 + instant * 0.3 // smoothed
                lastTime = now
                lastBytes = done
                val fraction = if (total > 0) (done.toFloat() / total).coerceAtMost(1f) else null
                set(pkg, InstallState.Downloading(fraction, done, total, speed.toLong(), delta))
                val detail = listOfNotNull(
                    "${android.text.format.Formatter.formatShortFileSize(context, done)} / ${android.text.format.Formatter.formatShortFileSize(context, total)}",
                    if (delta) context.getString(com.apkorbit.store.R.string.delta_badge) else null,
                ).joinToString(" · ")
                notifier.progress(pkg, r.label, fraction, installing = false, update = updating, icon = icon, detail = detail)
            }
            fetched = downloader.lastFetchedBytes

            val settings = com.apkorbit.store.data.settings.AppSettings(context)
            if (updating) checkSignature(pkg, local)
            val found = runCatching { trackers.scan(pkg, r.versionCode, local) }.getOrDefault(emptyList())
            val newTrackers = if (!settings.askOnTrackers || found.isEmpty()) emptyList() else {
                // For an update, only libraries the installed version did not already have.
                val before = if (updating) runCatching { trackers.scanInstalled(pkg) }.getOrNull().orEmpty() else emptyList()
                (found - before.toSet()).map { it.name }
            }
            askBeforeInstalling(r, if (updating) newDangerousPermissions(pkg, local) else emptyList(), newTrackers)
            if (updating && settings.keepPreviousVersion) rollback.save(pkg)

            set(pkg, InstallState.Installing)
            notifier.progress(pkg, r.label, null, installing = true, update = updating, icon = icon)
            val result = installSerialized(pkg, local)
            // Trust the device over the callback: if the new version is there, it worked.
            val landed = (installed.versionCode(pkg) ?: -1) >= r.versionCode
            if (landed || result is AppInstaller.Result.Success) {
                installed.markStoreApp(pkg)
                this@InstallManager.local.dropPending(pkg)
                com.apkorbit.store.widget.UpdatesWidget.refresh(context)
                downloader.clear(pkg)
                set(pkg, InstallState.Installed)
                notifier.installed(pkg, r.label, update = updating, icon = icon)
                history(success = true)
                val prefs = com.apkorbit.store.data.settings.AppSettings(context)
                if (prefs.installSound) com.apkorbit.store.system.Feedback.chime(context)
                com.apkorbit.store.system.Feedback.success(context)
                events.poke()
            } else {
                val reason = (result as AppInstaller.Result.Failure).message
                set(pkg, InstallState.Failed(reason))
                notifier.failed(pkg, r.label, reason)
                history(success = false, error = reason)
            }
        } catch (e: PauseSignal) {
            throw e
        } catch (e: NoSpace) {
            set(pkg, InstallState.Failed(e.message.orEmpty(), noSpace = true))
            notifier.failed(pkg, r.label, e.message.orEmpty())
        } catch (e: SignatureMismatch) {
            downloader.clear(pkg)
            set(pkg, InstallState.Failed(e.message.orEmpty(), signatureMismatch = true))
            notifier.failed(pkg, r.label, e.message.orEmpty())
            history(success = false, error = e.message.orEmpty())
        } catch (e: Declined) {
            downloader.clear(pkg)
            notifier.cancel(pkg)
            set(pkg, InstallState.Idle)
        } catch (e: StoreError.NotPurchased) {
            notifier.cancel(pkg)
            set(pkg, InstallState.Failed(e.message.orEmpty(), needsPurchase = true))
        } catch (e: StoreError.NeedsAccount) {
            notifier.cancel(pkg)
            set(pkg, InstallState.Failed(e.message.orEmpty(), needsAccount = true))
        } catch (e: CancellationException) {
            if (e !is PauseSignal) {
                notifier.cancel(pkg)
                if (stateOf(pkg) !is InstallState.Paused) set(pkg, InstallState.Idle)
            }
            throw e
        } catch (e: Exception) {
            if (isNetworkError(e)) {
                // The connection dropped: keep what was fetched and continue once online again.
                val progress = (stateOf(pkg) as? InstallState.Downloading)?.progress
                synchronized(this) {
                    paused[pkg] = r
                    waitingForNetwork += pkg
                    set(pkg, InstallState.Paused(progress, waitingForNetwork = true))
                }
                notifier.cancel(pkg)
                ResumeDownloadsWorker.schedule(context)
                return
            }
            set(pkg, InstallState.Failed(e.message ?: e.toString()))
            notifier.failed(pkg, r.label, e.message ?: e.toString())
            history(success = false, error = e.message ?: e.toString())
        }
    }

    /** An update must be signed by the same key as the installed app; anything else is refused here. */
    private fun checkSignature(pkg: String, apks: List<File>) {
        val installedCert = installed.certificateSha256(pkg) ?: return
        val base = apks.firstOrNull { it.name.startsWith("base") } ?: apks.first()
        val downloaded = archiveCertificate(base) ?: return
        if (!downloaded.equals(installedCert, ignoreCase = true)) throw SignatureMismatch(context.getString(com.apkorbit.store.R.string.signature_mismatch))
    }

    private fun archiveCertificate(apk: File): String? = runCatching {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)?.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNATURES)?.signatures
        }
        val cert = signatures?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** Waits while the user decides about sensitive permissions an update adds, or trackers found. */
    private suspend fun askBeforeInstalling(r: Request, added: List<String>, trackers: List<String>) {
        if (added.isEmpty() && trackers.isEmpty()) return
        val answer = CompletableDeferred<Boolean>()
        approvals[r.packageName] = answer
        set(r.packageName, InstallState.NeedsApproval(added, trackers))
        notifier.needsApproval(r.packageName, r.label, added.size, trackers.size)
        if (!answer.await()) throw Declined()
    }

    private fun newDangerousPermissions(pkg: String, apks: List<File>): List<String> = runCatching {
        val pm = context.packageManager
        val base = apks.firstOrNull { it.name.startsWith("base") } ?: apks.first()
        @Suppress("DEPRECATION")
        val incoming = pm.getPackageArchiveInfo(base.absolutePath, PackageManager.GET_PERMISSIONS)?.requestedPermissions?.toSet().orEmpty()
        val current = pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS).requestedPermissions?.toSet().orEmpty()
        (incoming - current).filter { name ->
            val info = runCatching { pm.getPermissionInfo(name, 0) }.getOrNull() ?: return@filter false
            val level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.protection else @Suppress("DEPRECATION") (info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)
            level == PermissionInfo.PROTECTION_DANGEROUS
        }.sorted()
    }.getOrDefault(emptyList())

    /** Installs APKs from a file the user picked, or a saved previous version. */
    fun installLocal(packageName: String, apks: List<File>, label: String): Job = scope.launch {
        set(packageName, InstallState.Installing)
        notifier.progress(packageName, label, null, installing = true)
        when (val result = installSerialized(packageName, apks)) {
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

    /** Uninstalls through Android's own confirmation; returns true when the app is gone. */
    suspend fun uninstall(packageName: String): Boolean {
        val removed = runCatching { installer.uninstall(packageName) }.getOrNull() is AppInstaller.Result.Success
        if (removed) {
            rollback.delete(packageName)
            set(packageName, InstallState.Idle)
            events.poke()
        }
        return removed
    }

    /**
     * Goes back to the version saved before the last update. Android does not let a normal app
     * install an older version over a newer one, so the app is uninstalled first (its data goes).
     */
    fun rollBack(packageName: String, label: String): Job = scope.launch {
        val saved = rollback.saved(packageName) ?: return@launch
        set(packageName, InstallState.Installing)
        when (val removed = installer.uninstall(packageName)) {
            AppInstaller.Result.Success -> {
                installLocal(packageName, saved.apks, label).join()
                if (stateOf(packageName) is InstallState.Installed) rollback.delete(packageName)
            }
            is AppInstaller.Result.Failure -> set(packageName, InstallState.Failed(removed.message))
        }
    }

    private fun set(packageName: String, state: InstallState) {
        _states.update { it + (packageName to state) }
        synchronized(this) { publish() }
    }

    private class PauseSignal : CancellationException("paused")
    private class SignatureMismatch(message: String) : Exception(message)
    private inner class NoSpace(need: Long, free: Long) : Exception(
        context.getString(
            com.apkorbit.store.R.string.space_needed,
            android.text.format.Formatter.formatShortFileSize(context, need),
            android.text.format.Formatter.formatShortFileSize(context, free),
        ),
    )
    private class Declined : Exception("declined")

    internal companion object {
        const val MAX_PARALLEL = 2

        /** A pause between consecutive installs, so the system confirmation UI resets between them. */
        const val INSTALL_SETTLE_MS = 1500L

        /**
         * A lost or failing connection (worth retrying when online), as opposed to an answer from
         * the server or a broken file, which would only fail again.
         */
        fun isNetworkError(e: Throwable): Boolean = generateSequence(e) { it.cause.takeIf { c -> c !== it } }.take(8).any { t ->
            when (t) {
                is CancellationException -> false
                is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException,
                is java.net.SocketException, is javax.net.ssl.SSLException, is java.io.EOFException,
                is java.net.NoRouteToHostException -> true
                is java.io.InterruptedIOException -> true // OkHttp's call timeout
                is java.io.IOException -> t.message.orEmpty().let { m ->
                    listOf("unexpected end of stream", "stream was reset", "connection reset", "connection abort", "network is unreachable")
                        .any { it in m.lowercase() }
                }
                else -> false
            }
        }
    }
}
