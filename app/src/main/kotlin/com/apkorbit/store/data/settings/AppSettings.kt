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

    companion object {
        fun fromTag(tag: String?) = entries.firstOrNull { it.tag == tag } ?: ARABIC
    }
}

/** User preferences: theme and language. Arabic and the night theme are the defaults. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var theme: ThemeChoice
        get() = runCatching { ThemeChoice.valueOf(prefs.getString(KEY_THEME, null)!!) }.getOrDefault(ThemeChoice.ORBIT)
        set(value) = prefs.edit { putString(KEY_THEME, value.name) }

    var updateAlerts: Boolean
        get() = prefs.getBoolean(KEY_UPDATE_ALERTS, true)
        set(value) = prefs.edit { putBoolean(KEY_UPDATE_ALERTS, value) }

    /** True once we asked for the notification permission, so we ask only once. */
    var askedNotifications: Boolean
        get() = prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)
        set(value) = prefs.edit { putBoolean(KEY_ASKED_NOTIFICATIONS, value) }

    var language: AppLanguage
        get() = AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, null))
        set(value) = prefs.edit(commit = true) { putString(KEY_LANGUAGE, value.tag) }

    companion object {
        private const val FILE = "settings"
        private const val KEY_THEME = "theme"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_UPDATE_ALERTS = "update_alerts"
        private const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"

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
