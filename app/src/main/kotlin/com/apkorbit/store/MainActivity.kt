package com.apkorbit.store

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.apkorbit.store.ui.LocalGraph
import com.apkorbit.store.ui.OrbitNavHost
import com.apkorbit.store.ui.theme.OrbitTheme
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

class MainActivity : ComponentActivity() {

    private val deepLinks = Channel<String>(Channel.BUFFERED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as OrbitApp).graph
        handle(intent)
        setContent {
            CompositionLocalProvider(LocalGraph provides graph) {
                OrbitTheme { OrbitNavHost(deepLinks.receiveAsFlow()) }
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
