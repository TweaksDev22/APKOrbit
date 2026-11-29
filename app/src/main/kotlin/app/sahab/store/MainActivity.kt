package app.sahab.store

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import app.sahab.store.ui.LocalGraph
import app.sahab.store.ui.SahabNavHost
import app.sahab.store.ui.theme.SahabTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

class MainActivity : ComponentActivity() {

    private val deepLinks = Channel<String>(Channel.BUFFERED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as SahabApp).graph
        handle(intent)
        setContent {
            CompositionLocalProvider(LocalGraph provides graph) {
                SahabTheme { SahabNavHost(deepLinks.receiveAsFlow()) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        packageFrom(intent?.data)?.let { deepLinks.trySend(it) }
    }

    companion object {
        /** market://details?id=pkg and https://play.google.com/store/apps/details?id=pkg */
        fun packageFrom(uri: Uri?): String? {
            uri ?: return null
            val isMarket = uri.scheme == "market" && uri.host == "details"
            val isPlay = uri.host == "play.google.com" && uri.path?.startsWith("/store/apps/details") == true
            if (!isMarket && !isPlay) return null
            return uri.getQueryParameter("id")?.takeIf { it.matches(Regex("^[A-Za-z0-9_.]+$")) }
        }
    }
}
