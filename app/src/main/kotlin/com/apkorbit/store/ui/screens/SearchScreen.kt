package com.apkorbit.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.SearchCursor
import com.apkorbit.store.ui.UiState
import com.apkorbit.store.ui.components.AppRow
import com.apkorbit.store.ui.components.adaptiveItems
import com.apkorbit.store.ui.components.ErrorMessage
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.Message
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.Glass
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PriceFilter { ALL, FREE, PAID }

class SearchViewModel(private val app: AppGraph) : ViewModel() {
    var query by mutableStateOf("")
        private set
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    /** Null until the first search is submitted. */
    var results by mutableStateOf<UiState<List<AppSummary>>?>(null)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var hasMore by mutableStateOf(false)
        private set

    /** Result filters, applied to the loaded pages on the device. */
    var price by mutableStateOf(PriceFilter.ALL)
        private set
    var minRating by mutableStateOf(0f)
        private set
    fun choosePrice(p: PriceFilter) { price = p }
    /** Off -> 4.0+ -> 4.5+ -> off. */
    fun cycleRating() { minRating = when (minRating) { 0f -> 4f; 4f -> 4.5f; else -> 0f } }
    fun applyFilters(list: List<AppSummary>): List<AppSummary> = list.filter { a ->
        (price == PriceFilter.ALL || (price == PriceFilter.FREE) == a.isFree) && a.rating >= minRating
    }

    private var submitted = ""
    private var cursor: SearchCursor? = null
    private var suggestJob: Job? = null

    fun onQueryChange(value: String) {
        query = value
        results = null
        suggestJob?.cancel()
        if (value.isBlank()) {
            suggestions = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(250) // debounce typing
            suggestions = runCatching { app.store.suggestions(value) }.getOrDefault(emptyList()).take(8)
        }
    }

    fun submit(value: String = query) {
        if (value.isBlank()) return
        query = value
        submitted = value
        suggestJob?.cancel()
        suggestions = emptyList()
        results = UiState.Loading
        viewModelScope.launch {
            val page = load { app.store.search(value) }
            results = when (page) {
                is UiState.Ready -> {
                    cursor = page.data.next
                    hasMore = cursor != null
                    UiState.Ready(page.data.apps)
                }
                is UiState.Error -> page
                UiState.Loading -> UiState.Loading
            }
        }
    }

    fun loadMore() {
        val current = (results as? UiState.Ready)?.data ?: return
        val c = cursor ?: return
        if (loadingMore) return
        loadingMore = true
        viewModelScope.launch {
            runCatching { app.store.searchMore(submitted, c) }.onSuccess { page ->
                cursor = page.next
                hasMore = page.next != null
                results = UiState.Ready((current + page.apps).distinctBy { it.packageName })
            }
            loadingMore = false
        }
    }
}

/** Free/paid and minimum-rating filters for the loaded results. (Chip from BrowseScreens.) */
@Composable
private fun FilterRow(vm: SearchViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(stringResource(R.string.search_filter_all), vm.price == PriceFilter.ALL) { vm.choosePrice(PriceFilter.ALL) }
        FilterChip(stringResource(R.string.search_filter_free), vm.price == PriceFilter.FREE) { vm.choosePrice(PriceFilter.FREE) }
        FilterChip(stringResource(R.string.search_filter_paid), vm.price == PriceFilter.PAID) { vm.choosePrice(PriceFilter.PAID) }
        Spacer(Modifier.weight(1f))
        FilterChip(
            if (vm.minRating <= 0f) stringResource(R.string.search_filter_rating)
            else stringResource(R.string.search_filter_rating_value, String.format(java.util.Locale.US, "%.1f", vm.minRating)),
            vm.minRating > 0f,
        ) { vm.cycleRating() }
    }
}

@Composable
fun SearchScreen(onApp: (String) -> Unit, contentPadding: PaddingValues) {
    val g = graph
    val vm = viewModel { SearchViewModel(g) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (vm.results == null) focus.requestFocus() }
    // Voice search, when the device has a speech recognizer.
    val context = androidx.compose.ui.platform.LocalContext.current
    val voiceAvailable = remember {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).resolveActivity(context.packageManager) != null
    }
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
            focusManager.clearFocus()
            vm.submit(it)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(
            value = vm.query,
            onValueChange = vm::onQueryChange,
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (vm.query.isNotEmpty()) {
                    IconButton(onClick = { vm.onQueryChange("") }) { Icon(Icons.Rounded.Close, null) }
                } else if (voiceAvailable) {
                    IconButton(onClick = {
                        voice.launch(
                            android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag()),
                        )
                    }) { Icon(Icons.Rounded.Mic, null, tint = OrbitColors.Teal) }
                }
            },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus(); vm.submit() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Glass.FieldFocused,
                unfocusedContainerColor = Glass.Field,
                focusedBorderColor = OrbitColors.Teal,
                unfocusedBorderColor = OrbitColors.Stroke,
            ),
            modifier = Modifier.fillMaxWidth().padding(16.dp).focusRequester(focus),
        )

        if (vm.results is UiState.Ready) FilterRow(vm)
        val bottom = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)
        when (val r = vm.results) {
            null -> if (vm.suggestions.isEmpty()) {
                Message(stringResource(R.string.search_start))
            } else {
                LazyColumn(contentPadding = bottom) {
                    items(vm.suggestions) { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { focusManager.clearFocus(); vm.submit(s) }.padding(horizontal = 24.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = OrbitColors.TextDim, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(16.dp))
                            Text(s, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.NorthWest, null, tint = OrbitColors.TextDim, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            UiState.Loading -> Loading()
            is UiState.Error -> ErrorMessage(r.error, { vm.submit() })
            is UiState.Ready -> if (r.data.isEmpty()) {
                Message(stringResource(R.string.search_empty, vm.query))
            } else {
                val shown = vm.applyFilters(r.data)
                val cols = com.apkorbit.store.ui.components.appRowColumns()
                if (shown.isEmpty()) Message(stringResource(R.string.search_filter_empty))
                LazyColumn(contentPadding = bottom) {
                    adaptiveItems(shown, cols, key = { it.packageName }) { _, app -> AppRow(app, onClick = { onApp(app.packageName) }) }
                    if (vm.hasMore) item {
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            if (vm.loadingMore) Loading(Modifier) else TextButton(onClick = vm::loadMore) {
                                Text(stringResource(R.string.load_more), color = OrbitColors.Teal)
                            }
                        }
                    }
                }
            }
        }
    }
}
