package com.apkorbit.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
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
import com.apkorbit.store.ui.theme.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MyAppsViewModel(private val app: AppGraph) : ViewModel() {
    var updates by mutableStateOf<UiState<List<AppUpdate>>>(UiState.Loading)
        private set
    /** Apps installed through APKOrbit, with their Play name and icon when available. */
    var installed by mutableStateOf<UiState<List<Pair<InstalledApps.LocalApp, AppSummary?>>>>(UiState.Loading)
        private set
    var library by mutableStateOf<UiState<List<AppSummary>>>(UiState.Loading)
        private set

    val installStates = app.installs.states

    // The library loads from the screen, keyed on the active account.
    init {
        refreshInstalled()
        refreshUpdates()
    }

    fun refreshInstalled() {
        viewModelScope.launch {
            installed = load {
                val local = withContext(Dispatchers.IO) { app.installedApps.list() }
                val play = runCatching { app.store.summaries(local.map { it.packageName }) }.getOrDefault(emptyMap())
                local.map { it to play[it.packageName] }
            }
        }
    }

    fun refreshUpdates() {
        updates = UiState.Loading
        viewModelScope.launch {
            updates = load {
                val local = withContext(Dispatchers.IO) { app.installedApps.forUpdateCheck() }
                app.store.checkUpdates(local).sortedBy { it.app.name.lowercase() }
            }
        }
    }

    fun refreshLibrary() {
        library = UiState.Loading
        viewModelScope.launch { library = load { app.store.library() } }
    }

    fun update(u: AppUpdate) = app.installs.install(u.app.packageName, u.newVersionCode, u.offerType)

    fun updateAll() = (updates as? UiState.Ready)?.data?.forEach(::update)
}

@Composable
fun MyAppsScreen(onApp: (String) -> Unit, onSignIn: () -> Unit, contentPadding: PaddingValues) {
    val g = graph
    val vm = viewModel { MyAppsViewModel(g) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val active by g.accounts.active.collectAsState()
    LaunchedEffect(active?.email) { vm.refreshLibrary() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(stringResource(R.string.my_apps_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(20.dp, 16.dp))
        val titles = listOf(R.string.tab_updates, R.string.tab_installed, R.string.tab_library)
        PrimaryTabRow(
            selectedTabIndex = tab,
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = OrbitColors.Text,
        ) {
            titles.forEachIndexed { i, title ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(title)) })
            }
        }
        val bottom = PaddingValues(top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp)
        when (tab) {
            0 -> UpdatesTab(vm, onApp, bottom)
            1 -> InstalledTab(vm, onApp, bottom)
            else -> LibraryTab(vm, onApp, onSignIn, bottom)
        }
    }
}

@Composable
private fun UpdatesTab(vm: MyAppsViewModel, onApp: (String) -> Unit, padding: PaddingValues) {
    val states by vm.installStates.collectAsState()
    when (val s = vm.updates) {
        UiState.Loading -> Loading()
        is UiState.Error -> ErrorMessage(s.error, vm::refreshUpdates)
        is UiState.Ready -> if (s.data.isEmpty()) {
            Message(stringResource(R.string.updates_none))
        } else {
            LazyColumn(contentPadding = padding) {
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
private fun InstalledTab(vm: MyAppsViewModel, onApp: (String) -> Unit, padding: PaddingValues) {
    when (val s = vm.installed) {
        UiState.Loading -> Loading()
        is UiState.Error -> ErrorMessage(s.error, vm::refreshInstalled)
        is UiState.Ready -> if (s.data.isEmpty()) {
            Message(stringResource(R.string.installed_none))
        } else {
            LazyColumn(contentPadding = padding) {
                items(s.data, key = { it.first.packageName }) { (local, play) ->
                    AppRow(
                        play?.copy(name = local.label) ?: AppSummary(local.packageName, local.label, local.packageName, "", 0f, true, ""),
                        onClick = { onApp(local.packageName) },
                        subtitle = local.versionName,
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
        is UiState.Error -> if (s.error is StoreError.NeedsAccount) {
            Message(stringResource(R.string.library_needs_account)) { GlowButton(stringResource(R.string.sign_in), onSignIn) }
        } else {
            ErrorMessage(s.error, vm::refreshLibrary)
        }
        is UiState.Ready -> if (s.data.isEmpty()) {
            Message(stringResource(R.string.library_none))
        } else {
            LazyColumn(contentPadding = padding) {
                items(s.data, key = { it.packageName }) { app -> AppRow(app, onClick = { onApp(app.packageName) }) }
            }
        }
    }
}
