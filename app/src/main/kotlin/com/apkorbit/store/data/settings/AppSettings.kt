package com.apkorbit.store.data.settings

import android.content.Context
import android.content.res.Configuration
import androidx.core.content.edit
import com.apkorbit.store.ui.theme.ThemeChoice
import java.util.Locale

/** The languages APKOrbit ships with. [tag] is the resource qualifier and Play metadata locale. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    ARABIC("ar", "العربية"),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français"),
    TURKISH("tr", "Türkçe"),
    SPANISH("es", "Español"),
    ;

    val locale: Locale get() = Locale.forLanguageTag(tag)

    /** List separator: the Arabic comma for Arabic. */
    val comma: String get() = if (this == ARABIC) "، " else ", "

    companion object {
        fun fromTag(tag: String?) = entries.firstOrNull { it.tag == tag } ?: ARABIC
    }
}

/** User preferences: theme and language. Arabic and the night theme are the defaults. */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(prefs.getString(KEY_THEME, null)!!) }.getOrDefault(ThemeChoice.ORBIT)
        set(value) = prefs.edit { putString(KEY_THEME, value.name) }

    var updateAlerts: Boolean
        get() = prefs.getBoolean(KEY_UPDATE_ALERTS, true)
        set(value) = prefs.edit { putBoolean(KEY_UPDATE_ALERTS, value) }

    /** The first-run guide was shown. */
    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING, false)
        set(value) = prefs.edit { putBoolean(KEY_ONBOARDING, value) }

    /** The version whose "What's new" the user has seen. */
    var lastSeenVersion: String
        get() = prefs.getString(KEY_SEEN_VERSION, "").orEmpty()
        set(value) = prefs.edit { putString(KEY_SEEN_VERSION, value) }

    /** Text size: 0.9 small, 1.0 normal, 1.15 large. */
    var textScale: Float
        get() = prefs.getFloat(KEY_TEXT_SCALE, 1f)
        set(value) = prefs.edit { putFloat(KEY_TEXT_SCALE, value) }

    /** Compact layout: everything slightly smaller, so more apps fit on screen. */
    var compact: Boolean
        get() = prefs.getBoolean(KEY_COMPACT, false)
        set(value) = prefs.edit { putBoolean(KEY_COMPACT, value) }

    /** "Update all" and auto-update start with the smallest downloads, so most apps finish fast. */
    var smallestFirst: Boolean
        get() = prefs.getBoolean(KEY_SMALLEST_FIRST, true)
        set(value) = prefs.edit { putBoolean(KEY_SMALLEST_FIRST, value) }

    /** Stop before installing an app with tracking libraries the installed version did not have. */
    var askOnTrackers: Boolean
        get() = prefs.getBoolean(KEY_ASK_TRACKERS, false)
        set(value) = prefs.edit { putBoolean(KEY_ASK_TRACKERS, value) }

    /** Keep the version an update replaces, so it can be restored. */
    var keepPreviousVersion: Boolean
        get() = prefs.getBoolean(KEY_KEEP_PREVIOUS, true)
        set(value) = prefs.edit { putBoolean(KEY_KEEP_PREVIOUS, value) }

    /** The number of waiting updates on the launcher icon. */
    var iconBadge: Boolean
        get() = prefs.getBoolean(KEY_ICON_BADGE, true)
        set(value) = prefs.edit { putBoolean(KEY_ICON_BADGE, value) }

    /** A short chime when an install or update finishes. */
    var installSound: Boolean
        get() = prefs.getBoolean(KEY_SOUND, true)
        set(value) = prefs.edit { putBoolean(KEY_SOUND, value) }

    /** Light vibration on taps and when an install finishes. */
    var haptics: Boolean
        get() = prefs.getBoolean(KEY_HAPTICS, true)
        set(value) = prefs.edit { putBoolean(KEY_HAPTICS, value) }

    /** Change the home-screen icon's colors along with the theme. */
    var themedIcon: Boolean
        get() = prefs.getBoolean(KEY_THEMED_ICON, true)
        set(value) = prefs.edit { putBoolean(KEY_THEMED_ICON, value) }

    /** Take the app's colors from the device wallpaper (Material You, Android 12+). */
    var dynamicColor: Boolean
        get() = prefs.getBoolean(KEY_DYNAMIC_COLOR, false)
        set(value) = prefs.edit { putBoolean(KEY_DYNAMIC_COLOR, value) }

    /** Remembered sort order for the My Apps lists (true = A–Z, false = Z–A). */
    var myAppsSortAsc: Boolean
        get() = prefs.getBoolean(KEY_MY_APPS_SORT_ASC, true)
        set(value) = prefs.edit { putBoolean(KEY_MY_APPS_SORT_ASC, value) }

    /** Install updates by themselves in the background. */
    var autoUpdate: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE, false)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_UPDATE, value) }

    /** Only auto-update on Wi-Fi (unmetered networks). */
    var autoUpdateWifiOnly: Boolean
        get() = prefs.getBoolean(KEY_AUTO_UPDATE_WIFI, true)
        set(value) = prefs.edit { putBoolean(KEY_AUTO_UPDATE_WIFI, value) }

    /** Downloads wait for Wi-Fi (an unmetered network) instead of using mobile data. */
    var downloadWifiOnly: Boolean
        get() = prefs.getBoolean(KEY_DOWNLOAD_WIFI_ONLY, false)
        set(value) = prefs.edit { putBoolean(KEY_DOWNLOAD_WIFI_ONLY, value) }

    /**
     * The network type (an androidx.work.NetworkType name) the resume-downloads work was last
     * enqueued with, so it is only replaced when the constraint changes (replacing cancels a
     * running worker and drops its foreground status).
     */
    var lastResumeNetwork: String?
        get() = prefs.getString(KEY_RESUME_NETWORK, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_RESUME_NETWORK) else putString(KEY_RESUME_NETWORK, value) }

    /** Ask before downloading more than this many MB on mobile data; 0 turns the warning off. */
    var largeDownloadWarnMb: Int
        get() = prefs.getInt(KEY_LARGE_DOWNLOAD_WARN_MB, 100)
        set(value) = prefs.edit { putInt(KEY_LARGE_DOWNLOAD_WARN_MB, value) }

    /** Download updates ahead of time on Wi-Fi; they install when the user asks. */
    var prefetchUpdates: Boolean
        get() = prefs.getBoolean(KEY_PREFETCH_UPDATES, false)
        set(value) = prefs.edit { putBoolean(KEY_PREFETCH_UPDATES, value) }

    /** Download speed cap in KB/s across all downloads; 0 means unlimited. */
    var speedLimitKbps: Int
        get() = prefs.getInt(KEY_SPEED_LIMIT_KBPS, 0)
        set(value) = prefs.edit { putInt(KEY_SPEED_LIMIT_KBPS, value) }

    /**
     * The gplayapi device profile Play is asked as; null means this device (the library default).
     * Lets the store list apps Play marks incompatible with the real device.
     */
    var deviceProfileId: String?
        get() = prefs.getString(KEY_DEVICE_PROFILE, null)?.ifBlank { null }
        set(value) = prefs.edit { if (value == null) remove(KEY_DEVICE_PROFILE) else putString(KEY_DEVICE_PROFILE, value) }

    /** Last seen price per wishlisted package, to notice drops. */
    fun lastPrice(packageName: String): String? = prefs.getString("price.$packageName", null)
    fun setLastPrice(packageName: String, price: String) = prefs.edit { putString("price.$packageName", price) }

    /** The version code last announced for a watched app, so the same update notifies once. */
    fun lastWatchedNotice(packageName: String): Long = prefs.getLong("watch_notice.$packageName", 0L)
    fun setLastWatchedNotice(packageName: String, versionCode: Long) = prefs.edit { putLong("watch_notice.$packageName", versionCode) }

    /** True once we asked for the notification permission, so we ask only once. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)
        set(value) = prefs.edit { putBoolean(KEY_ASKED_NOTIFICATIONS, value) }

    var language: AppLanguage
        get() = AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, null))
        set(value) = prefs.edit(commit = true) { putString(KEY_LANGUAGE, value.tag) }

    /**
     * The locale Google Play is asked in: the app's language with the device's real country, so
     * titles and lists come in the chosen language for the right regional store. Without a
     * country Google guesses the region from the connection and mixes languages.
     */
    fun playLocale(): Locale = Locale(language.tag, deviceCountry())

    fun deviceCountryCode(): String = deviceCountry()

    private fun deviceCountry(): String {
        // The system configuration, not ours: we override the app's locale but not the region.
        val system = android.content.res.Resources.getSystem().configuration.locales[0].country
        if (system.isNotBlank()) return system.uppercase(Locale.ROOT)
        val tm = appContext.getSystemService(android.telephony.TelephonyManager::class.java)
        return (tm?.networkCountryIso?.ifBlank { null } ?: tm?.simCountryIso).orEmpty().uppercase(Locale.ROOT).ifBlank { "US" }
    }

    companion object {
        private const val FILE = "settings"
        private const val KEY_THEME = "theme"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_UPDATE_ALERTS = "update_alerts"
        private const val KEY_AUTO_UPDATE = "auto_update"
        private const val KEY_ONBOARDING = "onboarding_done"
        private const val KEY_SEEN_VERSION = "seen_version"
        private const val KEY_SMALLEST_FIRST = "smallest_first"
        private const val KEY_SOUND = "install_sound"
        private const val KEY_ICON_BADGE = "icon_badge"
        private const val KEY_ASK_TRACKERS = "ask_on_trackers"
        private const val KEY_KEEP_PREVIOUS = "keep_previous_version"
        private const val KEY_HAPTICS = "haptics"
        private const val KEY_TEXT_SCALE = "text_scale"
        private const val KEY_COMPACT = "compact"
        private const val KEY_THEMED_ICON = "themed_icon"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_MY_APPS_SORT_ASC = "my_apps_sort_asc"
        private const val KEY_AUTO_UPDATE_WIFI = "auto_update_wifi"
        private const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        private const val KEY_DOWNLOAD_WIFI_ONLY = "download_wifi_only"
        private const val KEY_LARGE_DOWNLOAD_WARN_MB = "large_download_warn_mb"
        private const val KEY_SPEED_LIMIT_KBPS = "speed_limit_kbps"
        private const val KEY_PREFETCH_UPDATES = "prefetch_updates"
        private const val KEY_DEVICE_PROFILE = "device_profile"
        private const val KEY_RESUME_NETWORK = "resume_network"

        /** Wraps [base] so resources, text direction and formatting follow the chosen language. */
        fun localized(base: Context): Context {
            val language = AppLanguage.fromTag(base.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY_LANGUAGE, null))
            Locale.setDefault(language.locale)
            val config = Configuration(base.resources.configuration).apply {
                setLocale(language.locale)
                setLayoutDirection(language.locale)
            }
            return base.createConfigurationContext(config)
        }
    }
}
