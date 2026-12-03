package com.apkorbit.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.data.play.AppSection
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.CategoryInfo
import com.apkorbit.store.data.play.ChartKind
import com.apkorbit.store.ui.UiState
import com.apkorbit.store.ui.components.AppRow
import com.apkorbit.store.ui.components.adaptiveItems
import com.apkorbit.store.ui.components.ErrorMessage
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.SectionRow
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import coil3.compose.AsyncImage
import com.aurora.gplayapi.model.ContentType
import kotlinx.coroutines.launch

/** What Discover shows under the type chips. */
enum class DiscoverMode { FOR_YOU, TRENDING, TOP_FREE, TOP_PAID, TOP_GROSSING, CATEGORIES }

class DiscoverViewModel(private val app: AppGraph) : ViewModel() {
    var type by mutableStateOf(ContentType.APPLICATION)
        private set
    var mode by mutableStateOf(DiscoverMode.FOR_YOU)
        private set
    var sections by mutableStateOf<UiState<List<AppSection>>>(UiState.Loading)
        private set
    var chart by mutableStateOf<UiState<List<AppSummary>>>(UiState.Loading)
        private set
    var categories by mutableStateOf<UiState<List<CategoryInfo>>>(UiState.Loading)
        private set
    /** "Because you installed X": apps similar to a few of yours. */
    var forYou by mutableStateOf<List<Pair<String, AppSection>>>(emptyList())
        private set
    /** "New this week", per content type. */
    var fresh by mutableStateOf<Map<ContentType, com.apkorbit.store.data.play.FreshApps>>(emptyMap())
        private set

    private fun loadFresh(t: ContentType, force: Boolean = false) {
        if (!force && t in fresh) return
        viewModelScope.launch {
            runCatching { app.store.fresh(t) }.getOrNull()?.let { fresh = fresh + (t to it) }
        }
    }

    init {
        viewModelScope.launch {
            val mine = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                app.installedApps.storeApps().ifEmpty { app.installedApps.deviceApps() }
            }.shuffled().take(3)
            forYou = mine.mapNotNull { local ->
                runCatching { app.store.related(local.packageName).firstOrNull() }.getOrNull()
                    ?.let { section -> local.label to section.copy(apps = section.apps.filter { it.packageName != local.packageName }.take(15)) }
                    ?.takeIf { it.second.apps.isNotEmpty() }
            }
        }
    }

    private val cache = mutableMapOf<String, Any>()

    init { refresh() }

    fun select(newType: ContentType) { type = newType; refresh() }
    fun select(newMode: DiscoverMode) { mode = newMode; refresh() }

    @Suppress("UNCHECKED_CAST")
    fun refresh(force: Boolean = false) {
        val key = "$type/$mode"
        val t = type
        val m = mode
        if (force) cache.remove(key)
        when (m) {
            DiscoverMode.FOR_YOU -> {
                loadFresh(t, force)
                (cache[key] as? List<AppSection>)?.let { sections = UiState.Ready(it); return }
                sections = UiState.Loading
                viewModelScope.launch {
                    val r = load { app.store.home(t) }
                    if (r is UiState.Ready) cache[key] = r.data
                    if (key == "$type/$mode") sections = r
                }
            }
            DiscoverMode.CATEGORIES -> {
                (cache[key] as? List<CategoryInfo>)?.let { categories = UiState.Ready(it); return }
                categories = UiState.Loading
                viewModelScope.launch {
                    val r = load { app.store.categories(t) }
                    if (r is UiState.Ready) cache[key] = r.data
                    if (key == "$type/$mode") categories = r
                }
            }
            else -> {
                (cache[key] as? List<AppSummary>)?.let { chart = UiState.Ready(it); return }
                chart = UiState.Loading
                val kind = when (m) {
                    DiscoverMode.TRENDING -> ChartKind.TRENDING
                    DiscoverMode.TOP_PAID -> ChartKind.TOP_PAID
                    DiscoverMode.TOP_GROSSING -> ChartKind.TOP_GROSSING
                    else -> ChartKind.TOP_FREE
                }
                viewModelScope.launch {
                    val r = load { app.store.chart(t, kind) }
                    if (r is UiState.Ready) cache[key] = r.data
                    if (key == "$type/$mode") chart = r
                }
            }
        }
    }
}

@Composable
fun DiscoverScreen(
    onApp: (String) -> Unit,
    contentPadding: PaddingValues,
    onCategory: (String, String) -> Unit = { _, _ -> },
    onDeveloper: (String, String) -> Unit = { _, _ -> },
) {
    val g = graph
    val vm = viewModel { DiscoverViewModel(g) }
    val modes = listOf(
        DiscoverMode.FOR_YOU to R.string.discover_for_you,
        DiscoverMode.TRENDING to R.string.discover_trending,
        DiscoverMode.TOP_FREE to R.string.discover_top_free,
        DiscoverMode.TOP_PAID to R.string.discover_top_paid,
        DiscoverMode.TOP_GROSSING to R.string.discover_top_grossing,
        DiscoverMode.CATEGORIES to R.string.discover_categories,
    )
    val following by g.local.following.collectAsState()
    // Wider panes (tablets, unfolded phones) fit more categories and two app rows side by side.
    val layout = com.apkorbit.store.ui.LocalOrbitLayout.current
    val categoryCols = layout.columns(minItemDp = 170, min = 2, max = 5)
    val rowCols = com.apkorbit.store.ui.components.appRowColumns()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
        item {
            Text(
                stringResource(R.string.discover_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp),
            )
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(stringResource(R.string.discover_apps), vm.type == ContentType.APPLICATION) { vm.select(ContentType.APPLICATION) }
                FilterChip(stringResource(R.string.discover_games), vm.type == ContentType.GAME) { vm.select(ContentType.GAME) }
                FilterChip(stringResource(R.string.discover_family), vm.type == ContentType.FAMILY) { vm.select(ContentType.FAMILY) }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(modes, key = { it.first }) { (m, label) -> ModeChip(stringResource(label), vm.mode == m) { vm.select(m) } }
            }
        }
        when (vm.mode) {
            DiscoverMode.FOR_YOU -> when (val s = vm.sections) {
                UiState.Loading -> item { Loading(Modifier.fillMaxWidth().height(320.dp)) }
                is UiState.Error -> item { ErrorMessage(s.error, { vm.refresh(true) }, Modifier.fillMaxWidth().height(360.dp)) }
                is UiState.Ready -> {
                    vm.fresh[vm.type]?.takeIf { it.apps.isNotEmpty() }?.let { f ->
                        item(key = "fresh") {
                            val title = stringResource(if (f.days <= 7) R.string.discover_new_week else R.string.discover_new_month)
                            SectionRow(AppSection("fresh", title, f.apps)) { onApp(it.packageName) }
                        }
                    }
                    if (following.isNotEmpty()) item(key = "following") { FollowingRow(following, onDeveloper) }
                    if (vm.type == ContentType.APPLICATION) {
                        items(vm.forYou, key = { "because-" + it.first }) { (name, section) ->
                            SectionRow(section.copy(title = stringResource(R.string.discover_because, name))) { onApp(it.packageName) }
                        }
                    }
                    items(s.data, key = { it.id + it.title }) { section -> SectionRow(section) { onApp(it.packageName) } }
                }
            }
            DiscoverMode.CATEGORIES -> when (val s = vm.categories) {
                UiState.Loading -> item { Loading(Modifier.fillMaxWidth().height(320.dp)) }
                is UiState.Error -> item { ErrorMessage(s.error, { vm.refresh(true) }, Modifier.fillMaxWidth().height(360.dp)) }
                is UiState.Ready -> items(s.data.chunked(categoryCols), key = { it.first().browseUrl }) { row ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { c -> CategoryTile(c, Modifier.weight(1f)) { onCategory(c.browseUrl, c.title) } }
                        repeat(categoryCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            else -> when (val s = vm.chart) {
                UiState.Loading -> item { Loading(Modifier.fillMaxWidth().height(320.dp)) }
                is UiState.Error -> item { ErrorMessage(s.error, { vm.refresh(true) }, Modifier.fillMaxWidth().height(360.dp)) }
                is UiState.Ready -> adaptiveItems(s.data, rowCols, key = { it.packageName }) { i, app ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            "${i + 1}",
                            style = MaterialTheme.typography.titleMedium.copy(brush = if (i < 3) OrbitColors.Accent else null),
                            fontWeight = FontWeight.Bold,
                            color = if (i < 3) androidx.compose.ui.graphics.Color.Unspecified else OrbitColors.TextDim,
                            modifier = Modifier.width(28.dp),
                        )
                        Box(Modifier.weight(1f)) { AppRow(app, onClick = { onApp(app.packageName) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) OrbitColors.Teal else OrbitColors.TextDim,
        modifier = Modifier.clip(CircleShape)
            .then(if (selected) Modifier.glass(CircleShape, strong = true) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun CategoryTile(c: CategoryInfo, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(64.dp).glass(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (c.imageUrl.isNotBlank()) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
                AsyncImage(c.imageUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(c.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}


/** Developers the user follows, as a row of chips that open their pages. */
@Composable
private fun FollowingRow(list: List<com.apkorbit.store.data.local.FollowedDeveloper>, onDeveloper: (String, String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(stringResource(R.string.follow_section), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { dev ->
                Row(
                    Modifier.glass(androidx.compose.foundation.shape.CircleShape)
                        .clickable { onDeveloper(dev.id, dev.name) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (dev.imageUrl.isNotBlank()) {
                        com.apkorbit.store.ui.components.AppIcon(dev.imageUrl, 24.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(dev.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}
