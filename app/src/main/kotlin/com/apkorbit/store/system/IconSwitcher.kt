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

    fun alias(context: Context, theme: ThemeChoice) =
        ComponentName(context, "com.apkorbit.store.Launcher" + theme.name.lowercase().replaceFirstChar { it.uppercase() })

    fun apply(context: Context, theme: ThemeChoice) {
        val pm = context.packageManager
        // Enable the new one first, so the app always has a launcher entry.
        pm.setComponentEnabledSetting(alias(context, theme), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        ThemeChoice.entries.filter { it != theme }.forEach {
            pm.setComponentEnabledSetting(alias(context, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }

    /** The theme whose icon is showing now. */
    fun current(context: Context): ThemeChoice = ThemeChoice.entries.firstOrNull {
        val state = context.packageManager.getComponentEnabledSetting(alias(context, it))
        state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && it == ThemeChoice.ORBIT)
    } ?: ThemeChoice.ORBIT
}
