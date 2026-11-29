package com.apkorbit.store

import android.app.Application
import com.apkorbit.store.billing.PurchaseBridge
import com.apkorbit.store.data.accounts.AccountStore
import com.apkorbit.store.data.device.InstalledApps
import com.apkorbit.store.data.play.PlayStoreRepository
import com.apkorbit.store.install.AppInstaller
import com.apkorbit.store.install.Downloader
import com.apkorbit.store.install.InstallManager
import com.apkorbit.store.microg.MicrogAccounts
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class OrbitApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        graph.refreshActiveAccount()
    }
}

/** Hand-wired dependencies; small enough not to need a DI framework. */
class AppGraph(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val accounts = AccountStore(app)
    val microg = MicrogAccounts(app)
    val installedApps = InstalledApps(app)
    val store = PlayStoreRepository(http, accounts)
    val purchases = PurchaseBridge(app)
    val installs = InstallManager(
        scope = scope,
        store = store,
        downloader = Downloader(http, File(app.cacheDir, "downloads")),
        installer = AppInstaller(app),
        installed = installedApps,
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
