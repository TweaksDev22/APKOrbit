package com.apkorbit.store.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.apkorbit.store.ui.components.bouncyClick
import com.apkorbit.store.ui.components.errorText
import com.apkorbit.store.ui.components.OrbitProgressBar
import com.apkorbit.store.ui.components.formatDuration
import com.apkorbit.store.ui.components.formatBytes
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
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
    val wishlist = app.wishlist.ids

    var beta by mutableStateOf<AppDetails.Beta?>(null)
        private set
    var betaBusy by mutableStateOf(false)
        private set
    var privacy by mutableStateOf<UiState<com.apkorbit.store.data.play.PrivacyReport>?>(null)
        private set
    var message by mutableStateOf<String?>(null)
    var reviews by mutableStateOf<List<com.apkorbit.store.data.play.UserReview>>(emptyList())
        private set
    var related by mutableStateOf<List<com.apkorbit.store.data.play.AppSection>>(emptyList())
        private set
    var reviewSummary by mutableStateOf<com.apkorbit.store.data.play.ReviewSummary.Summary?>(null)
        private set
    val watched = app.local.watched
    fun toggleWatch() = app.local.toggleWatch(packageName)
    /** The bell: notify about this installed app's next update, whatever the general alert setting. */
    val watchUpdates = app.local.watchUpdates
    fun toggleWatchUpdates() {
        app.local.toggleWatchUpdates(packageName)
        runCatching { com.apkorbit.store.notify.UpdateCheckWorker.schedule(app.appContext) }
    }
    val appInfo get() = app.installedApps.info(packageName)
    val largestApps get() = app.installedApps.largest()

    init {
        refresh()
        viewModelScope.launch { if (app.wishlist.ids.value.isEmpty()) runCatching { app.wishlist.refresh() } }
    }

    fun toggleWishlist(details: AppDetails) = viewModelScope.launch {
        runCatching { app.wishlist.toggle(details.summary) }.onFailure { message = it.message }
    }

    fun setBeta(join: Boolean) {
        betaBusy = true
        viewModelScope.launch {
            runCatching { app.store.setBeta(packageName, join) }
                .onSuccess { subscribed -> beta = beta?.copy(subscribed = subscribed) }
                .onFailure { message = it.message }
            betaBusy = false
        }
    }

    fun loadPrivacy() {
        if (privacy is UiState.Ready || privacy == UiState.Loading) return
        privacy = UiState.Loading
        viewModelScope.launch { privacy = load { app.store.privacy(packageName) } }
    }

    // Backups and shares run in the app's scope (see BackupJobs), so leaving this page is fine.
    val backups = app.backups.states
    fun backup() = app.backups.backup(packageName)
    fun shareApk() = app.backups.share(packageName)

    var uninstalling by mutableStateOf(false)
        private set

    /** Asks Android to uninstall (it shows its own confirmation). */
    fun uninstall() {
        uninstalling = true
        viewModelScope.launch {
            app.installs.uninstall(packageName)
            recheckInstalled()
            uninstalling = false
        }
    }

    fun refresh() {
        state = UiState.Loading
        viewModelScope.launch {
            state = load { app.store.details(packageName) }
            beta = (state as? UiState.Ready)?.data?.beta
            if (state is UiState.Ready) {
                launch {
                    val page = runCatching { app.store.reviews(packageName, com.apkorbit.store.data.play.ReviewFilter.ALL).reviews }.getOrDefault(emptyList())
                    reviews = page.take(3)
                    reviewSummary = com.apkorbit.store.data.play.ReviewSummary.of(page)
                }
                launch { related = runCatching { app.store.related(packageName) }.getOrDefault(emptyList()) }
            }
        }
    }

    fun recheckInstalled() {
        installedVersion = app.installedApps.versionCode(packageName)
    }

    fun install(details: AppDetails) =
        app.installs.install(packageName, details.versionCode, details.offerType, details.summary.name, details.summary.iconUrl, details.versionName)

    fun cancel() = app.installs.cancel(packageName)
    fun pause() = app.installs.pause(packageName)
    fun resume() = app.installs.resume(packageName)

    /** The version kept from before the last update, if any. */
    val previous get() = app.rollback.saved(packageName)
    fun rollBack(label: String) = app.installs.rollBack(packageName, label)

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
fun DetailsScreen(
    packageName: String,
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onApp: (String) -> Unit = {},
    onDeveloper: (id: String, name: String) -> Unit = { _, _ -> },
    onReviews: (String) -> Unit = {},
) {
    val g = graph
    val vm = viewModel(key = packageName) { DetailsViewModel(g, packageName) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            Spacer(Modifier.weight(1f))
            val ready = vm.state as? UiState.Ready
            val wished by vm.wishlist.collectAsState()
            if (ready != null) {
                val inList = vm.packageName in wished
                IconButton(onClick = { vm.toggleWishlist(ready.data) }) {
                    Icon(
                        if (inList) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                        tint = if (inList) OrbitColors.Danger else OrbitColors.Text,
                    )
                }
            }
            var collectionsOpen by remember { mutableStateOf(false) }
            if (ready != null) {
                IconButton(onClick = { collectionsOpen = true }) { Icon(Icons.Rounded.BookmarkAdd, null) }
            }
            if (collectionsOpen) {
                GlassSheet(onDismiss = { collectionsOpen = false }, title = stringResource(R.string.collections_add)) {
                    CollectionPicker(packageName)
                }
            }
            if (ready != null && ready.data.shareUrl.isNotBlank()) {
                var shareOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { shareOpen = true }) { Icon(Icons.Rounded.Share, null) }
                if (shareOpen) {
                    GlassSheet(onDismiss = { shareOpen = false }, title = stringResource(R.string.share_title)) {
                        ShareSheet(ready.data)
                    }
                }
            }
        }
        when (val s = vm.state) {
            UiState.Loading -> Loading()
            is UiState.Error -> ErrorMessage(s.error, vm::refresh)
            is UiState.Ready -> Details(vm, s.data, onSignIn, onApp, onDeveloper, onReviews)
        }
    }
}

@Composable
private fun Details(
    vm: DetailsViewModel,
    app: AppDetails,
    onSignIn: () -> Unit,
    onApp: (String) -> Unit,
    onDeveloper: (String, String) -> Unit,
    onReviews: (String) -> Unit,
) {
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
            // The icon pops in, settling into place.
            val pop = remember { androidx.compose.animation.core.Animatable(0.7f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 300f)) }
            AppIcon(app.summary.iconUrl, 84.dp, Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value })
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(app.summary.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    app.summary.developer, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Teal,
                    modifier = Modifier.clickable(enabled = app.developerId.isNotBlank()) { onDeveloper(app.developerId, app.summary.developer) },
                )
            }
        }

        // Stats strip
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp)
                .glass(MaterialTheme.shapes.medium).padding(vertical = 12.dp),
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
        if (vm.installedVersion != null) WatchUpdatesRow(vm)
        vm.purchaseNote?.let {
            Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, modifier = Modifier.padding(20.dp, 10.dp))
        }
        vm.message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Teal, modifier = Modifier.padding(20.dp, 10.dp))
        }

        // The installed copy is signed by a different key than Google Play's: it may be modified or fake.
        if (vm.installedVersion != null) FakeAppCard(vm.packageName, app.certificateShas)

        // Backup and share, for apps on the device
        if (vm.installedVersion != null) {
            val jobs by vm.backups.collectAsState()
            when (val job = jobs[vm.packageName]) {
                is com.apkorbit.store.system.BackupJobs.State.Working -> Box(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                    OrbitProgressBar(
                        job.progress.takeIf { it > 0f },
                        stringResource(if (job.share) R.string.backup_preparing_share else R.string.backup_saving),
                        null, null,
                    )
                }
                else -> Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(stringResource(R.string.backup_save), vm::backup, Modifier.weight(1f))
                        GhostButton(stringResource(R.string.backup_share), vm::shareApk, Modifier.weight(1f))
                    }
                    when (job) {
                        is com.apkorbit.store.system.BackupJobs.State.Done -> if (job.message.isNotBlank()) {
                            Text(job.message, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Teal, modifier = Modifier.padding(top = 8.dp))
                        }
                        is com.apkorbit.store.system.BackupJobs.State.Failed ->
                            Text(job.message, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Danger, modifier = Modifier.padding(top = 8.dp))
                        else -> Unit
                    }
                }
            }
        }

        // Go back to the version before the last update
        vm.previous?.takeIf { vm.installedVersion != null }?.let { prev ->
            var confirm by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).glass(MaterialTheme.shapes.large).padding(16.dp)) {
                Text(stringResource(R.string.rollback_title, prev.versionName), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (confirm) R.string.rollback_warning else R.string.rollback_body), style = MaterialTheme.typography.bodyMedium,
                    color = if (confirm) OrbitColors.Danger else OrbitColors.TextDim)
                Spacer(Modifier.height(10.dp))
                if (confirm) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(stringResource(R.string.details_cancel), { confirm = false }, Modifier.weight(1f))
                        GlowButton(stringResource(R.string.rollback_confirm), { confirm = false; vm.rollBack(app.summary.name) }, Modifier.weight(1f))
                    }
                } else {
                    GhostButton(stringResource(R.string.rollback_action), { confirm = true }, Modifier.fillMaxWidth())
                }
            }
        }

        // Tracking libraries inside the installed copy, found on the device
        if (vm.installedVersion != null) TrackersCard(vm.packageName, vm.installedVersion)

        // Installed app facts and Android's own settings for it
        if (vm.installedVersion != null) {
            vm.appInfo?.let { info -> InstalledInfoCard(info, vm.packageName) }
        }

        // Beta program
        vm.beta?.let { beta ->
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).glass(MaterialTheme.shapes.large).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Science, null, tint = OrbitColors.Teal)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.beta_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (beta.subscribed) Chip(stringResource(R.string.beta_joined), color = OrbitColors.Teal)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(if (beta.subscribed) R.string.beta_body_joined else R.string.beta_body),
                    style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
                )
                Spacer(Modifier.height(10.dp))
                if (vm.betaBusy) {
                    com.apkorbit.store.ui.components.OrbitProgressBar(null, stringResource(R.string.details_resolving), null, null)
                } else if (beta.subscribed) {
                    GhostButton(stringResource(R.string.beta_leave), { vm.setBeta(false) }, Modifier.fillMaxWidth())
                } else {
                    GlowButton(stringResource(R.string.beta_join), { vm.setBeta(true) }, Modifier.fillMaxWidth())
                }
            }
        }

        // Screenshots
        if (app.screenshots.isNotEmpty()) {
            var viewing by remember { mutableStateOf<Int?>(null) }
            val metered by com.apkorbit.store.system.NetworkState.metered.collectAsState()
            viewing?.let { com.apkorbit.store.ui.components.ScreenshotViewer(app.screenshots, it) { viewing = null } }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // No content key: Play sometimes lists the same screenshot URL twice, and a
                // duplicate LazyRow key crashes. The index (the default) is unique and the order is fixed.
                items(app.screenshots.size) { index ->
                    val url = app.screenshots[index]
                    AsyncImage(
                        model = com.apkorbit.store.ui.components.playImage(url, if (metered) 420 else 660, byHeight = true),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.height(220.dp).width(124.dp).glass(MaterialTheme.shapes.medium)
                            .clickable { viewing = index },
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
        if (app.versionCode > 0) InfoLine(stringResource(R.string.details_version_code), app.versionCode.toString())
        InfoLine(stringResource(R.string.details_updated), app.updatedOn)
        if (app.permissions.isNotEmpty()) {
            Section(stringResource(R.string.details_permissions, app.permissions.size), app.permissions.joinToString("\n") { it.substringAfterLast('.') }, collapsible = true)
        }
        PrivacyCard(vm)

        // Ratings and reviews
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.reviews_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton(onClick = { onReviews(app.summary.packageName) }) {
                Text(stringResource(R.string.reviews_see_all), color = OrbitColors.Teal)
            }
        }
        RatingBars(app.summary.rating, app.ratingCount, app.stars)
        vm.reviewSummary?.let { ReviewSummaryCard(it) }
        vm.reviews.forEach { ReviewCard(it, Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) }

        // Similar apps
        vm.related.forEach { section -> com.apkorbit.store.ui.components.SectionRow(section) { onApp(it.packageName) } }
    }
}

/** Google Play's Data safety, loaded when the user opens it. */
@Composable
private fun PrivacyCard(vm: DetailsViewModel) {
    Column(Modifier.fillMaxWidth().padding(16.dp).glass(MaterialTheme.shapes.large).animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().clickable { vm.loadPrivacy() }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Shield, null, tint = OrbitColors.Teal)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.privacy_subtitle), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            }
        }
        when (val p = vm.privacy) {
            null -> Unit
            UiState.Loading -> Loading(Modifier.fillMaxWidth().height(80.dp))
            is UiState.Error -> Text(errorText(p.error), color = OrbitColors.TextDim, modifier = Modifier.padding(16.dp))
            is UiState.Ready -> Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                val r = p.data
                PrivacyGroup(stringResource(R.string.privacy_shared), r.shared, OrbitColors.Danger)
                PrivacyGroup(stringResource(R.string.privacy_collected), r.collected, OrbitColors.Star)
                if (r.security.isNotEmpty()) {
                    Text(stringResource(R.string.privacy_security), style = MaterialTheme.typography.labelLarge, color = OrbitColors.Teal, modifier = Modifier.padding(top = 10.dp))
                    r.security.forEach { Text("✓ $it", style = MaterialTheme.typography.bodyMedium) }
                }
                if (r.shared.isEmpty() && r.collected.isEmpty()) {
                    Text(stringResource(R.string.privacy_none), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PrivacyGroup(title: String, sections: List<com.apkorbit.store.data.play.PrivacySection>, accent: androidx.compose.ui.graphics.Color) {
    if (sections.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelLarge, color = accent, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
    sections.forEach { section ->
        Text(section.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(vertical = 4.dp),
        ) { section.items.forEach { Chip(it) } }
    }
}

/** Bell on/off under the action row: a notification for this app's next update. */
@Composable
private fun WatchUpdatesRow(vm: DetailsViewModel) {
    val watching by vm.watchUpdates.collectAsState()
    val on = vm.packageName in watching
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 2.dp).clip(MaterialTheme.shapes.small).clickable(onClick = vm::toggleWatchUpdates).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (on) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone, null,
            tint = if (on) OrbitColors.Teal else OrbitColors.TextDim, modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(if (on) R.string.watch_updates_off else R.string.watch_updates_on),
            style = MaterialTheme.typography.labelLarge, color = if (on) OrbitColors.Teal else OrbitColors.TextDim,
        )
    }
}

@Composable
private fun ActionArea(vm: DetailsViewModel, app: AppDetails, install: InstallState, onSignIn: () -> Unit, onOpen: () -> Unit) {
    val installed = vm.installedVersion
    val g = graph
    val metered by com.apkorbit.store.system.NetworkState.metered.collectAsState()
    var confirmLarge by remember { mutableStateOf(false) }
    val warnMb = g.settings.largeDownloadWarnMb
    // On mobile data a big app asks first; the dialog's Continue then starts it. A prefetched
    // update (Ready) is already on disk, so nothing would be downloaded: install straight away.
    val startInstall: () -> Unit = {
        if (install !is InstallState.Ready && com.apkorbit.store.ui.components.isLargeDownload(app.sizeBytes, warnMb, metered)) { confirmLarge = true } else { vm.install(app) }
    }
    // Set when reopening the system's confirmation failed; cleared when the state moves on.
    var confirmFailed by remember(install) { mutableStateOf(false) }
    if (confirmLarge) {
        com.apkorbit.store.ui.components.LargeDownloadDialog(app.sizeBytes, onContinue = { vm.install(app) }, onDismiss = { confirmLarge = false })
    }
    when (install) {
        InstallState.Resolving -> OrbitProgressBar(null, stringResource(R.string.details_resolving), null, vm::cancel)
        is InstallState.Downloading -> OrbitProgressBar(
            progress = install.progress,
            title = "${formatBytes(install.downloadedBytes)} / ${formatBytes(install.totalBytes)}",
            detail = listOfNotNull(
                stringResource(R.string.delta_badge).takeIf { install.delta },
                install.bytesPerSecond.takeIf { it > 0 }?.let { stringResource(R.string.details_speed, formatBytes(it)) },
                install.secondsLeft?.let { stringResource(R.string.details_eta, formatDuration(it)) },
            ).joinToString(" · ").ifBlank { null },
            onCancel = vm::pause,
        )
        InstallState.Installing -> OrbitProgressBar(null, stringResource(R.string.details_installing), null, null)
        // The system's confirmation did not surface (some containers swallow it): offer it again.
        InstallState.WaitingForUser -> Column {
            Text(stringResource(R.string.waiting_confirm_body), color = OrbitColors.TextDim, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            GlowButton(stringResource(R.string.waiting_confirm_action), { confirmFailed = !g.installs.confirm(vm.packageName) }, Modifier.fillMaxWidth())
            if (confirmFailed) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.confirm_unavailable), color = OrbitColors.Danger, style = MaterialTheme.typography.bodyMedium)
            }
        }
        InstallState.Queued -> OrbitProgressBar(null, stringResource(R.string.downloads_queued), null, vm::cancel)
        is InstallState.Paused -> Column {
            if (install.waitingForNetwork) {
                Text(stringResource(R.string.downloads_waiting_network_body), color = OrbitColors.TextDim, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton(stringResource(R.string.details_cancel), vm::cancel, Modifier.weight(1f))
                GlowButton(stringResource(R.string.downloads_resume), vm::resume, Modifier.weight(1f))
            }
        }
        is InstallState.NeedsApproval -> PermissionApproval(vm.packageName, install.newPermissions, install.trackers)
        else -> Column {
            if (install is InstallState.Failed) {
                Text(stringResource(R.string.details_failed, install.message), color = OrbitColors.Danger, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            if (install is InstallState.Ready) {
                Text(stringResource(R.string.update_ready_body), color = OrbitColors.Teal, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
            }
            when {
                // Installed: Uninstall next to Update or Open, like Google Play.
                installed != null && app.versionCode > installed && app.installable -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    UninstallButton(vm, Modifier.weight(1f))
                    GlowButton(stringResource(R.string.details_update), startInstall, Modifier.weight(1f))
                }
                installed != null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    UninstallButton(vm, Modifier.weight(1f))
                    GlowButton(stringResource(R.string.details_open), onOpen, Modifier.weight(1f))
                }
                !app.installable || app.versionCode <= 0L -> Column {
                    Text(stringResource(R.string.details_unavailable), color = OrbitColors.TextDim)
                    Spacer(Modifier.height(8.dp))
                    // Not out yet / not here: get a notification when it can be installed.
                    val watched by vm.watched.collectAsState()
                    val on = vm.packageName in watched
                    if (on) GhostButton(stringResource(R.string.watch_on), vm::toggleWatch, Modifier.fillMaxWidth())
                    else GlowButton(stringResource(R.string.watch_action), vm::toggleWatch, Modifier.fillMaxWidth())
                }
                app.summary.isFree -> GlowButton(stringResource(R.string.details_install), startInstall, Modifier.fillMaxWidth())
                else -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Already bought on this account? Install works directly; otherwise Play answers "not purchased".
                    GhostButton(stringResource(R.string.details_install), startInstall, Modifier.weight(1f))
                    GlowButton(stringResource(R.string.details_buy, app.summary.price), vm::buy, Modifier.weight(1f))
                }
            }
            if (install is InstallState.Failed && install.noSpace) {
                Spacer(Modifier.height(8.dp))
                SpaceHelp(vm)
            }
            if (install is InstallState.Failed && install.needsAccount) {
                Spacer(Modifier.height(8.dp))
                GhostButton(stringResource(R.string.sign_in), onSignIn, Modifier.fillMaxWidth())
            }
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

/** A QR code and the link for an app, so it can be shared face to face or sent on. */
@Composable
private fun ShareSheet(app: AppDetails) {
    val context = LocalContext.current
    val qr = remember(app.shareUrl) { com.apkorbit.store.system.QrCodes.bitmap(app.shareUrl) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (qr != null) {
            androidx.compose.foundation.Image(
                bitmap = qr.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.padding(8.dp).size(220.dp).clip(MaterialTheme.shapes.medium)
                    .background(androidx.compose.ui.graphics.Color.White).padding(10.dp),
            )
        }
        Text(app.shareUrl, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(stringResource(R.string.share_copy), {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText(app.summary.name, app.shareUrl))
                android.widget.Toast.makeText(context, R.string.crash_copied, android.widget.Toast.LENGTH_SHORT).show()
            }, Modifier.weight(1f))
            GlowButton(stringResource(R.string.share_send), { share(context, app) }, Modifier.weight(1f))
        }
        // Opens the app's page in Google Play (or a browser), straight from its share link.
        GhostButton(stringResource(R.string.open_in_play), {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(app.shareUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }, Modifier.fillMaxWidth().padding(top = 10.dp))
    }
}

@Composable
private fun UninstallButton(vm: DetailsViewModel, modifier: Modifier) {
    Box(
        modifier.clip(androidx.compose.foundation.shape.CircleShape)
            .border(1.dp, OrbitColors.Danger.copy(alpha = 0.6f), androidx.compose.foundation.shape.CircleShape)
            .then(Modifier.bouncyClick(enabled = !vm.uninstalling, onClick = vm::uninstall))
            .padding(horizontal = 22.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.details_uninstall), style = MaterialTheme.typography.labelLarge, color = OrbitColors.Danger)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ReviewSummaryCard(summary: com.apkorbit.store.data.play.ReviewSummary.Summary) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp).glass(MaterialTheme.shapes.large).padding(16.dp)) {
        Text(stringResource(R.string.summary_title, summary.basedOn), style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
        if (summary.praised.isNotEmpty()) {
            Text(stringResource(R.string.summary_praised), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Teal, modifier = Modifier.padding(top = 8.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                summary.praised.forEach { Chip("👍 $it") }
            }
        }
        if (summary.complaints.isNotEmpty()) {
            Text(stringResource(R.string.summary_complaints), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Danger, modifier = Modifier.padding(top = 10.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                summary.complaints.forEach { Chip("👎 $it") }
            }
        }
    }
}

@Composable
private fun InstalledInfoCard(info: com.apkorbit.store.data.device.InstalledApps.AppInfo, packageName: String) {
    val context = LocalContext.current
    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp).glass(MaterialTheme.shapes.large).padding(vertical = 8.dp)) {
        Text(stringResource(R.string.info_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        InfoLine(stringResource(R.string.info_size), formatBytes(info.apkBytes))
        InfoLine(stringResource(R.string.info_installed), date.format(java.util.Date(info.installed)))
        InfoLine(stringResource(R.string.info_updated), date.format(java.util.Date(info.updated)))
        InfoLine(stringResource(R.string.info_installer), info.installer ?: "—")
        InfoLine(stringResource(R.string.info_package), packageName)
        Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            GhostButton(stringResource(R.string.info_settings), {
                runCatching {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
                }
            }, Modifier.fillMaxWidth())
        }
    }
}

/** Not enough room: the biggest apps, each with a way to remove it. */
@Composable
private fun SpaceHelp(vm: DetailsViewModel) {
    val context = LocalContext.current
    val apps = remember { vm.largestApps }
    Column(Modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(12.dp)) {
        Text(stringResource(R.string.space_suggest), style = MaterialTheme.typography.titleMedium)
        apps.forEach { (app, size) ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    Text(formatBytes(size), style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
                }
                androidx.compose.material3.TextButton(onClick = {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.parse("package:${app.packageName}"))) }
                }) { Text(stringResource(R.string.details_uninstall), color = OrbitColors.Danger) }
            }
        }
    }
}

/** The known trackers in the installed copy of an app, scanned on the device. */
@Composable
private fun TrackersCard(packageName: String, version: Any?) {
    val g = graph
    var found by remember(packageName, version) { mutableStateOf<List<com.apkorbit.store.security.TrackerScanner.Tracker>?>(null) }
    var failed by remember(packageName, version) { mutableStateOf(false) }
    LaunchedEffect(packageName, version) {
        val result = runCatching { g.trackers.scanInstalled(packageName) }.getOrNull()
        if (result == null) failed = true else found = result
    }
    if (failed) return
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp).glass(MaterialTheme.shapes.large).padding(16.dp)) {
        val list = found
        Text(
            if (list.isNullOrEmpty()) stringResource(R.string.trackers_title) else stringResource(R.string.trackers_title_count, list.size),
            style = MaterialTheme.typography.titleMedium,
        )
        when {
            list == null -> Text(stringResource(R.string.trackers_scanning), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            list.isEmpty() -> Text(stringResource(R.string.trackers_none), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Teal)
            else -> list.groupBy { it.kind }.forEach { (kind, items) ->
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(when (kind) {
                        com.apkorbit.store.security.TrackerScanner.Kind.ADS -> R.string.trackers_kind_ads
                        com.apkorbit.store.security.TrackerScanner.Kind.ANALYTICS -> R.string.trackers_kind_analytics
                        com.apkorbit.store.security.TrackerScanner.Kind.CRASH -> R.string.trackers_kind_crash
                        com.apkorbit.store.security.TrackerScanner.Kind.SOCIAL -> R.string.trackers_kind_social
                    }),
                    style = MaterialTheme.typography.labelLarge, color = OrbitColors.Star,
                )
                items.forEach { Text("• ${it.name}", style = MaterialTheme.typography.bodyMedium) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.trackers_note), style = MaterialTheme.typography.bodySmall, color = OrbitColors.TextDim)
    }
}

/**
 * Warns when the copy on the device is signed by a different key than Google Play reports for this
 * app — a strong sign it was modified or is a fake. Silent when the signer matches or Play gave no
 * certificate. Comparison runs on the device; nothing is sent.
 */
@Composable
private fun FakeAppCard(packageName: String, officialShas: List<String>) {
    val g = graph
    val matches = remember(packageName, officialShas) { g.installedApps.matchesOfficialSigner(packageName, officialShas) }
    if (matches != false) return
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)
            .glass(MaterialTheme.shapes.large).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.GppMaybe, null, tint = OrbitColors.Danger)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.fake_title), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Danger)
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.fake_body), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
    }
}
