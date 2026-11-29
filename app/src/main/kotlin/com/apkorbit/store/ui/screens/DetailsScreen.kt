package com.apkorbit.store.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.billing.PurchaseBridge
import com.apkorbit.store.data.play.AppDetails
import com.apkorbit.store.install.InstallState
import com.apkorbit.store.ui.UiState
import com.apkorbit.store.ui.components.AppIcon
import com.apkorbit.store.ui.components.Chip
import com.apkorbit.store.ui.components.ErrorMessage
import com.apkorbit.store.ui.components.GhostButton
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.formatBytes
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.OrbitColors
import coil3.compose.AsyncImage
import java.util.Locale
import kotlinx.coroutines.launch

class DetailsViewModel(private val app: AppGraph, val packageName: String) : ViewModel() {
    var state by mutableStateOf<UiState<AppDetails>>(UiState.Loading)
        private set
    var installedVersion by mutableStateOf(app.installedApps.versionCode(packageName))
        private set
    var purchaseNote by mutableStateOf<Int?>(null)
        private set

    val installStates = app.installs.states

    init { refresh() }

    fun refresh() {
        state = UiState.Loading
        viewModelScope.launch { state = load { app.store.details(packageName) } }
    }

    fun recheckInstalled() {
        installedVersion = app.installedApps.versionCode(packageName)
    }

    fun install(details: AppDetails) = app.installs.install(packageName, details.versionCode, details.offerType)

    fun cancel() = app.installs.cancel(packageName)

    fun buy() {
        val email = app.accounts.active.value?.email
        if (email == null) {
            purchaseNote = R.string.details_buy_needs_account
            return
        }
        val route = app.purchases.purchase(packageName, email)
        purchaseNote = if (route == PurchaseBridge.Route.WEB) R.string.details_buy_web_note else null
    }

    fun open(context: Context) {
        app.installedApps.launchIntent(packageName)?.let { context.startActivity(it) }
    }
}

@Composable
fun DetailsScreen(packageName: String, onBack: () -> Unit, onSignIn: () -> Unit) {
    val g = graph
    val vm = viewModel(key = packageName) { DetailsViewModel(g, packageName) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().background(OrbitColors.Sky)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Spacer(Modifier.weight(1f))
            val ready = vm.state as? UiState.Ready
            if (ready != null && ready.data.shareUrl.isNotBlank()) {
                IconButton(onClick = { share(context, ready.data) }) { Icon(Icons.Rounded.Share, null) }
            }
        }
        when (val s = vm.state) {
            UiState.Loading -> Loading()
            is UiState.Error -> ErrorMessage(s.error, vm::refresh)
            is UiState.Ready -> Details(vm, s.data, onSignIn)
        }
    }
}

@Composable
private fun Details(vm: DetailsViewModel, app: AppDetails, onSignIn: () -> Unit) {
    val context = LocalContext.current
    val states by vm.installStates.collectAsState()
    val install = states[vm.packageName] ?: InstallState.Idle
    LaunchedEffect(install) { if (install is InstallState.Installed) vm.recheckInstalled() }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 24.dp),
    ) {
        // Header
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app.summary.iconUrl, 84.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(app.summary.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(app.summary.developer, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Teal)
            }
        }

        // Stats strip
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp)
                .clip(MaterialTheme.shapes.medium).background(OrbitColors.Card).padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Stat(if (app.summary.rating > 0) String.format(Locale.US, "%.1f ★", app.summary.rating) else "—", stringResource(R.string.details_rating))
            Stat(app.downloads.ifBlank { "—" }, stringResource(R.string.details_downloads))
            Stat(formatBytes(app.sizeBytes), stringResource(R.string.details_size))
        }

        // Action area
        Box(Modifier.padding(horizontal = 20.dp)) {
            ActionArea(vm, app, install, onSignIn = onSignIn, onOpen = { vm.open(context) })
        }
        vm.purchaseNote?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, modifier = Modifier.padding(20.dp, 10.dp))
        }

        // Screenshots
        if (app.screenshots.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(app.screenshots) { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.height(220.dp).width(124.dp).clip(MaterialTheme.shapes.medium).background(OrbitColors.Card),
                    )
                }
            }
        }

        if (app.whatsNew.isNotBlank()) Section(stringResource(R.string.details_whats_new), app.whatsNew.stripHtml())
        Section(stringResource(R.string.details_about), app.description.ifBlank { app.shortDescription }.stripHtml(), collapsible = true)

        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (app.containsAds) Chip(stringResource(R.string.details_ads))
            if (app.inAppPurchases) Chip(stringResource(R.string.details_iap))
        }
        InfoLine(stringResource(R.string.details_version), app.versionName)
        InfoLine(stringResource(R.string.details_updated), app.updatedOn)
        if (app.permissions.isNotEmpty()) {
            Section(stringResource(R.string.details_permissions, app.permissions.size), app.permissions.joinToString("\n") { it.substringAfterLast('.') }, collapsible = true)
        }
    }
}

@Composable
private fun ActionArea(vm: DetailsViewModel, app: AppDetails, install: InstallState, onSignIn: () -> Unit, onOpen: () -> Unit) {
    val installed = vm.installedVersion
    when (install) {
        InstallState.Resolving -> Progress(stringResource(R.string.details_resolving), null, vm::cancel)
        is InstallState.Downloading -> Progress(
            "${formatBytes(install.downloadedBytes)} / ${formatBytes(install.totalBytes)}",
            install.progress,
            vm::cancel,
        )
        InstallState.Installing -> Progress(stringResource(R.string.details_installing), null, null)
        else -> Column {
            if (install is InstallState.Failed) {
                Text(stringResource(R.string.details_failed, install.message), color = OrbitColors.Danger, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            when {
                !app.installable -> Text(stringResource(R.string.details_unavailable), color = OrbitColors.TextDim)
                installed != null && app.versionCode > installed -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(stringResource(R.string.details_open), onOpen, Modifier.weight(1f))
                    GlowButton(stringResource(R.string.details_update), { vm.install(app) }, Modifier.weight(1f))
                }
                installed != null -> GlowButton(stringResource(R.string.details_open), onOpen, Modifier.fillMaxWidth())
                app.summary.isFree -> GlowButton(stringResource(R.string.details_install), { vm.install(app) }, Modifier.fillMaxWidth())
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Already bought on this account? Install works directly; otherwise Play answers "not purchased".
                    GhostButton(stringResource(R.string.details_install), { vm.install(app) }, Modifier.weight(1f))
                    GlowButton(stringResource(R.string.details_buy, app.summary.price), vm::buy, Modifier.weight(1f))
                }
            }
            if (install is InstallState.Failed && install.needsAccount) {
                Spacer(Modifier.height(8.dp))
                GhostButton(stringResource(R.string.sign_in), onSignIn, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Progress(label: String, progress: Float?, onCancel: (() -> Unit)?) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, modifier = Modifier.weight(1f))
            if (onCancel != null) {
                Text(
                    stringResource(R.string.details_cancel),
                    color = OrbitColors.Teal,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = onCancel).padding(8.dp),
                )
            }
        }
        if (progress == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small), color = OrbitColors.Teal, trackColor = OrbitColors.Card)
        } else {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small), color = OrbitColors.Teal, trackColor = OrbitColors.Card)
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(label, style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
    }
}

@Composable
private fun Section(title: String, body: String, collapsible: Boolean = false) {
    if (body.isBlank()) return
    var expanded by remember { mutableStateOf(!collapsible) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp).animateContentSize()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = OrbitColors.TextDim,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        if (collapsible) {
            Text(
                stringResource(if (expanded) R.string.details_show_less else R.string.details_show_more),
                color = OrbitColors.Teal,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable { expanded = !expanded }.padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
        Text(label, color = OrbitColors.TextDim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun String.stripHtml(): String =
    replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        .trim()

private fun share(context: Context, app: AppDetails) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${app.summary.name}\n${app.shareUrl}")
    context.startActivity(Intent.createChooser(send, null))
}
