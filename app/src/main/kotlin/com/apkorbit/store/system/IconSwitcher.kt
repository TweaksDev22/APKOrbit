package com.apkorbit.store.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.apkorbit.store.ui.theme.ThemeChoice

/**
 * Matches the home-screen icon to the theme. Each theme has a launcher alias in the manifest
 * with its own icon; exactly one is enabled at a time.
 */
object IconSwitcher {

    private const val PREFS = "icon"
    private const val KEY_PENDING = "pending"

    /**
     * Asks for the theme's icon. It is switched only when the user leaves APKOrbit
     * ([applyPending] from onStop): disabling the launcher entry that started the app while it is
     * on screen makes some systems (EasyAbroad among them) close the app.
     */
    fun request(context: Context, theme: ThemeChoice) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_PENDING, theme.name).apply()
    }

    /** Applies a requested icon change, if any. Call when the app goes to the background. */
    fun applyPending(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val name = prefs.getString(KEY_PENDING, null) ?: return
        prefs.edit().remove(KEY_PENDING).apply()
        val theme = runCatching { ThemeChoice.valueOf(name) }.getOrNull() ?: return
        if (current(context) != theme) runCatching { apply(context, theme) }
    }

    fun alias(context: Context, theme: ThemeChoice) =
        ComponentName(context, "com.apkorbit.store.Launcher" + theme.name.lowercase().replaceFirstChar { it.uppercase() })

    fun apply(context: Context, theme: ThemeChoice) {
        val pm = context.packageManager
        // Enable the new one first, so the app always has a launcher entry.
        pm.setComponentEnabledSetting(alias(context, theme), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        ThemeChoice.entries.filter { it != theme }.forEach {
            pm.setComponentEnabledSetting(alias(context, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        // The badge belongs to the launcher entry: move it to the new one.
        LauncherBadge.refresh(context)
    }

    /** The theme whose icon is showing now. */
    fun current(context: Context): ThemeChoice = ThemeChoice.entries.firstOrNull {
        val state = context.packageManager.getComponentEnabledSetting(alias(context, it))
        state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && it == ThemeChoice.ORBIT)
    } ?: ThemeChoice.ORBIT
}
