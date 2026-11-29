package com.apkorbit.store.ui

import com.apkorbit.store.data.play.StoreError

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Ready<T>(val data: T) : UiState<T>
    data class Error(val error: Throwable) : UiState<Nothing>
}

suspend fun <T> load(block: suspend () -> T): UiState<T> = try {
    UiState.Ready(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    UiState.Error(if (e is StoreError) e else StoreError.Other(e))
}
