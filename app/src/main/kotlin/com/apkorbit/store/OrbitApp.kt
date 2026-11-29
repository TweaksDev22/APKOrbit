package com.apkorbit.store

import android.app.Application
import com.apkorbit.store.billing.PurchaseBridge
import com.apkorbit.store.data.accounts.AccountStore
import com.apkorbit.store.data.device.InstalledApps
import com.apkorbit.store.data.settings.AppSettings
import com.apkorbit.store.data.play.PlayStoreRepository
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

class OrbitApp : Application(), androidx.work.Configuration.Provider {

    /** Lets WorkManager start on demand, wherever it is first used. */
    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()


    lateinit var graph: AppGraph
        private set

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(AppSettings.localized(base))
    }

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        ThemeState.choice = graph.settings.theme
        UpdateCheckWorker.schedule(this)
        graph.refreshActiveAccount()
    }
}

/** Hand-wired dependencies; small enough not to need a DI framework. */
class AppGraph(app: Application) {
    val appContext: android.content.Context = app
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val settings = AppSettings(app)
    val accounts = AccountStore(app)
    val microg = MicrogAccounts(app)
    val installedApps = InstalledApps(app)
    val packageEvents = PackageEvents(app)
    val local = com.apkorbit.store.data.local.LocalStore(app)
    val notifier = Notifier(app)
    // Play metadata (titles, descriptions) in the app's language.
    val store = PlayStoreRepository(http, accounts, locale = { settings.language.locale })
    val purchases = PurchaseBridge(app)
    val wishlist = com.apkorbit.store.data.play.WishlistStore(store)
    val backup = com.apkorbit.store.system.ApkBackup(app)
    val rollback = com.apkorbit.store.install.RollbackStore(app)
    val installs = InstallManager(
        context = app,
        scope = scope,
        store = store,
        downloader = Downloader(http, File(app.cacheDir, "downloads")),
        installer = AppInstaller(app),
        installed = installedApps,
        notifier = notifier,
        events = packageEvents,
        local = local,
        rollback = rollback,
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
