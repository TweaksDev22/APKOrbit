package com.apkorbit.store.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apkorbit.store.AppGraph
import com.apkorbit.store.R
import com.apkorbit.store.data.play.AppSection
import com.apkorbit.store.ui.UiState
import com.apkorbit.store.ui.components.ErrorMessage
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.SectionRow
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.load
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass
import com.aurora.gplayapi.model.ContentType
import kotlinx.coroutines.launch

class DiscoverViewModel(private val app: AppGraph) : ViewModel() {
    var type by mutableStateOf(ContentType.APPLICATION)
        private set
    var state by mutableStateOf<UiState<List<AppSection>>>(UiState.Loading)
        private set

    private val cache = mutableMapOf<ContentType, List<AppSection>>()

    init { refresh() }

    fun select(newType: ContentType) {
        type = newType
        refresh()
    }

    fun refresh() {
        cache[type]?.let { state = UiState.Ready(it); return }
        state = UiState.Loading
        val requested = type
        viewModelScope.launch {
            val result = load { app.store.home(requested) }
            if (result is UiState.Ready) cache[requested] = result.data
            if (requested == type) state = result
        }
    }
}

@Composable
fun DiscoverScreen(onApp: (String) -> Unit, contentPadding: PaddingValues) {
    val g = graph
    val vm = viewModel { DiscoverViewModel(g) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
            item {
                Text(
                    stringResource(R.string.discover_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp),
                )
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypeChip(stringResource(R.string.discover_apps), vm.type == ContentType.APPLICATION) { vm.select(ContentType.APPLICATION) }
                    TypeChip(stringResource(R.string.discover_games), vm.type == ContentType.GAME) { vm.select(ContentType.GAME) }
                    TypeChip(stringResource(R.string.discover_family), vm.type == ContentType.FAMILY) { vm.select(ContentType.FAMILY) }
                }
            }
            when (val s = vm.state) {
                UiState.Loading -> item { Loading(Modifier.fillMaxSize().height(320.dp)) }
                is UiState.Error -> item { ErrorMessage(s.error, vm::refresh, Modifier.fillMaxSize().height(360.dp)) }
                is UiState.Ready -> items(s.data, key = { it.id }) { section ->
                    SectionRow(section) { onApp(it.packageName) }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

@Composable
private fun TypeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) OrbitColors.OnAccent else OrbitColors.Text,
        modifier = Modifier
            .clip(CircleShape)
            .then(if (selected) Modifier.background(OrbitColors.Accent) else Modifier.glass(CircleShape))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    )
}
