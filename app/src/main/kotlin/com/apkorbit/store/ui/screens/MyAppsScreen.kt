package com.apkorbit.store.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import com.apkorbit.store.ui.theme.glass
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.data.device.InstalledApps
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.AppUpdate
import com.apkorbit.store.data.play.StoreError
import com.apkorbit.store.install.InstallState
import com.apkorbit.store.ui.UiState
import com.apkorbit.store.ui.components.AppRow
import com.apkorbit.store.ui.components.adaptiveItems
import com.apkorbit.store.ui.components.ErrorMessage
import com.apkorbit.store.ui.components.GhostButton
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.Message
import com.apkorbit.store.ui.components.OrbitProgressRing
import com.apkorbit.store.ui.components.formatBytes
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.OrbitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An installed app with its Play name and icon when Play knows it. */
typealias Listed = Pair<InstalledApps.LocalApp, AppSummary?>

/** One line of an exported app list, for moving a set of apps to another device. */
@kotlinx.serialization.Serializable
private data class ExportEntry(val packageName: String, val name: String)

class MyAppsViewModel(private val app: AppGraph) : ViewModel() {
    var updates by mutableStateOf<UiState<List<AppUpdate>>>(UiState.Loading)
        private set
    /** Updates the user chose to skip; shown folded at the end of the list. */
    var ignoredUpdates by mutableStateOf<List<AppUpdate>>(emptyList())
        private set
    private var allUpdates: List<AppUpdate> = emptyList()
    private var lastShown: Set<String> = emptySet()

    /** Packages ticked for "Update selected". New updates start ticked; the user can untick them. */
    var selectedUpdates by mutableStateOf<Set<String>>(emptySet())
        private set
    var store by mutableStateOf<UiState<List<Listed>>>(UiState.Loading)
        private set
    var device by mutableStateOf<UiState<List<Listed>>>(UiState.Loading)
        private set
    var library by mutableStateOf<UiState<List<AppSummary>>>(UiState.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set

    val installStates = app.installs.states
    val packageChanges = app.packageEvents.changes

    private var lastLoad = 0L

    /** Re-reads the device and asks Play for updates. Quiet when [force] is false and it ran recently. */
    fun refresh(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastLoad < 1500) return
        lastLoad = now
        viewModelScope.launch {
            refreshing = true
            val apps = withContext(Dispatchers.IO) { app.installedApps.deviceApps() }
            val storeNames = withContext(Dispatchers.IO) { apps.filter { app.installedApps.isStoreApp(it.packageName) }.map { it.packageName }.toSet() }
            // Show the local lists right away, then decorate them with Play icons.
            device = UiState.Ready(apps.map { it to null })
            store = UiState.Ready(apps.filter { it.packageName in storeNames }.map { it to null })
            val play = runCatching { app.store.summaries(apps.map { it.packageName }) }.getOrDefault(emptyMap())
            device = UiState.Ready(apps.map { it to play[it.packageName] })
            store = UiState.Ready(apps.filter { it.packageName in storeNames }.map { it to play[it.packageName] })
            val result = load {
                app.store.checkUpdates(apps.map { com.apkorbit.store.data.play.InstalledPackage(it.packageName, it.versionCode) })
                    .sortedBy { it.app.name.lowercase() }
            }
            if (result is UiState.Ready) {
                allUpdates = result.data
                applyIgnored()
            } else {
                updates = result
            }
            refreshing = false
        }
    }

    val wishlist = app.wishlist.apps
    var wishlistState by mutableStateOf<UiState<Unit>>(UiState.Loading)
        private set
    var restoreMessage by mutableStateOf<String?>(null)

    // ---- Several apps at once (device tab) ----
    var selected by mutableStateOf<Set<String>>(emptySet())
        private set
    var removing by mutableStateOf(false)
        private set

    fun toggleSelect(pkg: String) {
        selected = if (pkg in selected) selected - pkg else selected + pkg
    }

    fun clearSelection() { selected = emptySet() }

    /** One Android confirmation per app, one after another. */
    fun uninstallSelected() {
        val list = selected.toList()
        removing = true
        viewModelScope.launch {
            list.forEach { pkg -> runCatching { app.installs.uninstall(pkg) } }
            selected = emptySet()
            removing = false
            refresh(force = true)
        }
    }

    // ---- Apps from other stores ----
    var others by mutableStateOf<Map<String, List<InstalledApps.LocalApp>>>(emptyMap())
        private set

    fun loadOthers() = viewModelScope.launch {
        others = withContext(Dispatchers.IO) { app.installedApps.fromOtherStores() }
    }

    fun importOthers() {
        app.installedApps.adopt(others.values.flatten().map { it.packageName })
        others = emptyMap()
        refresh(force = true)
    }

    fun refreshWishlist() {
        viewModelScope.launch { wishlistState = load { app.wishlist.refresh(); Unit } }
    }

    /** Installs an .apk / .apks / .xapk the user picked. */
    fun restore(uri: android.net.Uri, context: android.content.Context) = viewModelScope.launch {
        runCatching { app.backup.prepareRestore(uri) }
            .onSuccess { r ->
                val label = runCatching {
                    @Suppress("DEPRECATION")
                    val info = context.packageManager.getPackageArchiveInfo(r.apks.first().absolutePath, 0)!!
                    info.applicationInfo!!.apply { sourceDir = r.apks.first().absolutePath; publicSourceDir = sourceDir }
                        .loadLabel(context.packageManager).toString()
                }.getOrDefault(r.packageName)
                restoreMessage = context.getString(R.string.notif_installing, label) +
                    if (r.hasObb) "\n" + context.getString(R.string.restore_obb_notice) else ""
                app.installs.installLocal(r.packageName, r.apks, label)
            }
            .onFailure { restoreMessage = context.getString(R.string.error_generic, it.message ?: "") }
    }

    fun refreshLibrary() {
        library = UiState.Loading
        viewModelScope.launch { library = load { app.store.library() } }
    }

    /** Writes the device's app list (package + name) as JSON to [uri], for moving to another device. */
    fun exportList(uri: android.net.Uri, context: android.content.Context) = viewModelScope.launch {
        val count = withContext(Dispatchers.IO) {
            val list = app.installedApps.deviceApps().map { ExportEntry(it.packageName, it.label) }
            runCatching {
                val text = kotlinx.serialization.json.Json.encodeToString(
                    kotlinx.serialization.builtins.ListSerializer(ExportEntry.serializer()), list,
                )
                context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            }
            list.size
        }
        restoreMessage = context.getString(R.string.export_done, count)
    }

    /** Reads an exported list from [uri] and queues installs for the apps not already on this device. */
    fun importList(uri: android.net.Uri, context: android.content.Context) = viewModelScope.launch {
        val entries = withContext(Dispatchers.IO) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@runCatching emptyList()
                kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                    .decodeFromString(kotlinx.serialization.builtins.ListSerializer(ExportEntry.serializer()), text)
            }.getOrDefault(emptyList())
        }
        var queued = 0
        entries.filterNot { app.installedApps.isInstalled(it.packageName) }.forEach { e ->
            runCatching {
                val d = app.store.details(e.packageName)
                if (d.installable && d.versionCode > 0) {
                    app.installs.install(e.packageName, d.versionCode, d.offerType, d.summary.name, d.summary.iconUrl, d.versionName)
                    queued++
                }
            }
        }
        restoreMessage = if (queued == 0) context.getString(R.string.import_none) else context.getString(R.string.import_queued, queued)
    }

    private fun applyIgnored() {
        val (show, hidden) = app.local.partition(allUpdates)
        updates = UiState.Ready(show)
        ignoredUpdates = hidden
        // Keep what the user already ticked; tick anything newly offered since the last refresh.
        val shown = show.map { it.app.packageName }.toSet()
        val newlyOffered = shown - lastShown
        selectedUpdates = (selectedUpdates intersect shown) + newlyOffered
        lastShown = shown
        app.local.saveUpdates(show)
        widgetRefresh()
    }

    fun toggleUpdate(pkg: String) {
        selectedUpdates = if (pkg in selectedUpdates) selectedUpdates - pkg else selectedUpdates + pkg
    }

    fun setAllUpdates(select: Boolean) {
        selectedUpdates = if (select) (updates as? UiState.Ready)?.data?.map { it.app.packageName }?.toSet().orEmpty() else emptySet()
    }

    private fun widgetRefresh() = com.apkorbit.store.widget.UpdatesWidget.refresh(app.appContext)

    /** Installed apps whose next update should notify, whatever the general alert setting. */
    val watchUpdates = app.local.watchUpdates
    fun toggleWatchUpdates(packageName: String) {
        app.local.toggleWatchUpdates(packageName)
        runCatching { com.apkorbit.store.notify.UpdateCheckWorker.schedule(app.appContext) }
    }
    fun ignoreVersion(u: AppUpdate) { app.local.ignoreVersion(u.app.packageName, u.newVersionCode); applyIgnored() }
    fun ignoreApp(u: AppUpdate) { app.local.ignoreApp(u.app.packageName); applyIgnored() }
    fun unignore(u: AppUpdate) { app.local.unignore(u.app.packageName); applyIgnored() }

    fun update(u: AppUpdate) =
        app.installs.install(u.app.packageName, u.newVersionCode, u.offerType, u.app.name, u.app.iconUrl, u.newVersionName)

    /** Installs the ticked updates, smallest first (if chosen) so most finish quickly. */
    fun updateSelected() = (updates as? UiState.Ready)?.data
        ?.filter { it.app.packageName in selectedUpdates }
        ?.let { list -> if (app.settings.smallestFirst) list.sortedBy { it.downloadBytes } else list }
        ?.forEach(::update)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyAppsScreen(
    onApp: (String) -> Unit,
    onSignIn: () -> Unit,
    contentPadding: PaddingValues,
    startTab: Int = 0,
    onDownloads: () -> Unit = {},
    onCollections: () -> Unit = {},
) {
    val g = graph
    val vm = viewModel { MyAppsViewModel(g) }
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    val active by g.accounts.active.collectAsState()
    val changes by vm.packageChanges.collectAsState()

    LaunchedEffect(active?.email) { vm.refreshLibrary(); vm.refreshWishlist() }
    LaunchedEffect(changes) { vm.refresh(force = true) }        // an app was installed/updated/removed
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } } // back from elsewhere

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val queue by g.installs.queue.collectAsState()
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.my_apps_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            HeaderButton(androidx.compose.material.icons.Icons.Rounded.CollectionsBookmark, null, onCollections)
            HeaderButton(androidx.compose.material.icons.Icons.Rounded.Download, queue.size.takeIf { it > 0 }, onDownloads)
        }
        val updatesCount = (vm.updates as? UiState.Ready)?.data?.size ?: 0
        val titles = listOf(
            stringResource(R.string.tab_updates) + if (updatesCount > 0) " ($updatesCount)" else "",
            stringResource(R.string.tab_installed),
            stringResource(R.string.tab_device),
            stringResource(R.string.tab_library),
            stringResource(R.string.tab_wishlist),
        )
        PrimaryScrollableTabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
            contentColor = OrbitColors.Text,
            edgePadding = 12.dp,
            divider = {},
        ) {
            titles.forEachIndexed { i, title ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
            }
        }
        val bottom = PaddingValues(top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp)
        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = {
                when (tab) {
                    3 -> vm.refreshLibrary()
                    4 -> vm.refreshWishlist()
                    else -> vm.refresh(force = true)
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            when (tab) {
                0 -> UpdatesTab(vm, onApp, bottom)
                1 -> InstalledTab(vm.store, R.string.installed_none, onApp, bottom) { vm.refresh(force = true) }
                2 -> Column {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    ) { uri -> if (uri != null) vm.restore(uri, context) }
                    GhostButton(
                        stringResource(R.string.restore_from_file),
                        { picker.launch(arrayOf("application/vnd.android.package-archive", "application/zip", "application/octet-stream", "*/*")) },
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    // Move a whole set of apps to another device: export the list here, import it there.
                    val exportPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
                    ) { uri -> if (uri != null) vm.exportList(uri, context) }
                    val importPicker = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    ) { uri -> if (uri != null) vm.importList(uri, context) }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                        GhostButton(stringResource(R.string.export_list), { exportPicker.launch("apkorbit-apps.json") }, Modifier.weight(1f))
                        GhostButton(stringResource(R.string.import_list), { importPicker.launch(arrayOf("application/json")) }, Modifier.weight(1f))
                    }
                    vm.restoreMessage?.let { Text(it, color = OrbitColors.Teal, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
                    LaunchedEffect(Unit) { vm.loadOthers() }
                    // Apps another store installed: one tap to let APKOrbit look after them.
                    if (vm.others.isNotEmpty()) {
                        val count = vm.others.values.sumOf { it.size }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(MaterialTheme.shapes.medium).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(R.string.import_body, count, vm.others.keys.joinToString(", ")),
                                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                            )
                            androidx.compose.material3.TextButton(onClick = vm::importOthers) { Text(stringResource(R.string.import_action), color = OrbitColors.Teal) }
                        }
                    }
                    // Selection bar for removing several apps.
                    if (vm.selected.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(MaterialTheme.shapes.medium).padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.select_count, vm.selected.size), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            androidx.compose.material3.TextButton(onClick = vm::clearSelection) { Text(stringResource(R.string.details_cancel), color = OrbitColors.TextDim) }
                            androidx.compose.material3.TextButton(onClick = vm::uninstallSelected, enabled = !vm.removing) {
                                Text(stringResource(R.string.select_uninstall), color = OrbitColors.Danger)
                            }
                        }
                    }
                    InstalledTab(vm.device, R.string.device_none, onApp, bottom, selected = vm.selected, onSelect = vm::toggleSelect) { vm.refresh(force = true) }
                }
                3 -> LibraryTab(vm, onApp, onSignIn, bottom)
                else -> WishlistTab(vm, onApp, bottom)
            }
        }
    }
}

/** Messages inside a pull-to-refresh area must scroll for the gesture to work. */
@Composable
private fun Scrollable(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { content() }
}

@Composable
private fun UpdatesTab(vm: MyAppsViewModel, onApp: (String) -> Unit, padding: PaddingValues) {
    val g = graph
    val states by vm.installStates.collectAsState()
    val watchUpdates by vm.watchUpdates.collectAsState()
    val metered by com.apkorbit.store.system.NetworkState.metered.collectAsState()
    // A big download about to start on mobile data: ask first (bytes to a start action).
    var largePending by remember { mutableStateOf<Pair<Long, () -> Unit>?>(null) }
    val warnMb = g.settings.largeDownloadWarnMb
    fun start(bytes: Long, action: () -> Unit) {
        if (com.apkorbit.store.ui.components.isLargeDownload(bytes, warnMb, metered)) largePending = bytes to action else action()
    }
    largePending?.let { (bytes, action) ->
        com.apkorbit.store.ui.components.LargeDownloadDialog(bytes, onContinue = action, onDismiss = { largePending = null })
    }
    // Installs the system is holding for the user's OK; labels from the update list, else the queue.
    val waitingForUser = states.filterValues { it is InstallState.WaitingForUser }.keys
    val queue by g.installs.queue.collectAsState()
    when (val s = vm.updates) {
        UiState.Loading -> Loading()
        is UiState.Error -> Scrollable { ErrorMessage(s.error, { vm.refresh(force = true) }, Modifier.fillMaxWidth().padding(top = 80.dp)) }
        is UiState.Ready -> if (s.data.isEmpty()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                waitingSection(waitingForUser, queue, emptyList(), g.installs::confirm)
                item { Message(stringResource(R.string.updates_none), Modifier.fillMaxWidth().padding(top = 60.dp)) }
                ignoredSection(vm)
            }
        } else {
            val selected = vm.selectedUpdates
            val allTicked = selected.size == s.data.size
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                waitingSection(waitingForUser, queue, s.data, g.installs::confirm)
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = { vm.setAllUpdates(!allTicked) }) {
                            Text(
                                stringResource(if (allTicked) R.string.updates_select_none else R.string.updates_select_all),
                                color = OrbitColors.Teal,
                            )
                        }
                    }
                    val totalBytes = s.data.filter { it.app.packageName in selected }.sumOf { it.downloadBytes }
                    GlowButton(
                        stringResource(R.string.updates_selected, selected.size),
                        onClick = { start(totalBytes) { vm.updateSelected() } },
                        modifier = Modifier.fillMaxWidth().padding(16.dp, 4.dp),
                        enabled = selected.isNotEmpty(),
                    )
                    if (totalBytes > 0) {
                        Text(
                            stringResource(R.string.updates_total_size, formatBytes(totalBytes)),
                            style = MaterialTheme.typography.labelMedium,
                            color = OrbitColors.TextDim,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                        )
                    }
                }
                items(s.data, key = { it.app.packageName }) { u ->
                    UpdateRow(
                        u = u,
                        checked = u.app.packageName in selected,
                        state = states[u.app.packageName] ?: InstallState.Idle,
                        onCheck = { vm.toggleUpdate(u.app.packageName) },
                        onClick = { onApp(u.app.packageName) },
                        // A prefetched update is already on disk: nothing left to download, so no warning.
                        onUpdate = { if (states[u.app.packageName] is InstallState.Ready) vm.update(u) else start(u.downloadBytes) { vm.update(u) } },
                        onConfirm = { g.installs.confirm(u.app.packageName) },
                        onIgnoreVersion = { vm.ignoreVersion(u) },
                        onIgnoreApp = { vm.ignoreApp(u) },
                        watching = u.app.packageName in watchUpdates,
                        onToggleWatch = { vm.toggleWatchUpdates(u.app.packageName) },
                    )
                }
                ignoredSection(vm)
            }
        }
    }
}

/** "N apps are waiting for your confirmation", with a way back into each system dialog. */
private fun androidx.compose.foundation.lazy.LazyListScope.waitingSection(
    packages: Set<String>,
    queue: List<com.apkorbit.store.install.QueueEntry>,
    updates: List<AppUpdate>,
    onConfirm: (String) -> Boolean,
) {
    if (packages.isEmpty()) return
    item(key = "waiting-for-user") {
        // Packages whose confirmation could not be reopened; shown until it works or they leave.
        var failed by remember { mutableStateOf(emptySet<String>()) }
        Column(Modifier.fillMaxWidth().padding(16.dp, 8.dp).glass(MaterialTheme.shapes.large).padding(14.dp)) {
            Text(stringResource(R.string.waiting_confirm_title, packages.size), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Star)
            Text(stringResource(R.string.waiting_confirm_body), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            packages.forEach { pkg ->
                val label = updates.firstOrNull { it.app.packageName == pkg }?.app?.name
                    ?: queue.firstOrNull { it.packageName == pkg }?.label ?: pkg
                Spacer(Modifier.padding(top = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    GhostButton(stringResource(R.string.waiting_confirm_action), { failed = if (onConfirm(pkg)) failed - pkg else failed + pkg })
                }
                if (pkg in failed) {
                    Text(stringResource(R.string.confirm_unavailable), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.Danger)
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.ignoredSection(vm: MyAppsViewModel) {
    if (vm.ignoredUpdates.isEmpty()) return
    item {
        Text(
            stringResource(R.string.ignored_title, vm.ignoredUpdates.size),
            style = MaterialTheme.typography.labelLarge, color = OrbitColors.TextDim,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 4.dp),
        )
    }
    items(vm.ignoredUpdates, key = { "ignored-" + it.app.packageName }) { u ->
        AppRow(
            u.app,
            onClick = {},
            subtitle = u.newVersionName,
            trailing = { androidx.compose.material3.TextButton(onClick = { vm.unignore(u) }) { Text(stringResource(R.string.ignored_restore), color = OrbitColors.Teal) } },
        )
    }
}

@Composable
private fun UpdateRow(
    u: AppUpdate,
    checked: Boolean,
    state: InstallState,
    onCheck: () -> Unit,
    onClick: () -> Unit,
    onUpdate: () -> Unit,
    onConfirm: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onIgnoreApp: () -> Unit,
    watching: Boolean = false,
    onToggleWatch: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val hasNotes = u.changes.isNotBlank()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(
                checked = checked,
                onCheckedChange = { onCheck() },
                modifier = Modifier.padding(start = 8.dp),
                colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = OrbitColors.Teal),
            )
            Box(Modifier.weight(1f)) {
                AppRow(
                    u.app,
                    onClick = onClick,
                    subtitle = "${u.newVersionName} · ${formatBytes(u.downloadBytes)}" +
                        (if (state is InstallState.Ready) " · ${stringResource(R.string.update_ready)}" else ""),
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UpdateButton(state, onConfirm) { onUpdate() }
                            UpdateMenu(onIgnoreVersion = onIgnoreVersion, onIgnoreApp = onIgnoreApp, watching = watching, onToggleWatch = onToggleWatch)
                        }
                    },
                )
            }
        }
        if (hasNotes) {
            Text(
                stringResource(if (expanded) R.string.updates_hide_changes else R.string.updates_whats_new),
                style = MaterialTheme.typography.labelLarge,
                color = OrbitColors.Teal,
                modifier = Modifier
                    .padding(start = 64.dp, bottom = 6.dp)
                    .clip(MaterialTheme.shapes.small)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            androidx.compose.animation.AnimatedVisibility(expanded) {
                Text(
                    u.changes.trim(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OrbitColors.TextDim,
                    modifier = Modifier.padding(start = 64.dp, end = 20.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateMenu(onIgnoreVersion: () -> Unit, onIgnoreApp: () -> Unit, watching: Boolean = false, onToggleWatch: () -> Unit = {}) {
    var open by androidx.compose.runtime.remember { mutableStateOf(false) }
    Box {
        androidx.compose.material3.IconButton(onClick = { open = true }) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.MoreVert, null, tint = OrbitColors.TextDim)
        }
        androidx.compose.material3.DropdownMenu(open, onDismissRequest = { open = false }, containerColor = OrbitColors.Deep) {
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.ignore_version)) },
                onClick = { open = false; onIgnoreVersion() },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.ignore_app)) },
                onClick = { open = false; onIgnoreApp() },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(if (watching) R.string.watch_updates_off else R.string.watch_updates_on)) },
                onClick = { open = false; onToggleWatch() },
            )
        }
    }
}

@Composable
private fun UpdateButton(state: InstallState, onConfirm: () -> Unit, onUpdate: () -> Unit) {
    when (state) {
        InstallState.Resolving, InstallState.Installing, InstallState.Queued -> OrbitProgressRing(null)
        InstallState.WaitingForUser -> GhostButton(stringResource(R.string.waiting_confirm_action), onConfirm)
        InstallState.Ready -> GlowButton(stringResource(R.string.ready_install), onUpdate)
        is InstallState.Paused -> OrbitProgressRing(state.progress)
        is InstallState.NeedsApproval -> Text("!", color = OrbitColors.Star, style = MaterialTheme.typography.titleLarge)
        is InstallState.Downloading -> OrbitProgressRing(state.progress)
        InstallState.Installed -> Text("✓", color = OrbitColors.Teal, style = MaterialTheme.typography.titleMedium)
        else -> GhostButton(stringResource(R.string.details_update), onUpdate)
    }
}

@Composable
private fun InstalledTab(
    state: UiState<List<Listed>>,
    empty: Int,
    onApp: (String) -> Unit,
    padding: PaddingValues,
    selected: Set<String>? = null,
    onSelect: ((String) -> Unit)? = null,
    onRetry: () -> Unit,
) {
    when (state) {
        UiState.Loading -> Loading()
        is UiState.Error -> Scrollable { ErrorMessage(state.error, onRetry, Modifier.fillMaxWidth().padding(top = 80.dp)) }
        is UiState.Ready -> if (state.data.isEmpty()) {
            Scrollable { Message(stringResource(empty), Modifier.fillMaxWidth().padding(top = 80.dp)) }
        } else Column(Modifier.fillMaxSize()) {
            val g = graph
            var query by remember { mutableStateOf("") }
            // The sort order is remembered across sessions.
            var asc by remember { mutableStateOf(g.settings.myAppsSortAsc) }
            fun nameOf(it: Listed) = it.second?.name ?: it.first.label
            val shown = remember(state.data, query, asc) {
                state.data.filter { query.isBlank() || nameOf(it).contains(query, true) || it.first.packageName.contains(query, true) }
                    .sortedBy { nameOf(it).lowercase() }
                    .let { if (asc) it else it.asReversed() }
            }
            // Search and A–Z / Z–A sort for the list.
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.my_apps_search_hint)) },
                    leadingIcon = { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = com.apkorbit.store.ui.theme.Glass.FieldFocused,
                        unfocusedContainerColor = com.apkorbit.store.ui.theme.Glass.Field,
                        focusedBorderColor = OrbitColors.Teal,
                        unfocusedBorderColor = OrbitColors.Stroke,
                    ),
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.IconButton(onClick = { asc = !asc; g.settings.myAppsSortAsc = asc }) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.SwapVert, stringResource(if (asc) R.string.sort_az else R.string.sort_za), tint = OrbitColors.Teal)
                }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = padding) {
                items(shown, key = { it.first.packageName }) { (local, play) ->
                    val selecting = !selected.isNullOrEmpty()
                    val isSelected = selected?.contains(local.packageName) == true
                    // Long-press starts selecting; then taps toggle.
                    Box {
                        AppRow(
                            play?.copy(name = local.label)
                                ?: AppSummary(local.packageName, local.label, local.packageName, "", 0f, true, ""),
                            onClick = { if (selecting && onSelect != null) onSelect(local.packageName) else onApp(local.packageName) },
                            subtitle = local.versionName.ifBlank { local.packageName },
                            onLongClick = onSelect?.let { select -> { select(local.packageName) } },
                            trailing = {
                                if (selecting) {
                                    androidx.compose.material3.Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { onSelect?.invoke(local.packageName) },
                                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = OrbitColors.Teal),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryTab(vm: MyAppsViewModel, onApp: (String) -> Unit, onSignIn: () -> Unit, padding: PaddingValues) {
    when (val s = vm.library) {
        UiState.Loading -> Loading()
        is UiState.Error -> Scrollable {
            if (s.error is StoreError.NeedsAccount) {
                Message(stringResource(R.string.library_needs_account), Modifier.fillMaxWidth().padding(top = 80.dp)) {
                    GlowButton(stringResource(R.string.sign_in), onSignIn)
                }
            } else {
                ErrorMessage(s.error, vm::refreshLibrary, Modifier.fillMaxWidth().padding(top = 80.dp))
            }
        }
        is UiState.Ready -> if (s.data.isEmpty()) {
            Scrollable { Message(stringResource(R.string.library_none), Modifier.fillMaxWidth().padding(top = 80.dp)) }
        } else {
            val cols = com.apkorbit.store.ui.components.appRowColumns()
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                adaptiveItems(s.data, cols, key = { it.packageName }) { _, app -> AppRow(app, onClick = { onApp(app.packageName) }) }
            }
        }
    }
}

@Composable
private fun WishlistTab(vm: MyAppsViewModel, onApp: (String) -> Unit, padding: PaddingValues) {
    val apps by vm.wishlist.collectAsState()
    when (val s = vm.wishlistState) {
        UiState.Loading -> if (apps.isEmpty()) Loading() else WishlistList(apps, onApp, padding)
        is UiState.Error -> Scrollable { ErrorMessage(s.error, vm::refreshWishlist, Modifier.fillMaxWidth().padding(top = 80.dp)) }
        is UiState.Ready -> if (apps.isEmpty()) {
            Scrollable { Message(stringResource(R.string.wishlist_none), Modifier.fillMaxWidth().padding(top = 80.dp)) }
        } else {
            WishlistList(apps, onApp, padding)
        }
    }
}

@Composable
private fun WishlistList(apps: List<AppSummary>, onApp: (String) -> Unit, padding: PaddingValues) {
    val cols = com.apkorbit.store.ui.components.appRowColumns()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item {
            Text(stringResource(R.string.wishlist_hint), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
        }
        adaptiveItems(apps, cols, key = { it.packageName }) { _, app -> AppRow(app, onClick = { onApp(app.packageName) }) }
    }
}

/** A round glass button in the header, with an optional count badge. */
@Composable
private fun HeaderButton(icon: androidx.compose.ui.graphics.vector.ImageVector, badge: Int?, onClick: () -> Unit) {
    Box(Modifier.padding(4.dp)) {
        Box(
            Modifier.size(42.dp).glass(androidx.compose.foundation.shape.CircleShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { androidx.compose.material3.Icon(icon, null, tint = OrbitColors.Text) }
        if (badge != null) {
            Text(
                "$badge", style = MaterialTheme.typography.labelMedium, color = OrbitColors.OnAccent,
                modifier = Modifier.align(Alignment.TopEnd).clip(androidx.compose.foundation.shape.CircleShape)
                    .background(OrbitColors.Accent).padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}
