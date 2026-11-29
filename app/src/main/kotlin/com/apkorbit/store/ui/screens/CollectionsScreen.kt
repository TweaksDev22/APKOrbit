package com.apkorbit.store.ui.screens

import android.content.Intent
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.apkorbit.store.R
import com.apkorbit.store.data.local.AppCollection
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.ui.components.AppRow
import com.apkorbit.store.ui.components.GlowButton
import com.apkorbit.store.ui.components.Loading
import com.apkorbit.store.ui.components.Message
import com.apkorbit.store.ui.graph
import com.apkorbit.store.ui.theme.Glass
import com.apkorbit.store.ui.theme.OrbitColors
import com.apkorbit.store.ui.theme.glass

@Composable
fun CollectionsScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val g = graph
    val collections by g.local.collections.collectAsState()
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        BackBar(stringResource(R.string.collections_title), onBack)
        NewCollectionField { g.local.createCollection(it) }
        if (collections.isEmpty()) {
            Message(stringResource(R.string.collections_none))
            return
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.navigationBarsPadding()) {
            items(collections, key = { it.id }) { c ->
                Row(
                    Modifier.fillMaxWidth().glass(MaterialTheme.shapes.large).clickable { onOpen(c.id) }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CollectionsBookmark, null, tint = OrbitColors.Teal)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.collections_count, c.packages.size), style = MaterialTheme.typography.labelMedium, color = OrbitColors.TextDim)
                    }
                    IconButton(onClick = { share(context, c) }) { Icon(Icons.Rounded.Share, null) }
                    IconButton(onClick = { g.local.deleteCollection(c.id) }) { Icon(Icons.Rounded.Delete, null, tint = OrbitColors.Danger) }
                }
            }
        }
    }
}

@Composable
fun CollectionScreen(id: String, onApp: (String) -> Unit, onBack: () -> Unit) {
    val g = graph
    val collections by g.local.collections.collectAsState()
    val c = collections.firstOrNull { it.id == id }
    val context = LocalContext.current
    var apps by remember { mutableStateOf<Map<String, AppSummary>?>(null) }
    LaunchedEffect(c?.packages) {
        apps = c?.let { runCatching { g.store.summaries(it.packages) }.getOrDefault(emptyMap()) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { BackBar(c?.name.orEmpty(), onBack) }
            if (c != null) IconButton(onClick = { share(context, c) }, modifier = Modifier.padding(top = 24.dp)) { Icon(Icons.Rounded.Share, null) }
        }
        when {
            c == null -> Message(stringResource(R.string.error_not_found))
            c.packages.isEmpty() -> Message(stringResource(R.string.collection_empty))
            apps == null -> Loading()
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.navigationBarsPadding()) {
                items(c.packages, key = { it }) { pkg ->
                    val app = apps!![pkg] ?: AppSummary(pkg, pkg, "", "", 0f, true, "")
                    AppRow(app, onClick = { onApp(pkg) }, trailing = {
                        IconButton(onClick = { g.local.toggleInCollection(c.id, pkg) }) { Icon(Icons.Rounded.Delete, null, tint = OrbitColors.TextDim) }
                    })
                }
            }
        }
    }
}

/** The "add to collection" list inside an app's page. */
@Composable
fun CollectionPicker(packageName: String) {
    val g = graph
    val collections by g.local.collections.collectAsState()
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        collections.forEach { c ->
            val inside = packageName in c.packages
            Row(
                Modifier.fillMaxWidth().clickable { g.local.toggleInCollection(c.id, packageName) }.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (inside) Icons.Rounded.Check else Icons.Rounded.CollectionsBookmark, null, tint = if (inside) OrbitColors.Teal else OrbitColors.TextDim)
                Spacer(Modifier.width(12.dp))
                Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("${c.packages.size}", color = OrbitColors.TextDim)
            }
        }
        NewCollectionField { g.local.createCollection(it, first = packageName) }
    }
}

@Composable
private fun NewCollectionField(onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            name, { name = it }, singleLine = true,
            placeholder = { Text(stringResource(R.string.collections_new_hint)) },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Glass.FieldFocused, unfocusedContainerColor = Glass.Field,
                focusedBorderColor = OrbitColors.Teal, unfocusedBorderColor = OrbitColors.Stroke,
            ),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = { if (name.isNotBlank()) { onCreate(name); name = "" } }) { Icon(Icons.Rounded.Add, null, tint = OrbitColors.Teal) }
    }
}

private fun share(context: android.content.Context, c: AppCollection) {
    val text = buildString {
        appendLine(c.name)
        c.packages.forEach { appendLine("https://play.google.com/store/apps/details?id=$it") }
        appendLine()
        append(c.shareLink())
    }
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}
