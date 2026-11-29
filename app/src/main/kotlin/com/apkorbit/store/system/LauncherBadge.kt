package com.apkorbit.store.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.apkorbit.store.data.settings.AppSettings

/**
 * The number of waiting updates on the APKOrbit icon. Android has no single API for this:
 * Huawei and Honor launchers take it through their badge provider, older Samsung, LG and Sony
 * launchers through a broadcast, and the rest (Pixel, Xiaomi, OnePlus, newer Samsung) show the
 * count of the "updates available" notification (see Notifier.updatesAvailable).
 */
object LauncherBadge {

    fun show(context: Context, count: Int) {
        val app = context.applicationContext
        val n = if (AppSettings(app).iconBadge) count.coerceAtLeast(0) else 0
        val launcher = IconSwitcher.alias(app, IconSwitcher.current(app)).className
        PROVIDERS.forEach { authority ->
            runCatching {
                val extras = Bundle().apply {
                    putString("package", app.packageName)
                    putString("class", launcher)
                    putInt("badgenumber", n)
                }
                app.contentResolver.call(Uri.parse("content://$authority/badge/"), "change_badge", null, extras)
            }
        }
        runCatching {
            app.sendBroadcast(
                Intent("android.intent.action.BADGE_COUNT_UPDATE")
                    .putExtra("badge_count", n)
                    .putExtra("badge_count_package_name", app.packageName)
                    .putExtra("badge_count_class_name", launcher),
            )
        }
    }

    /** Re-applies the saved count, e.g. at start-up or after the icon changed. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        show(app, (app as? com.apkorbit.store.OrbitApp)?.graph?.local?.pendingUpdates()?.size ?: 0)
    }

    private val PROVIDERS = listOf("com.huawei.android.launcher.settings", "com.hihonor.android.launcher.settings")
}
