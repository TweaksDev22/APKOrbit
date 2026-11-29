package com.apkorbit.store.data.device

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.apkorbit.store.data.play.InstalledPackage
import java.security.MessageDigest

/**
 * The apps that belong to the store: only those installed through APKOrbit are listed and checked
 * for updates; the rest of the device is none of the store's business.
 */
class InstalledApps(private val context: Context) {

    private val record = context.getSharedPreferences("store_apps", Context.MODE_PRIVATE)

    /** Remember that APKOrbit installed [packageName], even if the system records another installer. */
    fun markStoreApp(packageName: String) {
        val set = record.getStringSet(KEY, emptySet())!!.toMutableSet().apply { add(packageName) }
        record.edit().putStringSet(KEY, set).apply()
    }

    private fun isStoreApp(packageName: String): Boolean {
        if (packageName in record.getStringSet(KEY, emptySet())!!) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val source = runCatching { pm.getInstallSourceInfo(packageName) }.getOrNull() ?: return false
        return source.initiatingPackageName == context.packageName || source.installingPackageName == context.packageName
    }

    data class LocalApp(val packageName: String, val label: String, val versionName: String, val versionCode: Long)

    private val pm: PackageManager get() = context.packageManager

    /** Apps installed through APKOrbit that are still on the device. */
    fun list(): List<LocalApp> = installedPackages()
        .filter { it.applicationInfo != null && it.packageName != context.packageName }
        .filter { isStoreApp(it.packageName) }
        .map { info ->
            LocalApp(
                packageName = info.packageName,
                label = info.applicationInfo!!.loadLabel(pm).toString(),
                versionName = info.versionName.orEmpty(),
                versionCode = info.longVersionCodeCompat(),
            )
        }
        .sortedBy { it.label.lowercase() }

    fun forUpdateCheck(): List<InstalledPackage> = list().map { InstalledPackage(it.packageName, it.versionCode) }

    fun versionCode(packageName: String): Long? = runCatching {
        pm.getPackageInfo(packageName, 0).longVersionCodeCompat()
    }.getOrNull()

    fun isInstalled(packageName: String): Boolean = versionCode(packageName) != null

    /** SHA-256 of the signing certificate, hex. Play uses it to serve matching splits for updates. */
    fun certificateSha256(packageName: String): String? = runCatching {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val cert = signatures?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-256").digest(cert.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    fun launchIntent(packageName: String) = pm.getLaunchIntentForPackage(packageName)

    private companion object {
        const val KEY = "packages"
    }

    private fun installedPackages(): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }

    private fun PackageInfo.longVersionCodeCompat(): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) longVersionCode else @Suppress("DEPRECATION") versionCode.toLong()
}
