package com.apkorbit.store

import android.app.Application
import coil3.request.crossfade
import com.apkorbit.store.billing.PurchaseBridge
import com.apkorbit.store.data.accounts.AccountStore
import com.apkorbit.store.data.device.InstalledApps
import com.apkorbit.store.data.settings.AppSettings
import com.apkorbit.store.data.play.PlayStoreRepository
import com.apkorbit.store.data.play.resolveDevice
import com.apkorbit.store.install.AppInstaller
import com.apkorbit.store.install.Downloader
import com.apkorbit.store.install.InstallManager
import com.apkorbit.store.microg.MicrogAccounts
import com.apkorbit.store.data.device.PackageEvents
import com.apkorbit.store.notify.Notifier
import com.apkorbit.store.notify.UpdateCheckWorker
import com.apkorbit.store.ui.theme.ThemeState
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class OrbitApp : Application(), androidx.work.Configuration.Provider, coil3.SingletonImageLoader.Factory {

    /** Icons and screenshots: 25% of memory plus 256 MB on disk, so scrolling back is instant. */
    override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader =
        coil3.ImageLoader.Builder(context)
            // Fade images in instead of letting them pop; a cache hit shows instantly (skips the fade).
            .crossfade(200)
            .memoryCache { coil3.memory.MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache {
                coil3.disk.DiskCache.Builder()
                    .directory(java.io.File(cacheDir, "images").let { okio.Path.Companion.run { it.toOkioPath() } })
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .components { add(coil3.network.okhttp.OkHttpNetworkFetcherFactory(callFactory = { graph.http })) }
            .build()


    /** Lets WorkManager start on demand, wherever it is first used. */
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()


    lateinit var graph: AppGraph
        private set

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(AppSettings.localized(base))
        com.apkorbit.store.system.CrashReport.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        // Know when a real window is on screen, so an install that needs the user can pick between
        // the system dialog and a notification (a running download's foreground service would
        // otherwise make us look foreground even with no window visible).
        com.apkorbit.store.system.ForegroundState.register(this)
        // In debug builds, make accidental disk or network work on the main thread loud, so a
        // slow-start regression is caught while developing instead of on a user's phone.
        if (BuildConfig.DEBUG) enableStrictMode()
        // A crash report is waiting: show it (MainActivity) without starting what crashed.
        if (com.apkorbit.store.system.CrashReport.pending(this)) return
        graph = AppGraph(this)
        // Only what the first frame needs runs on the main thread here.
        ThemeState.choice = graph.settings.theme
        ThemeState.dynamic = if (graph.settings.dynamicColor) com.apkorbit.store.ui.theme.dynamicPalette(this) else null
        com.apkorbit.store.ui.theme.DisplayState.apply(graph.settings.textScale, graph.settings.compact)
        com.apkorbit.store.system.NetworkState.start(this)
        com.apkorbit.store.system.Feedback.hapticsOn = graph.settings.haptics
        graph.refreshActiveAccount()
        // Everything else is off the start-up path: it touches disk (WorkManager's database, the
        // badge providers) or the network, and none of it is needed to draw the first screen.
        graph.scope.launch {
            runCatching { UpdateCheckWorker.schedule(this@OrbitApp) }
            runCatching { com.apkorbit.store.system.LauncherBadge.refresh(this@OrbitApp) }
            // Is there a newer APKOrbit on GitHub? (quietly; shown in Settings and as a notification)
            runCatching { graph.selfUpdate.check()?.let { graph.notifier.selfUpdate(it.version) } }
        }
    }

    private fun enableStrictMode() {
        android.os.StrictMode.setThreadPolicy(
            android.os.StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build(),
        )
    }
}

/** Hand-wired dependencies; small enough not to need a DI framework. */
class AppGraph(app: Application) {
    val appContext: android.content.Context = app
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        // A segmented download opens several connections to one host, and a batch update runs more
        // than one download at once. OkHttp's default cap of 5 per host would queue the rest, so the
        // parallel segments never all run; raise it, and keep connections warm to reuse across files.
        .dispatcher(okhttp3.Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 16 })
        .connectionPool(okhttp3.ConnectionPool(16, 5, TimeUnit.MINUTES))
        .build()

    val settings = AppSettings(app)
    val accounts = AccountStore(app)
    val microg = MicrogAccounts(app)
    val installedApps = InstalledApps(app)
    val packageEvents = PackageEvents(app)
    val local = com.apkorbit.store.data.local.LocalStore(app)
    val notifier = Notifier(app)
    // Play metadata (titles, descriptions) in the app's language.
    val store = PlayStoreRepository(
        http,
        java.io.File(app.filesDir, "offline"),
        accounts,
        locale = { settings.playLocale() },
        // A profile id the library no longer bundles falls back to this device, never crashes.
        device = { resolveDevice(settings.deviceProfileId) },
    )
    // Only reached from the app page and My apps, never while the first screen draws, so they are
    // built on first use instead of at start-up.
    val purchases by lazy { PurchaseBridge(app) }
    val wishlist by lazy { com.apkorbit.store.data.play.WishlistStore(store) }
    val selfUpdate = com.apkorbit.store.system.SelfUpdate(app, http)
    val backup by lazy { com.apkorbit.store.system.ApkBackup(app) }
    val backups by lazy { com.apkorbit.store.system.BackupJobs(app, scope, backup) }
    val rollback = com.apkorbit.store.install.RollbackStore(app)
    val trackers = com.apkorbit.store.security.TrackerReports(app)
    val installs = InstallManager(
        context = app,
        scope = scope,
        store = store,
        downloader = Downloader(http, File(app.cacheDir, "downloads")) { settings.speedLimitKbps * 1024L },
        installer = AppInstaller(app),
        installed = installedApps,
        notifier = notifier,
        events = packageEvents,
        local = local,
        rollback = rollback,
        trackers = trackers,
    )

    /**
     * Re-mints the active account's Play session from a fresh microG token if it expired,
     * without bothering the user. If microG needs the user, the account is signed out of
     * APKOrbit and the sign-in screen appears.
     */
    fun refreshActiveAccount() {
        val account = accounts.active.value ?: return
        scope.launch {
            val ok = store.refresh(account) {
                runCatching { microg.playToken(account.email, activity = null, invalidate = account.session.authToken) }.getOrNull()
            }
            if (!ok) accounts.remove(account.email)
        }
    }
}
