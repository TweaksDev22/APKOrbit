package app.sahab.store

import android.app.Application
import app.sahab.store.billing.PurchaseBridge
import app.sahab.store.data.accounts.AccountStore
import app.sahab.store.data.device.InstalledApps
import app.sahab.store.data.play.PlayStoreRepository
import app.sahab.store.install.AppInstaller
import app.sahab.store.install.Downloader
import app.sahab.store.install.InstallManager
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class SahabApp : Application() {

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

    /** Re-mints the active account's Play session if it expired, without bothering the user. */
    fun refreshActiveAccount() {
        val account = accounts.active.value ?: return
        scope.launch {
            if (!store.refresh(account)) accounts.remove(account.email)
        }
    }
}
