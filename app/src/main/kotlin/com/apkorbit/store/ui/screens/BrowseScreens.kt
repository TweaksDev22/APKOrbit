package com.apkorbit.store.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.data.local.HistoryEntry
import com.apkorbit.store.data.play.AppSection
import com.apkorbit.store.data.play.DeveloperPage
import com.apkorbit.store.data.play.ReviewFilter
import com.apkorbit.store.data.play.UserReview
import com.apkorbit.store.ui.UiState
import com.apkorbit.store.ui.components.AppIcon
import com.apkorbit.store.ui.components.ErrorMessage
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.Message
import com.apkorbit.store.ui.components.SectionRow
import com.apkorbit.store.ui.components.formatBytes
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.Glass
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import coil3.compose.AsyncImage
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Shared pieces

@Composable
fun BackBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
fun Stars(rating: Int, size: Int = 14, onPick: ((Int) -> Unit)? = null) {
    Row {
        (1..5).forEach { i ->
            Icon(
                if (i <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder, null,
                tint = if (i <= rating) OrbitColors.Star else OrbitColors.TextDim,
                modifier = Modifier.size(size.dp).then(if (onPick != null) Modifier.clip(CircleShape).clickable { onPick(i) } else Modifier),
            )
        }
    }
}

/** 5-to-1 star bars, like Play's rating summary. */
@Composable
fun RatingBars(average: Float, count: Long, stars: List<Long>) {
    if (stars.isEmpty()) return
    val total = stars.sum().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(90.dp)) {
            Text(String.format(java.util.Locale.US, "%.1f", average), style = MaterialTheme.typography.headlineMedium)
            Stars(average.toInt())
            Text("\u2066$count\u2069", style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            stars.forEachIndexed { i, n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${5 - i}", style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim, modifier = Modifier.width(14.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(OrbitColors.Stroke)) {
                        Box(Modifier.fillMaxWidth(n.toFloat() / total).height(8.dp).clip(CircleShape).background(OrbitColors.Accent))
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewCard(review: UserReview, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().glass(MaterialTheme.shapes.medium).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(OrbitColors.Accent), contentAlignment = Alignment.Center) {
                Text(review.author.take(1).uppercase(), color = OrbitColors.OnAccent)
                if (review.avatarUrl.isNotBlank()) {
                    AsyncImage(review.avatarUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(34.dp).clip(CircleShape))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(review.author, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Stars(review.rating, 12)
                    if (review.timeMillis > 0) {
                        Text(
                            "  " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(review.timeMillis)),
                            style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim,
                        )
                    }
                }
            }
        }
        if (review.title.isNotBlank()) Text(review.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (review.comment.isNotBlank()) Text(review.comment, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        if (review.reply.isNotBlank()) {
            Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(MaterialTheme.shapes.small).background(Glass.Field).padding(10.dp)) {
                Text(stringResource(R.string.reviews_developer_reply), style = MaterialTheme.typography.labelMedium, color = OrbitColors.Teal)
                Text(review.reply, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
            }
        }
    }
}

/** The "write a review" card: stars, an optional title and the text. */
@Composable
fun WriteReview(existing: UserReview?, busy: Boolean, onSubmit: (Int, String, String) -> Unit, onDelete: (() -> Unit)?) {
    var rating by remember(existing) { mutableIntStateOf(existing?.rating ?: 0) }
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var text by remember(existing) { mutableStateOf(existing?.comment.orEmpty()) }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Glass.FieldFocused, unfocusedContainerColor = Glass.Field,
        focusedBorderColor = OrbitColors.Teal, unfocusedBorderColor = OrbitColors.Stroke,
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).glass(MaterialTheme.shapes.large).padding(16.dp)) {
        Text(stringResource(if (existing != null) R.string.reviews_yours else R.string.reviews_write), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Stars(rating, 34) { rating = it }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(title, { title = it }, placeholder = { Text(stringResource(R.string.reviews_title_hint)) }, singleLine = true, colors = colors, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(text, { text = it }, placeholder = { Text(stringResource(R.string.reviews_text_hint)) }, minLines = 3, colors = colors, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        if (busy) {
            Loading(Modifier.fillMaxWidth().height(48.dp))
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onDelete != null) com.apkorbit.store.ui.components.GhostButton(stringResource(R.string.reviews_delete), onDelete, Modifier.weight(1f))
                GlowButton(stringResource(R.string.reviews_post), { onSubmit(rating, title, text) }, Modifier.weight(1f), enabled = rating > 0)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// All reviews

class ReviewsViewModel(private val app: AppGraph, val packageName: String) : ViewModel() {
    var filter by mutableStateOf(ReviewFilter.ALL)
        private set
    var state by mutableStateOf<UiState<List<UserReview>>>(UiState.Loading)
        private set
    var mine by mutableStateOf<UserReview?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    private var next: String? = null
    val hasMore get() = next != null

    init {
        load()
        viewModelScope.launch { mine = runCatching { app.store.myReview(packageName) }.getOrNull() }
    }

    fun select(f: ReviewFilter) { filter = f; load() }

    fun load() {
        state = UiState.Loading
        viewModelScope.launch {
            state = load { app.store.reviews(packageName, filter).also { next = it.next }.reviews }
        }
    }

    fun more() {
        val cursor = next ?: return
        val current = (state as? UiState.Ready)?.data ?: return
        loadingMore = true
        viewModelScope.launch {
            runCatching { app.store.moreReviews(cursor) }.onSuccess { page ->
                next = page.next
                state = UiState.Ready((current + page.reviews).distinctBy { it.id })
            }
            loadingMore = false
        }
    }

    fun submit(rating: Int, title: String, comment: String) {
        busy = true
        viewModelScope.launch {
            runCatching { app.store.writeReview(packageName, rating, title, comment) }.onSuccess { mine = it }
            busy = false
        }
    }

    fun delete() {
        busy = true
        viewModelScope.launch {
            runCatching { app.store.deleteReview(packageName) }.onSuccess { mine = null }
            busy = false
        }
    }
}

@Composable
fun ReviewsScreen(packageName: String, onBack: () -> Unit) {
    val g = graph
    val vm = viewModel(key = "reviews-$packageName") { ReviewsViewModel(g, packageName) }
    Column(Modifier.fillMaxSize()) {
        BackBar(stringResource(R.string.reviews_title), onBack)
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
            item { WriteReview(vm.mine, vm.busy, vm::submit, vm.mine?.let { { vm.delete() } }) }
            item {
                val names = mapOf(
                    ReviewFilter.ALL to R.string.reviews_all, ReviewFilter.NEWEST to R.string.reviews_newest,
                    ReviewFilter.POSITIVE to R.string.reviews_positive, ReviewFilter.CRITICAL to R.string.reviews_critical,
                )
                LazyRow(contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReviewFilter.entries, key = { it.name }) { f -> FilterChip(stringResource(names.getValue(f)), f == vm.filter) { vm.select(f) } }
                }
            }
            when (val s = vm.state) {
                UiState.Loading -> item { Loading(Modifier.fillMaxWidth().height(200.dp)) }
                is UiState.Error -> item { ErrorMessage(s.error, vm::load, Modifier.fillMaxWidth().height(300.dp)) }
                is UiState.Ready -> {
                    if (s.data.isEmpty()) item { Message(stringResource(R.string.reviews_none), Modifier.fillMaxWidth().height(260.dp)) }
                    items(s.data, key = { it.id }) { ReviewCard(it, Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) }
                    if (vm.hasMore) item {
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            if (vm.loadingMore) Loading(Modifier) else TextButton(onClick = vm::more) { Text(stringResource(R.string.load_more), color = OrbitColors.Teal) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) OrbitColors.OnAccent else OrbitColors.Text,
        modifier = Modifier.clip(CircleShape)
            .then(if (selected) Modifier.background(OrbitColors.Accent) else Modifier.glass(CircleShape))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

// ---------------------------------------------------------------------------------------------
// A category, a developer: both are lists of sections

class SectionsViewModel(private val fetch: suspend () -> List<AppSection>) : ViewModel() {
    var state by mutableStateOf<UiState<List<AppSection>>>(UiState.Loading)
        private set
    init { refresh() }
    fun refresh() {
        state = UiState.Loading
        viewModelScope.launch { state = load { fetch() } }
    }
}

@Composable
fun CategoryScreen(browseUrl: String, title: String, onApp: (String) -> Unit, onBack: () -> Unit) {
    val g = graph
    val vm = viewModel(key = "category-$browseUrl") { SectionsViewModel { g.store.category(browseUrl) } }
    Column(Modifier.fillMaxSize()) {
        BackBar(title, onBack)
        Sections(vm.state, vm::refresh, onApp)
    }
}

@Composable
private fun Sections(state: UiState<List<AppSection>>, onRetry: () -> Unit, onApp: (String) -> Unit, header: (@Composable () -> Unit)? = null) {
    when (state) {
        UiState.Loading -> Loading()
        is UiState.Error -> ErrorMessage(state.error, onRetry)
        is UiState.Ready -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
            if (header != null) item { header() }
            items(state.data, key = { it.id + it.title }) { SectionRow(it) { app -> onApp(app.packageName) } }
        }
    }
}

class DeveloperViewModel(private val app: AppGraph, private val id: String) : ViewModel() {
    var state by mutableStateOf<UiState<DeveloperPage>>(UiState.Loading)
        private set
    init { refresh() }
    fun refresh() {
        state = UiState.Loading
        viewModelScope.launch { state = load { app.store.developer(id) } }
    }
}

@Composable
fun DeveloperScreen(developerId: String, name: String, onApp: (String) -> Unit, onBack: () -> Unit) {
    val g = graph
    val vm = viewModel(key = "dev-$developerId") { DeveloperViewModel(g, developerId) }
    Column(Modifier.fillMaxSize()) {
        BackBar(name, onBack)
        when (val s = vm.state) {
            UiState.Loading -> Loading()
            is UiState.Error -> ErrorMessage(s.error, vm::refresh)
            is UiState.Ready -> Sections(UiState.Ready(s.data.sections), vm::refresh, onApp) {
                Column(Modifier.fillMaxWidth().padding(16.dp).glass(MaterialTheme.shapes.large)) {
                    if (s.data.coverUrl.isNotBlank()) {
                        AsyncImage(s.data.coverUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(120.dp))
                    }
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (s.data.imageUrl.isNotBlank()) AppIcon(s.data.imageUrl, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(s.data.name.ifBlank { name }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    }
                    val following by g.local.following.collectAsState()
                    val followed = following.any { it.id == developerId }
                    val devName = s.data.name.ifBlank { name }
                    val toggle = {
                        if (followed) g.local.unfollow(developerId)
                        else g.local.follow(
                            com.apkorbit.store.data.local.FollowedDeveloper(
                                developerId, devName, s.data.imageUrl,
                                s.data.sections.flatMap { sec -> sec.apps.map { it.packageName } }.toSet(),
                            ),
                        )
                    }
                    val label = stringResource(if (followed) R.string.follow_following else R.string.follow_follow)
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        if (followed) com.apkorbit.store.ui.components.GhostButton(label, toggle)
                        else com.apkorbit.store.ui.components.GlowButton(label, toggle)
                    }
                    if (followed) {
                        Text(stringResource(R.string.follow_hint), style = MaterialTheme.typography.bodySmall, color = OrbitColors.TextDim,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                    }
                    if (s.data.description.isNotBlank()) {
                        Text(s.data.description, style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim, maxLines = 5,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Download history

@Composable
fun HistoryScreen(onApp: (String) -> Unit, onBack: () -> Unit) {
    val g = graph
    val entries by g.local.history.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { BackBar(stringResource(R.string.history_title), onBack) }
            if (entries.isNotEmpty()) {
                TextButton(onClick = g.local::clearHistory, modifier = Modifier.statusBarsPadding()) {
                    Text(stringResource(R.string.history_clear), color = OrbitColors.Danger)
                }
            }
        }
        if (entries.isEmpty()) {
            Message(stringResource(R.string.history_none))
            return
        }
        val total = entries.filter { it.success }.sumOf { it.sizeBytes }
        val month = remember(entries) { MonthStats.of(entries) }
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
            item {
                Column(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 8.dp).glass(MaterialTheme.shapes.large).padding(16.dp)) {
                    Text(stringResource(R.string.stats_title), style = MaterialTheme.typography.titleMedium, color = OrbitColors.Teal)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        listOf(
                            pluralStringResource(R.plurals.stats_updates, month.updates, month.updates),
                            pluralStringResource(R.plurals.stats_installs, month.installs, month.installs),
                            stringResource(R.string.stats_downloaded, formatBytes(month.downloadedBytes)),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim,
                    )
                    if (month.savedBytes > 0) {
                        Text(stringResource(R.string.stats_saved, formatBytes(month.savedBytes)), style = MaterialTheme.typography.bodyMedium, color = OrbitColors.TextDim)
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 16.dp).glass(MaterialTheme.shapes.large).padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat(entries.count { it.success && it.kind == HistoryEntry.Kind.INSTALL }.toString(), stringResource(R.string.history_installs))
                    Stat(entries.count { it.success && it.kind == HistoryEntry.Kind.UPDATE }.toString(), stringResource(R.string.history_updates))
                    Stat(formatBytes(total), stringResource(R.string.history_downloaded))
                }
            }
            items(entries, key = { it.packageName + it.timeMillis }) { e -> HistoryRow(e) { onApp(e.packageName) } }
        }
    }
}

/** What happened this calendar month, from the successful history lines. */
data class MonthStats(val updates: Int, val installs: Int, val downloadedBytes: Long, val savedBytes: Long) {
    companion object {
        fun of(entries: List<HistoryEntry>, now: Long = System.currentTimeMillis()): MonthStats {
            val start = java.util.Calendar.getInstance().apply {
                timeInMillis = now
                set(java.util.Calendar.DAY_OF_MONTH, 1)
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            val month = entries.filter { it.success && it.timeMillis >= start && it.timeMillis <= now }
            return MonthStats(
                updates = month.count { it.kind == HistoryEntry.Kind.UPDATE },
                installs = month.count { it.kind == HistoryEntry.Kind.INSTALL },
                downloadedBytes = month.sumOf { it.sizeBytes },
                savedBytes = month.sumOf { it.savedBytes },
            )
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
    }
}

@Composable
private fun HistoryRow(e: HistoryEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(e.iconUrl, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val kind = stringResource(
                when (e.kind) {
                    HistoryEntry.Kind.INSTALL -> R.string.history_kind_install
                    HistoryEntry.Kind.UPDATE -> R.string.history_kind_update
                    HistoryEntry.Kind.RESTORE -> R.string.history_kind_restore
                },
            )
            val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(e.timeMillis))
            Text(listOf(kind, e.versionName, formatBytes(e.sizeBytes).takeIf { e.sizeBytes > 0 }, date).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (e.success) "✓" else "✕", color = if (e.success) OrbitColors.Teal else OrbitColors.Danger, style = MaterialTheme.typography.titleMedium)
    }
}
