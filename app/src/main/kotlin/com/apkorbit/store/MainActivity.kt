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

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.apkorbit.store.data.settings.AppSettings.localized(newBase))
    }

    private val deepLinks = Channel<String>(Channel.BUFFERED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as OrbitApp).graph
        handle(intent)
        enableEdgeToEdge()
        setContent {
            // Status bar icons dark on the light theme, light on the dark ones.
            val light = com.apkorbit.store.ui.theme.ThemeState.palette.isLight
            androidx.compose.runtime.LaunchedEffect(light) {
                val style = if (light) {
                    androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                } else {
                    androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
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
        if (intent?.getBooleanExtra(EXTRA_OPEN_UPDATES, false) == true) {
            deepLinks.trySend(com.apkorbit.store.ui.Routes.UPDATES_LINK)
            return
        }
        packageFrom(intent?.data)?.let { deepLinks.trySend(it) }
    }

    companion object {
        const val EXTRA_OPEN_UPDATES = "com.apkorbit.store.extra.OPEN_UPDATES"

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
