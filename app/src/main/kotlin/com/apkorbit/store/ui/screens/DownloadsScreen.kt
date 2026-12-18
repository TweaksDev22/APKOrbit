package com.apkorbit.store.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.apkorbit.store.R
import com.apkorbit.store.install.InstallState
import com.apkorbit.store.install.QueueEntry
import com.apkorbit.store.ui.components.AppIcon
import com.apkorbit.store.ui.components.GhostButton
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.components.Message
import com.apkorbit.store.ui.components.OrbitProgressBar
import com.apkorbit.store.ui.components.formatBytes
import com.apkorbit.store.ui.components.formatDuration
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass

/** The download queue: what is running, waiting, paused or waiting for the user's OK. */
@Composable
fun DownloadsScreen(onApp: (String) -> Unit, onBack: () -> Unit) {
    val g = graph
    val queue by g.installs.queue.collectAsState()
    val states by g.installs.states.collectAsState()
    Column(Modifier.fillMaxSize()) {
        BackBar(stringResource(R.string.downloads_title), onBack)
        if (queue.isEmpty()) {
            Message(stringResource(R.string.downloads_none))
            return
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.navigationBarsPadding()) {
            items(queue, key = { it.packageName }) { entry -> QueueCard(entry, states[entry.packageName] ?: InstallState.Queued, onApp) }
        }
    }
}

@Composable
private fun QueueCard(entry: QueueEntry, state: InstallState, onApp: (String) -> Unit) {
    val g = graph
    // Set when reopening the system's confirmation failed; cleared when the state moves on.
    var confirmFailed by remember(state) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(entry.iconUrl, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(entry.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(statusText(state), style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
            }
            when (state) {
                InstallState.Queued -> IconButton(onClick = { g.installs.moveToTop(entry.packageName) }) { Icon(Icons.Rounded.VerticalAlignTop, null) }
                is InstallState.Downloading -> IconButton(onClick = { g.installs.pause(entry.packageName) }) { Icon(Icons.Rounded.Pause, null) }
                is InstallState.Paused -> IconButton(onClick = { g.installs.resume(entry.packageName) }) { Icon(Icons.Rounded.PlayArrow, null, tint = OrbitColors.Teal) }
                // The system dialog did not surface (or was dismissed): reopen it from here.
                InstallState.WaitingForUser -> GhostButton(stringResource(R.string.waiting_confirm_action), { confirmFailed = !g.installs.confirm(entry.packageName) })
                // Prefetched: the files are on disk, installing is instant.
                InstallState.Ready -> GhostButton(stringResource(R.string.ready_install), { g.installs.installReady(entry.packageName) })
                else -> Unit
            }
            // Cancel stays available while waiting for the user: when the system dialog never
            // surfaces (and Confirm cannot reopen it) this is the only way out of the queue.
            if (state !is InstallState.Installing) {
                IconButton(onClick = { g.installs.cancel(entry.packageName) }) { Icon(Icons.Rounded.Close, null, tint = OrbitColors.TextDim) }
            }
        }
        when (state) {
            is InstallState.Downloading -> {
                Spacer(Modifier.height(10.dp))
                OrbitProgressBar(
                    state.progress,
                    "${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}",
                    listOfNotNull(
                        stringResource(R.string.delta_badge).takeIf { state.delta },
                        state.bytesPerSecond.takeIf { it > 0 }?.let { stringResource(R.string.details_speed, formatBytes(it)) },
                        state.secondsLeft?.let { stringResource(R.string.details_eta, formatDuration(it)) },
                    ).joinToString(" · ").ifBlank { null },
                    onCancel = null,
                )
            }
            InstallState.Resolving, InstallState.Installing -> {
                Spacer(Modifier.height(10.dp))
                OrbitProgressBar(null, statusText(state), null, null)
            }
            InstallState.WaitingForUser -> {
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.waiting_confirm_body), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
                if (confirmFailed) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.confirm_unavailable), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Danger)
                }
            }
            is InstallState.NeedsApproval -> {
                Spacer(Modifier.height(10.dp))
                PermissionApproval(entry.packageName, state.newPermissions, state.trackers)
            }
            else -> Unit
        }
    }
}

@Composable
private fun statusText(state: InstallState): String = when (state) {
    InstallState.Queued -> stringResource(R.string.downloads_queued)
    InstallState.Resolving -> stringResource(R.string.details_resolving)
    is InstallState.Downloading -> stringResource(R.string.downloads_downloading)
    is InstallState.Paused -> stringResource(if (state.waitingForNetwork) R.string.downloads_waiting_network else R.string.downloads_paused)
    is InstallState.NeedsApproval -> stringResource(if (state.newPermissions.isEmpty()) R.string.trackers_ask_title else R.string.perm_title)
    InstallState.Installing -> stringResource(R.string.details_installing)
    InstallState.WaitingForUser -> stringResource(R.string.waiting_confirm_status)
    InstallState.Ready -> stringResource(R.string.update_ready)
    InstallState.Installed -> "✓"
    is InstallState.Failed -> state.message
    InstallState.Idle -> ""
}

/** The new sensitive permissions an update asks for, with Allow / Don't update. */
@Composable
fun PermissionApproval(packageName: String, permissions: List<String>, trackers: List<String> = emptyList()) {
    val g = graph
    val pm = androidx.compose.ui.platform.LocalContext.current.packageManager
    // A fresh install and an update ask the same question; only the verb on the buttons differs.
    val isUpdate = androidx.compose.runtime.remember(packageName) { g.installedApps.isInstalled(packageName) }
    Column(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(12.dp)) {
        if (permissions.isNotEmpty()) {
            Text(stringResource(R.string.perm_title), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Star)
            Text(stringResource(R.string.perm_body), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            Spacer(Modifier.height(6.dp))
            permissions.forEach { name ->
                val label = runCatching { pm.getPermissionInfo(name, 0).loadLabel(pm).toString() }.getOrDefault(name.substringAfterLast('.'))
                Text("• " + label.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (trackers.isNotEmpty()) {
            if (permissions.isNotEmpty()) Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.trackers_ask_title), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Star)
            Text(stringResource(R.string.trackers_ask_body), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            Spacer(Modifier.height(6.dp))
            trackers.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(stringResource(if (isUpdate) R.string.perm_decline else R.string.perm_decline_install), { g.installs.approve(packageName, false) }, Modifier.weight(1f))
            GlowButton(stringResource(if (isUpdate) R.string.perm_allow else R.string.perm_allow_install), { g.installs.approve(packageName, true) }, Modifier.weight(1f))
        }
    }
}
