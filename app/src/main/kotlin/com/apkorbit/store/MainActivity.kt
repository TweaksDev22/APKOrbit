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
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.receiveAsFlow

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.apkorbit.store.data.settings.AppSettings.localized(newBase))
    }

    private val deepLinks = Channel<String>(Channel.BUFFERED)

    /** A foldable's vertical hinge while the phone is unfolded (book posture), else null. */
    private val hinge = androidx.compose.runtime.mutableStateOf<com.apkorbit.store.ui.Hinge?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (com.apkorbit.store.system.CrashReport.showIfPending(this)) return
        val graph = (application as OrbitApp).graph
        handle(intent)
        // Hide other apps' overlays while APKOrbit is on screen (anti-tapjacking, Android 12+).
        // Some systems (containers, custom ROMs) refuse the permission: never let that stop the app.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) runCatching { window.setHideOverlayWindows(true) }
        enableEdgeToEdge()
        trackFolds()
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
                OrbitTheme { OrbitNavHost(deepLinks.receiveAsFlow(), hinge.value) }
            }
        }
    }

    // Switch the launcher icon only when the user leaves APKOrbit on purpose (Home, Recents,
    // or Back out of the app), never while it opens another screen itself (settings, share
    // sheet, microG): switching then can make the system close the app mid-task.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        com.apkorbit.store.system.IconSwitcher.applyPending(this)
    }

    override fun onStop() {
        super.onStop()
        if (isFinishing) com.apkorbit.store.system.IconSwitcher.applyPending(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun trackFolds() {
        val tracker = runCatching { androidx.window.layout.WindowInfoTracker.getOrCreate(this) }.getOrNull() ?: return
        lifecycleScope.launch {
            // Fold information is optional: a system whose window extensions misbehave just gets
            // the normal layout, never a crash.
            runCatching { repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                tracker.windowLayoutInfo(this@MainActivity).collect { info ->
                    val fold = info.displayFeatures.filterIsInstance<androidx.window.layout.FoldingFeature>().firstOrNull {
                        it.isSeparating && it.orientation == androidx.window.layout.FoldingFeature.Orientation.VERTICAL
                    }
                    hinge.value = fold?.bounds?.let { com.apkorbit.store.ui.Hinge(it.left, it.right) }
                }
            } }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        val routes = com.apkorbit.store.ui.Routes
        if (intent.getBooleanExtra(EXTRA_OPEN_UPDATES, false)) {
            deepLinks.trySend(routes.UPDATES_LINK)
            return
        }
        when (intent.action) {
            ACTION_SEARCH -> return run { deepLinks.trySend(routes.SEARCH_LINK) }
            ACTION_UPDATES -> return run { deepLinks.trySend(routes.UPDATES_LINK) }
            ACTION_DOWNLOADS -> return run { deepLinks.trySend(routes.DOWNLOADS_LINK) }
            ACTION_SETTINGS -> return run { deepLinks.trySend(routes.SETTINGS_LINK) }
            ACTION_UPDATE_ALL -> {
                androidx.work.WorkManager.getInstance(this).enqueue(
                    androidx.work.OneTimeWorkRequestBuilder<com.apkorbit.store.notify.UpdateCheckWorker>()
                        .setInputData(androidx.work.workDataOf(com.apkorbit.store.notify.UpdateCheckWorker.KEY_INSTALL_ALL to true)).build(),
                )
                deepLinks.trySend(routes.DOWNLOADS_LINK)
                return
            }
        }
        intent.data?.let { uri ->
            com.apkorbit.store.data.local.AppCollection.fromLink(uri)?.let { collection ->
                (application as OrbitApp).graph.local.importCollection(collection)
                deepLinks.trySend(routes.COLLECTIONS_LINK)
                return
            }
        }
        packageFrom(intent.data)?.let { deepLinks.trySend(it) }
    }

    companion object {
        const val EXTRA_OPEN_UPDATES = "com.apkorbit.store.extra.OPEN_UPDATES"
        const val ACTION_SEARCH = "com.apkorbit.store.action.SEARCH"
        const val ACTION_UPDATES = "com.apkorbit.store.action.UPDATES"
        const val ACTION_UPDATE_ALL = "com.apkorbit.store.action.UPDATE_ALL"
        const val ACTION_DOWNLOADS = "com.apkorbit.store.action.DOWNLOADS"
        const val ACTION_SETTINGS = "com.apkorbit.store.action.SETTINGS"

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
