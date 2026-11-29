package app.sahab.store.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import app.sahab.store.AppGraph

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }

val graph: AppGraph
    @Composable get() = LocalGraph.current
