package com.apkorbit.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.apkorbit.store.R
import com.apkorbit.store.ui.theme.Glass
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.OrbitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One installed app with the privacy facts found on the device. */
private data class PrivacyRow(
    val packageName: String,
    val label: String,
    val trackers: Int,
    val sensitivePermissions: Int,
) {
    val score get() = trackers * 2 + sensitivePermissions
}

/**
 * Ranks the apps on the device by how much they can watch you: the number of known tracking
 * libraries inside them and the sensitive permissions they requested. Everything is read on the
 * device; nothing is sent anywhere.
 */
@Composable
fun PrivacyScreen(onBack: () -> Unit, onApp: (String) -> Unit) {
    val g = graph
    var rows by remember { mutableStateOf<List<PrivacyRow>>(emptyList()) }
    var scanned by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    var done by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val apps = withContext(Dispatchers.IO) { g.installedApps.storeApps().ifEmpty { g.installedApps.deviceApps() } }
        total = apps.size
        val found = mutableListOf<PrivacyRow>()
        apps.forEach { app ->
            val row = withContext(Dispatchers.IO) {
                val trackers = runCatching { g.trackers.scanInstalled(app.packageName) }.getOrNull().orEmpty()
                val perms = g.installedApps.dangerousPermissions(app.packageName)
                PrivacyRow(app.packageName, app.label, trackers.size, perms.size)
            }
            found += row
            scanned += 1
            // Update the list as results come in, worst first.
            rows = found.sortedByDescending { it.score }
        }
        done = true
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Text(stringResource(R.string.privacy_dash_title), style = MaterialTheme.typography.titleLarge)
        }
        if (!done && total > 0) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.privacy_scanning, scanned, total), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { if (total > 0) scanned.toFloat() / total else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = OrbitColors.Teal,
                    trackColor = Glass.Solid,
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(
                    stringResource(R.string.privacy_intro),
                    style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            items(rows, key = { it.packageName }) { row -> PrivacyAppRow(row, onApp) }
            if (done && rows.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.privacy_empty),
                        style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
                        modifier = Modifier.fillMaxWidth().padding(top = 60.dp, start = 20.dp, end = 20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PrivacyAppRow(row: PrivacyRow, onApp: (String) -> Unit) {
    val context = LocalContext.current
    val icon = remember(row.packageName) {
        runCatching { context.packageManager.getApplicationIcon(row.packageName) }.getOrNull()
    }
    val shape = RoundedCornerShape(13.dp)
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { onApp(row.packageName) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = icon,
            contentDescription = null,
            modifier = Modifier.size(52.dp).clip(shape).background(Glass.Solid).border(1.dp, Glass.Rim, shape),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(row.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val parts = buildList {
                add(
                    if (row.trackers == 0) stringResource(R.string.privacy_no_trackers)
                    else stringResource(R.string.privacy_trackers_n, row.trackers),
                )
                add(stringResource(R.string.privacy_perms_n, row.sensitivePermissions))
            }
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                color = if (row.trackers > 0) OrbitColors.Star else OrbitColors.TextDim)
        }
    }
}
