package com.apkorbit.store.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.apkorbit.store.AppGraph

val LocalGraph = staticCompositionLocalOf<AppGraph> { error("AppGraph not provided") }

val graph: AppGraph
    @Composable get() = LocalGraph.current
