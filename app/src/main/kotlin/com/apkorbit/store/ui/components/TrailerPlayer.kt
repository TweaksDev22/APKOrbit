package com.apkorbit.store.ui.components

import android.annotation.SuppressLint
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import coil3.compose.AsyncImage

/** The YouTube id inside a watch / short / embed link, or null. */
fun youtubeId(url: String): String? =
    Regex("(?:v=|youtu\\.be/|embed/|shorts/)([A-Za-z0-9_-]{6,})").find(url)?.groupValues?.get(1)

/**
 * The promo video, played right in the page the way Google Play does: a 16:9 banner that starts
 * muted by itself on Wi-Fi (thumbnail + play button on mobile data), plays with sound when
 * tapped, and goes full screen from the player's own button.
 */
@Composable
fun TrailerPlayer(url: String, fallbackImage: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val id = youtubeId(url)
    if (id == null) {
        // Not a YouTube link: show it as a card that opens outside.
        Box(
            modifier.fillMaxWidth().aspectRatio(16f / 9f).glass(MaterialTheme.shapes.large)
                .bouncyClick { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) } },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(fallbackImage, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            PlayBadge()
        }
        return
    }
    val unmetered = remember {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }
    // null = thumbnail; true = playing muted (autoplay); false = playing with sound.
    var muted by remember { mutableStateOf<Boolean?>(if (unmetered) true else null) }
    var failed by remember { mutableStateOf(false) }
    val openYouTube = {
        val app = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("vnd.youtube:$id"))
        val web = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$id"))
        runCatching { context.startActivity(app) }.onFailure { runCatching { context.startActivity(web) } }
        Unit
    }
    var fullscreen by remember { mutableStateOf<View?>(null) }
    var hideFullscreen by remember { mutableStateOf<(() -> Unit)?>(null) }

    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).background(Color.Black)) {
        val m = muted
        if (m == null || failed) {
            // Thumbnail; if the in-page player failed, a tap opens YouTube instead.
            Box(Modifier.fillMaxSize().bouncyClick { if (failed) openYouTube() else muted = false }, contentAlignment = Alignment.Center) {
                AsyncImage("https://img.youtube.com/vi/$id/hqdefault.jpg", null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                PlayBadge()
            }
        } else {
            YouTubeWebView(
                id = id,
                muted = m,
                onEnterFullscreen = { view, hide -> fullscreen = view; hideFullscreen = hide },
                onExitFullscreen = { fullscreen = null },
                onFailed = { failed = true },
            )
        }
        // Always a way out to the YouTube app, in a corner chip.
        androidx.compose.material3.Text(
            "YouTube ↗",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                .bouncyClick(onClick = openYouTube).padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }

    fullscreen?.let { view ->
        Dialog(
            onDismissRequest = { hideFullscreen?.invoke(); fullscreen = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            AndroidView({ (view.parent as? ViewGroup)?.removeView(view); view }, Modifier.fillMaxSize().background(Color.Black))
        }
    }
}

@Composable
private fun PlayBadge() {
    Box(Modifier.size(64.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.PlayArrow, null, tint = OrbitColors.OnAccent, modifier = Modifier.size(38.dp))
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeWebView(
    id: String,
    muted: Boolean,
    onEnterFullscreen: (View, () -> Unit) -> Unit,
    onExitFullscreen: () -> Unit,
    onFailed: () -> Unit,
) {
    var web by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) { onDispose { web?.destroy() } }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                web = this
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                webViewClient = object : WebViewClient() {
                    override fun onReceivedError(view: WebView, request: android.webkit.WebResourceRequest, error: android.webkit.WebResourceError) {
                        if (request.isForMainFrame) onFailed()
                    }
                    override fun onReceivedHttpError(view: WebView, request: android.webkit.WebResourceRequest, response: android.webkit.WebResourceResponse) {
                        if (request.isForMainFrame && response.statusCode >= 400) onFailed()
                    }
                    // Links out of the player (title, logo) go to the YouTube app, not inside the card.
                    override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                        val url = request.url.toString()
                        if (url.contains("/embed/")) return false
                        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, request.url)) }
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View, callback: CustomViewCallback) = onEnterFullscreen(view) { callback.onCustomViewHidden() }
                    override fun onHideCustomView() = onExitFullscreen()
                }
                // The embed page itself, opened directly with a referrer: YouTube refuses embeds
                // that arrive without one (errors 152/153), which is what broke the iframe.
                loadUrl(embedUrl(id, muted), mapOf("Referer" to REFERRER))
            }
        },
        update = { view ->
            if (view.tag != muted) {
                if (view.tag != null) view.loadUrl(embedUrl(id, muted), mapOf("Referer" to REFERRER))
                view.tag = muted
            }
        },
    )
}

private const val REFERRER = "https://www.youtube.com/"

private fun embedUrl(id: String, muted: Boolean) =
    "https://www.youtube.com/embed/$id?autoplay=1&mute=${if (muted) 1 else 0}&playsinline=1&rel=0&modestbranding=1&controls=1&fs=1"
