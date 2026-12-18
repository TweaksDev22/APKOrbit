package com.apkorbit.store.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apkorbit.store.R
import com.apkorbit.store.data.play.AppSection
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.StoreError
import com.apkorbit.store.security.rejectObscuredTouches
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import com.apkorbit.store.ui.theme.Glass
import coil3.compose.AsyncImage
import java.util.Locale

/**
 * A tap that the content answers physically: it sinks a little while pressed and springs back,
 * with the usual ripple. Used on cards, rows and buttons for a lively, responsive feel.
 */
fun Modifier.bouncyClick(enabled: Boolean = true, onPress: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val interaction = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // A press (finger down and still, not a scroll) is a strong hint a tap follows.
    if (onPress != null) androidx.compose.runtime.LaunchedEffect(pressed) { if (pressed) onPress() }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        if (pressed) 0.95f else 1f,
        androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 600f),
        label = "press",
    )
    val view = androidx.compose.ui.platform.LocalView.current
    this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = interaction, indication = androidx.compose.material3.ripple(), enabled = enabled) {
            com.apkorbit.store.system.Feedback.tap(view)
            onClick()
        }
}

/**
 * Asks Google's image servers for the picture at the size it is shown ("=s128" / "=h480"),
 * instead of the full original: far fewer bytes, much faster lists.
 */
fun playImage(url: String, px: Int, byHeight: Boolean = false): String {
    if (url.isBlank() || !url.contains("googleusercontent.com")) return url
    val base = url.substringBefore('=')
    return base + if (byHeight) "=h$px" else "=s$px"
}

@Composable
fun AppIcon(url: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.24f)
    // On mobile data icons are fetched a bit smaller to save data; the cache keeps both.
    val metered by com.apkorbit.store.system.NetworkState.metered.collectAsState()
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }.let { if (metered) (it * 0.65f).toInt() else it }
    AsyncImage(
        model = playImage(url, px),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(Glass.Solid)
            .border(1.dp, Glass.Rim, shape),
    )
}

@Composable
fun RatingLabel(rating: Float, modifier: Modifier = Modifier) {
    if (rating <= 0f) return
    val text = remember(rating) { String.format(Locale.US, "%.1f", rating) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Rounded.Star, null, tint = OrbitColors.Star, modifier = Modifier.size(13.dp))
    }
}

@Composable
fun PriceLabel(app: AppSummary) {
    Text(
        if (app.isFree || app.price.isBlank()) stringResource(R.string.free) else app.price,
        style = MaterialTheme.typography.labelMedium,
        color = if (app.isFree) OrbitColors.Teal else OrbitColors.Blue,
    )
}

/** Tall card used in horizontal home sections. */
@Composable
fun AppTile(app: AppSummary, onClick: () -> Unit) {
    val g = com.apkorbit.store.ui.graph
    Column(
        Modifier
            .width(104.dp)
            .clip(MaterialTheme.shapes.medium)
            .bouncyClick(onPress = { g.store.prefetch(app.packageName) }, onClick = onClick)
            .padding(6.dp),
    ) {
        AppIcon(app.iconUrl, 92.dp)
        Spacer(Modifier.height(8.dp))
        Text(app.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RatingLabel(app.rating)
            Spacer(Modifier.weight(1f))
            PriceLabel(app)
        }
    }
}

/** Full-width row used in search results and lists. [trailing] holds an action button. */
@Composable
fun AppRow(
    app: AppSummary,
    onClick: () -> Unit,
    subtitle: String = app.developer,
    onLongClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = { PriceLabel(app) },
) {
    val g = com.apkorbit.store.ui.graph
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .then(
                if (onLongClick != null) {
                    @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier.bouncyClick(onPress = { g.store.prefetch(app.packageName) }, onClick = onClick)
                },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app.iconUrl, 56.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            RatingLabel(app.rating)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
fun SectionRow(section: AppSection, onApp: (AppSummary) -> Unit) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(
            section.title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items(section.apps, key = { it.packageName }) { app -> AppTile(app) { onApp(app) } }
        }
    }
}

/** The signature APKOrbit button: a blue-to-teal gradient pill. */
@Composable
fun GlowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .clip(CircleShape)
            .background(if (enabled) OrbitColors.Accent else androidx.compose.ui.graphics.SolidColor(OrbitColors.Stroke))
            .rejectObscuredTouches()
            .bouncyClick(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) OrbitColors.OnAccent else OrbitColors.TextDim, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .glass(CircleShape)
            .rejectObscuredTouches()
            .bouncyClick(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = OrbitColors.Text)
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier.fillMaxSize()) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = OrbitColors.Teal, strokeWidth = 3.dp)
    }
}

@Composable
fun Message(text: String, modifier: Modifier = Modifier.fillMaxSize(), action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = OrbitColors.TextDim, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = OrbitColors.TextDim, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun ErrorMessage(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier.fillMaxSize()) {
    Message(errorText(error), modifier) { TextButton(onClick = onRetry) { Text(stringResource(R.string.retry), color = OrbitColors.Teal) } }
}

@Composable
fun errorText(error: Throwable): String = when (error) {
    is StoreError.Network -> stringResource(R.string.error_network)
    is StoreError.RateLimited -> stringResource(R.string.error_rate_limited)
    is StoreError.NeedsAccount -> stringResource(R.string.error_needs_account)
    is StoreError.NotFound -> stringResource(R.string.error_not_found)
    is StoreError.NotPurchased -> stringResource(R.string.error_not_purchased)
    else -> stringResource(R.string.error_generic, error.message ?: error.toString())
}

@Composable
fun Chip(text: String, modifier: Modifier = Modifier, color: Color = OrbitColors.TextDim) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = modifier
            .glass(CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** Sizes are wrapped in a left-to-right isolate so "48.2 MB" never gets reordered inside Arabic text. */
fun formatBytes(bytes: Long): String = "\u2066" + formatBytesRaw(bytes) + "\u2069"

private fun formatBytesRaw(bytes: Long): String {
    if (bytes <= 0) return "—"
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit <= 1) "${value.toInt()} ${units[unit]}" else String.format(Locale.US, "%.1f %s", value, units[unit])
}

/** True when [bytes] should be confirmed first: on mobile data and above the chosen threshold (0 = off). */
fun isLargeDownload(bytes: Long, thresholdMb: Int, metered: Boolean): Boolean =
    metered && thresholdMb > 0 && bytes > thresholdMb * 1024L * 1024L

/** "You are on mobile data and this is big": Continue starts the download, Cancel does nothing. */
@Composable
fun LargeDownloadDialog(bytes: Long, onContinue: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = OrbitColors.Deep,
        titleContentColor = OrbitColors.Text,
        textContentColor = OrbitColors.TextDim,
        shape = MaterialTheme.shapes.large,
        title = { Text(stringResource(R.string.large_download_title)) },
        text = { Text(stringResource(R.string.large_download_body, formatBytes(bytes))) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onDismiss(); onContinue() }) {
                Text(stringResource(R.string.large_download_continue), color = OrbitColors.Teal)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.details_cancel), color = OrbitColors.TextDim)
            }
        },
    )
}

/** 75 -> "1:15", 3700 -> "1:01:40" */
fun formatDuration(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    val text = if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
    return "\u2066$text\u2069"
}


/**
 * List items laid out in [columns] side by side (two on tablets and unfolded phones, one on
 * phones) inside a LazyColumn, so wide screens don't show stretched single rows.
 */
fun <T> androidx.compose.foundation.lazy.LazyListScope.adaptiveItems(
    items: List<T>,
    columns: Int,
    key: (T) -> Any,
    content: @Composable (index: Int, item: T) -> Unit,
) {
    if (columns <= 1) {
        items(items.size, key = { key(items[it]) }) { i -> content(i, items[i]) }
        return
    }
    val rows = (items.size + columns - 1) / columns
    items(rows, key = { r -> key(items[r * columns]) }) { r ->
        Row(Modifier.fillMaxWidth()) {
            for (c in 0 until columns) {
                val i = r * columns + c
                Box(Modifier.weight(1f)) { if (i < items.size) content(i, items[i]) }
            }
        }
    }
}

/** Columns for app rows in the current pane: two once the pane is wide enough. */
@Composable
fun appRowColumns(): Int = com.apkorbit.store.ui.LocalOrbitLayout.current.columns(minItemDp = 340, max = 3)
