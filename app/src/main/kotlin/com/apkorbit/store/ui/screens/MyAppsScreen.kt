package com.apkorbit.store.ui.screens

import androidx.compose.foundation.layout.Box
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

class MyAppsViewModel(private val app: AppGraph) : ViewModel() {
    var updates by mutableStateOf<UiState<List<AppUpdate>>>(UiState.Loading)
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
            updates = load {
                app.store.checkUpdates(apps.map { com.apkorbit.store.data.play.InstalledPackage(it.packageName, it.versionCode) })
                    .sortedBy { it.app.name.lowercase() }
            }
            refreshing = false
        }
    }

    fun refreshLibrary() {
        library = UiState.Loading
        viewModelScope.launch { library = load { app.store.library() } }
    }

    fun update(u: AppUpdate) = app.installs.install(u.app.packageName, u.newVersionCode, u.offerType, u.app.name)

    fun updateAll() = (updates as? UiState.Ready)?.data?.forEach(::update)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyAppsScreen(onApp: (String) -> Unit, onSignIn: () -> Unit, contentPadding: PaddingValues, startTab: Int = 0) {
    val g = graph
    val vm = viewModel { MyAppsViewModel(g) }
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    val active by g.accounts.active.collectAsState()
    val changes by vm.packageChanges.collectAsState()

    LaunchedEffect(active?.email) { vm.refreshLibrary() }
    LaunchedEffect(changes) { vm.refresh(force = true) }        // an app was installed/updated/removed
    LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } } // back from elsewhere

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(stringResource(R.string.my_apps_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(20.dp, 16.dp))
        val updatesCount = (vm.updates as? UiState.Ready)?.data?.size ?: 0
        val titles = listOf(
            stringResource(R.string.tab_updates) + if (updatesCount > 0) " ($updatesCount)" else "",
            stringResource(R.string.tab_installed),
            stringResource(R.string.tab_device),
            stringResource(R.string.tab_library),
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
            onRefresh = { if (tab == 3) vm.refreshLibrary() else vm.refresh(force = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            when (tab) {
                0 -> UpdatesTab(vm, onApp, bottom)
                1 -> InstalledTab(vm.store, R.string.installed_none, onApp, bottom) { vm.refresh(force = true) }
                2 -> InstalledTab(vm.device, R.string.device_none, onApp, bottom) { vm.refresh(force = true) }
                else -> LibraryTab(vm, onApp, onSignIn, bottom)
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
    val states by vm.installStates.collectAsState()
    when (val s = vm.updates) {
        UiState.Loading -> Loading()
        is UiState.Error -> Scrollable { ErrorMessage(s.error, { vm.refresh(force = true) }, Modifier.fillMaxWidth().padding(top = 80.dp)) }
        is UiState.Ready -> if (s.data.isEmpty()) {
            Scrollable { Message(stringResource(R.string.updates_none), Modifier.fillMaxWidth().padding(top = 80.dp)) }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item {
                    GlowButton(stringResource(R.string.updates_all, s.data.size), vm::updateAll, Modifier.fillMaxWidth().padding(16.dp, 8.dp))
                }
                items(s.data, key = { it.app.packageName }) { u ->
                    AppRow(
                        u.app,
                        onClick = { onApp(u.app.packageName) },
                        subtitle = "${u.newVersionName} · ${formatBytes(u.downloadBytes)}",
                        trailing = { UpdateButton(states[u.app.packageName] ?: InstallState.Idle) { vm.update(u) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateButton(state: InstallState, onUpdate: () -> Unit) {
    when (state) {
        InstallState.Resolving, InstallState.Installing -> OrbitProgressRing(null)
        is InstallState.Downloading -> OrbitProgressRing(state.progress)
        InstallState.Installed -> Text("✓", color = OrbitColors.Teal, style = MaterialTheme.typography.titleMedium)
        else -> GhostButton(stringResource(R.string.details_update), onUpdate)
    }
}

@Composable
private fun InstalledTab(state: UiState<List<Listed>>, empty: Int, onApp: (String) -> Unit, padding: PaddingValues, onRetry: () -> Unit) {
    when (state) {
        UiState.Loading -> Loading()
        is UiState.Error -> Scrollable { ErrorMessage(state.error, onRetry, Modifier.fillMaxWidth().padding(top = 80.dp)) }
        is UiState.Ready -> if (state.data.isEmpty()) {
            Scrollable { Message(stringResource(empty), Modifier.fillMaxWidth().padding(top = 80.dp)) }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(state.data, key = { it.first.packageName }) { (local, play) ->
                    AppRow(
                        play?.copy(name = local.label)
                            ?: AppSummary(local.packageName, local.label, local.packageName, "", 0f, true, ""),
                        onClick = { onApp(local.packageName) },
                        subtitle = local.versionName.ifBlank { local.packageName },
                        trailing = {},
                    )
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
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(s.data, key = { it.packageName }) { app -> AppRow(app, onClick = { onApp(app.packageName) }) }
            }
        }
    }
}
