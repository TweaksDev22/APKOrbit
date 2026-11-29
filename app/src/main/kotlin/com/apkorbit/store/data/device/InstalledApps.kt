package com.apkorbit.store.data.device

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.apkorbit.store.data.play.InstalledPackage
import java.security.MessageDigest

/** Reads what is installed on this device, for "My apps" and update checks. */
class InstalledApps(private val context: Context) {

    data class LocalApp(val packageName: String, val label: String, val versionName: String, val versionCode: Long)

    private val pm: PackageManager get() = context.packageManager

    /** User-installed apps plus updated system apps; skips APKOrbit itself. */
    fun list(): List<LocalApp> = installedPackages()
        .filter { it.applicationInfo != null && it.packageName != context.packageName }
        .filter { info ->
            val flags = info.applicationInfo!!.flags
            flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
        }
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
