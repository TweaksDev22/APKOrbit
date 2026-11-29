package com.apkorbit.store.data.device

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class InstalledAppsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pm = shadowOf(context.packageManager)

    private fun install(name: String, system: Boolean = false, updated: Boolean = false, launcher: Boolean = true, version: Long = 1) {
        val info = PackageInfo().apply {
            packageName = name
            versionName = "1.$version"
            @Suppress("DEPRECATION")
            versionCode = version.toInt()
            longVersionCode = version
            applicationInfo = ApplicationInfo().apply {
                packageName = name
                nonLocalizedLabel = name.substringAfterLast('.')
                flags = (if (system) ApplicationInfo.FLAG_SYSTEM else 0) or (if (updated) ApplicationInfo.FLAG_UPDATED_SYSTEM_APP else 0)
            }
        }
        pm.installPackage(info)
        if (launcher) {
            val component = ComponentName(name, "$name.Main")
            pm.addActivityIfNotPresent(component)
            pm.addIntentFilterForActivity(component, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
    }

    @Test
    fun listsUserAppsAndUpdatedSystemAppsButNotStockSystemApps() {
        install("org.example.notes", version = 7)
        install("com.vendor.camera", system = true)
        install("com.google.android.youtube", system = true, updated = true)
        install("org.example.service", launcher = false)

        val apps = InstalledApps(context).deviceApps()
        val names = apps.map { it.packageName }

        assertTrue("org.example.notes" in names, names.toString())
        assertTrue("com.google.android.youtube" in names, names.toString())
        assertTrue("org.example.service" in names, names.toString())
        assertTrue("com.vendor.camera" !in names, names.toString())
        assertEquals(7L, apps.first { it.packageName == "org.example.notes" }.versionCode)
    }

    @Test
    fun whenEveryAppLooksLikeSystemFallsBackToLauncherApps() {
        // Some containers flag every app as system.
        install("org.example.game", system = true)
        install("org.example.chat", system = true)
        val names = InstalledApps(context).deviceApps().map { it.packageName }.toSet()
        assertTrue(names.containsAll(setOf("org.example.game", "org.example.chat")), names.toString())
    }

    @Test
    fun appsFromOtherStoresCanBeAdopted() {
        install("com.aurora.store")
        install("org.example.music")
        install("org.example.mine")
        pm.setInstallSourceInfo("org.example.music", "com.aurora.store", "com.aurora.store")
        pm.setInstallSourceInfo("org.example.mine", "com.android.packageinstaller", "com.android.packageinstaller")
        val apps = InstalledApps(context)
        val others = apps.fromOtherStores()
        assertEquals(listOf("org.example.music"), others.values.flatten().map { it.packageName })
        apps.adopt(listOf("org.example.music"))
        assertTrue(apps.fromOtherStores().isEmpty())
        assertTrue("org.example.music" in apps.storeApps().map { it.packageName })
    }

    @Test
    fun storeAppsAreTheOnesApkOrbitInstalled() {
        install("org.example.notes")
        install("org.example.maps")
        val apps = InstalledApps(context)
        apps.markStoreApp("org.example.maps")
        assertEquals(listOf("org.example.maps"), apps.storeApps().map { it.packageName })
    }
}
