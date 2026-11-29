package com.apkorbit.store.data.play

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The account's Play wishlist, cached so every screen can show the heart without a request. */
class WishlistStore(private val store: PlayStoreRepository) {
    private val _apps = MutableStateFlow<List<AppSummary>>(emptyList())
    val apps: StateFlow<List<AppSummary>> = _apps.asStateFlow()

    private val _ids = MutableStateFlow<Set<String>>(emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    suspend fun refresh(): List<AppSummary> {
        val list = store.wishlist()
        _apps.value = list
        _ids.value = list.map { it.packageName }.toSet()
        return list
    }

    /** Adds or removes; the heart flips at once and flips back if Play refuses. */
    suspend fun toggle(app: AppSummary) {
        val inList = app.packageName in _ids.value
        _ids.value = if (inList) _ids.value - app.packageName else _ids.value + app.packageName
        try {
            if (inList) store.removeFromWishlist(app.packageName) else store.addToWishlist(app.packageName)
            _apps.value = if (inList) _apps.value.filterNot { it.packageName == app.packageName } else _apps.value + app
        } catch (e: Exception) {
            _ids.value = if (inList) _ids.value + app.packageName else _ids.value - app.packageName
            throw e
        }
    }
}
