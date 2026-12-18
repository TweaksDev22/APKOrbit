package com.apkorbit.store.data.local

import android.content.Context
import androidx.core.content.edit
import com.apkorbit.store.data.play.AppSummary
import com.apkorbit.store.data.play.AppUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One line of the download history. */
@Serializable
data class HistoryEntry(
    val packageName: String,
    val name: String,
    val iconUrl: String = "",
    val versionName: String = "",
    val sizeBytes: Long = 0,
    val timeMillis: Long,
    val kind: Kind,
    val success: Boolean,
    val error: String = "",
    /** Bytes a delta update spared against the full APKs; 0 when none was used. */
    val savedBytes: Long = 0,
) {
    enum class Kind { INSTALL, UPDATE, RESTORE }
}

/** A user-made list of apps ("Work apps", "Games to try"). */
@Serializable
data class AppCollection(val id: String, val name: String, val packages: List<String> = emptyList()) {
    /** A link another APKOrbit can open to import this collection. */
    fun shareLink(): String = "apkorbit://collection?name=" + android.net.Uri.encode(name) + "&apps=" + packages.joinToString(",")

    companion object {
        /** Reads a link made by [shareLink]; null if it is not one. */
        fun fromLink(uri: android.net.Uri): AppCollection? {
            if (uri.scheme != "apkorbit" || uri.host != "collection") return null
            val name = uri.getQueryParameter("name")?.take(60)?.ifBlank { null } ?: return null
            val apps = uri.getQueryParameter("apps").orEmpty().split(',')
                .map { it.trim() }.filter { it.matches(Regex("^[A-Za-z0-9_.]+$")) }.distinct().take(200)
            return AppCollection(java.util.UUID.randomUUID().toString(), name, apps)
        }
    }
}

/** An update as remembered for the widget and the "update all" shortcut. */
@Serializable
data class PendingUpdate(val packageName: String, val name: String, val versionCode: Long, val offerType: Int)

/**
 * Small things APKOrbit remembers on the device: ignored updates, the download history and the
 * last list of available updates (read by the home-screen widget).
 */
/** A developer the user follows; [known] are the apps already seen, so only new ones notify. */
@Serializable
data class FollowedDeveloper(val id: String, val name: String, val imageUrl: String = "", val known: Set<String> = emptySet())

class LocalStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("local", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    // ---- Ignored updates ----------------------------------------------------------------

    private val _ignored = MutableStateFlow(loadIgnored())
    /** Package -> ignored version code; [ALL_VERSIONS] means "never update this app". */
    val ignored: StateFlow<Map<String, Long>> = _ignored.asStateFlow()

    fun ignoreVersion(packageName: String, versionCode: Long) = setIgnored(_ignored.value + (packageName to versionCode))
    fun ignoreApp(packageName: String) = setIgnored(_ignored.value + (packageName to ALL_VERSIONS))
    fun unignore(packageName: String) = setIgnored(_ignored.value - packageName)

    fun isIgnored(update: AppUpdate): Boolean {
        val v = _ignored.value[update.app.packageName] ?: return false
        return v == ALL_VERSIONS || v == update.newVersionCode
    }

    /** Splits updates into (to show, ignored). */
    fun partition(updates: List<AppUpdate>): Pair<List<AppUpdate>, List<AppUpdate>> = updates.partition { !isIgnored(it) }

    private fun setIgnored(map: Map<String, Long>) {
        _ignored.value = map
        prefs.edit { putString(KEY_IGNORED, map.entries.joinToString(";") { "${it.key}=${it.value}" }) }
    }

    private fun loadIgnored(): Map<String, Long> = prefs.getString(KEY_IGNORED, "").orEmpty().split(';')
        .mapNotNull { e -> e.split('=').takeIf { it.size == 2 }?.let { it[0] to (it[1].toLongOrNull() ?: return@mapNotNull null) } }
        .toMap()

    // ---- History ------------------------------------------------------------------------

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    @Synchronized
    fun record(entry: HistoryEntry) {
        val next = (listOf(entry) + _history.value).take(MAX_HISTORY)
        _history.value = next
        prefs.edit { putString(KEY_HISTORY, json.encodeToString(ListSerializer(HistoryEntry.serializer()), next)) }
    }

    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit { remove(KEY_HISTORY) }
    }

    private fun loadHistory(): List<HistoryEntry> = prefs.getString(KEY_HISTORY, null)
        ?.let { runCatching { json.decodeFromString(ListSerializer(HistoryEntry.serializer()), it) }.getOrNull() }
        .orEmpty()

    // ---- Collections ----------------------------------------------------------------------

    private val _collections = MutableStateFlow(loadCollections())
    val collections: StateFlow<List<AppCollection>> = _collections.asStateFlow()

    fun createCollection(name: String, first: String? = null): AppCollection {
        val c = AppCollection(java.util.UUID.randomUUID().toString(), name.trim().take(60), listOfNotNull(first))
        saveCollections(_collections.value + c)
        return c
    }

    fun importCollection(c: AppCollection) = saveCollections(_collections.value + c)

    fun deleteCollection(id: String) = saveCollections(_collections.value.filterNot { it.id == id })

    /** Adds [packageName] to the collection, or removes it if it is already there. */
    fun toggleInCollection(id: String, packageName: String) = saveCollections(
        _collections.value.map { c ->
            if (c.id != id) c
            else c.copy(packages = if (packageName in c.packages) c.packages - packageName else c.packages + packageName)
        },
    )

    private fun saveCollections(list: List<AppCollection>) {
        _collections.value = list
        prefs.edit { putString(KEY_COLLECTIONS, json.encodeToString(ListSerializer(AppCollection.serializer()), list)) }
    }

    private fun loadCollections(): List<AppCollection> = prefs.getString(KEY_COLLECTIONS, null)
        ?.let { runCatching { json.decodeFromString(ListSerializer(AppCollection.serializer()), it) }.getOrNull() }
        .orEmpty()

    // ---- "Notify me when available" (pre-registration watch) -------------------------------

    private val _watched = MutableStateFlow(prefs.getStringSet(KEY_WATCHED, emptySet())!!.toSet())
    /** Apps not out yet (or not available here) that the user wants to hear about. */
    val watched: StateFlow<Set<String>> = _watched.asStateFlow()

    fun toggleWatch(packageName: String) {
        val next = if (packageName in _watched.value) _watched.value - packageName else _watched.value + packageName
        _watched.value = next
        prefs.edit { putStringSet(KEY_WATCHED, next) }
    }

    // ---- "Notify me about updates to this app" --------------------------------------------

    private val _watchUpdates = MutableStateFlow(prefs.getStringSet(KEY_WATCH_UPDATES, emptySet())!!.toSet())
    /** Installed apps whose next update the user wants a notification for, whatever the general alert setting. */
    val watchUpdates: StateFlow<Set<String>> = _watchUpdates.asStateFlow()

    fun toggleWatchUpdates(packageName: String) {
        val next = if (packageName in _watchUpdates.value) _watchUpdates.value - packageName else _watchUpdates.value + packageName
        _watchUpdates.value = next
        prefs.edit { putStringSet(KEY_WATCH_UPDATES, next) }
    }

    // ---- Last known updates (widget) ------------------------------------------------------

    fun saveUpdates(updates: List<AppUpdate>) = savePending(
        updates.map { PendingUpdate(it.app.packageName, it.app.name, it.newVersionCode, it.offerType) },
    )

    /** An update was installed: it is no longer waiting (widget, tile and icon badge). */
    fun dropPending(packageName: String) {
        val now = pendingUpdates()
        if (now.any { it.packageName == packageName }) savePending(now.filterNot { it.packageName == packageName })
    }

    private fun savePending(list: List<PendingUpdate>) {
        prefs.edit { putString(KEY_UPDATES, json.encodeToString(ListSerializer(PendingUpdate.serializer()), list)) }
        com.apkorbit.store.system.LauncherBadge.show(appContext, list.size)
    }

    fun pendingUpdates(): List<PendingUpdate> = prefs.getString(KEY_UPDATES, null)
        ?.let { runCatching { json.decodeFromString(ListSerializer(PendingUpdate.serializer()), it) }.getOrNull() }
        .orEmpty()

    // ---- Followed developers -----------------------------------------------------------------

    private val _following = MutableStateFlow(loadFollowing())
    val following: StateFlow<List<FollowedDeveloper>> = _following.asStateFlow()

    fun isFollowing(id: String) = _following.value.any { it.id == id }

    fun follow(dev: FollowedDeveloper) = saveFollowing(_following.value.filterNot { it.id == dev.id } + dev)

    fun unfollow(id: String) = saveFollowing(_following.value.filterNot { it.id == id })

    /** Adds [seen] to what the developer is known to have; returns the apps that are new. */
    fun markSeen(id: String, seen: Set<String>): Set<String> {
        val dev = _following.value.firstOrNull { it.id == id } ?: return emptySet()
        val fresh = seen - dev.known
        if (fresh.isNotEmpty()) saveFollowing(_following.value.map { if (it.id == id) it.copy(known = it.known + seen) else it })
        return fresh
    }

    private fun saveFollowing(list: List<FollowedDeveloper>) {
        _following.value = list
        prefs.edit { putString(KEY_FOLLOWING, json.encodeToString(ListSerializer(FollowedDeveloper.serializer()), list)) }
    }

    private fun loadFollowing(): List<FollowedDeveloper> = prefs.getString(KEY_FOLLOWING, null)
        ?.let { runCatching { json.decodeFromString(ListSerializer(FollowedDeveloper.serializer()), it) }.getOrNull() }
        .orEmpty()

    companion object {
        const val ALL_VERSIONS = -1L
        private const val MAX_HISTORY = 300
        private const val KEY_IGNORED = "ignored"
        private const val KEY_HISTORY = "history"
        private const val KEY_UPDATES = "updates"
        private const val KEY_COLLECTIONS = "collections"
        private const val KEY_WATCHED = "watched"
        private const val KEY_WATCH_UPDATES = "watch_updates"
        private const val KEY_FOLLOWING = "following"
    }
}

/** For history lines where only a summary is at hand. */
fun AppSummary.historyEntry(kind: HistoryEntry.Kind, success: Boolean, versionName: String = "", size: Long = 0, error: String = "") =
    HistoryEntry(packageName, name, iconUrl, versionName, size, System.currentTimeMillis(), kind, success, error)
