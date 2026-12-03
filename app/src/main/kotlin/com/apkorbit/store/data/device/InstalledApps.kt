package com.apkorbit.store.data.device

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.apkorbit.store.data.play.InstalledPackage
import java.security.MessageDigest

/**
 * What is installed on the device. [deviceApps] are the user's apps (checked for updates);
 * [storeApps] are the ones that came through APKOrbit.
 *
 * Two sources are merged, because some Android environments (like 卓易通) hide part of
 * getInstalledPackages: the full package list, and every app with a launcher icon (always
 * visible thanks to the <queries> entry in the manifest).
 */
class InstalledApps(private val context: Context) {

    private val record = context.getSharedPreferences("store_apps", Context.MODE_PRIVATE)

    /** Remember that APKOrbit installed [packageName], even if the system records another installer. */
    fun markStoreApp(packageName: String) {
        val set = record.getStringSet(KEY, emptySet())!!.toMutableSet().apply { add(packageName) }
        record.edit().putStringSet(KEY, set).apply()
    }

    fun isStoreApp(packageName: String): Boolean {
        if (packageName in record.getStringSet(KEY, emptySet())!!) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val source = runCatching { pm.getInstallSourceInfo(packageName) }.getOrNull()
            if (source?.initiatingPackageName == context.packageName || source?.installingPackageName == context.packageName) return true
        } else {
            @Suppress("DEPRECATION")
            if (runCatching { pm.getInstallerPackageName(packageName) }.getOrNull() == context.packageName) return true
        }
        return false
    }

    data class LocalApp(val packageName: String, val label: String, val versionName: String, val versionCode: Long)

    private val pm: PackageManager get() = context.packageManager

    /** The user's apps: installed or updated by the user, plus anything with a launcher icon that is not a stock system app. */
    fun deviceApps(): List<LocalApp> {
        val packages = installedPackages().associateBy { it.packageName }.toMutableMap()
        launcherPackages().forEach { name ->
            if (name !in packages) packageInfo(name)?.let { packages[name] = it }
        }
        val all = packages.values.filter { it.applicationInfo != null && it.packageName != context.packageName }
        val user = all.filter { it.isUserApp() }
        // Some containers flag every app as "system"; then fall back to whatever has a launcher icon.
        val chosen = user.ifEmpty { all.filter { it.packageName in launcherPackages() } }
        return chosen.map { it.toLocal() }.sortedBy { it.label.lowercase() }
    }

    /** Apps that came through APKOrbit and are still installed. */
    fun storeApps(): List<LocalApp> = deviceApps().filter { isStoreApp(it.packageName) }

    fun forUpdateCheck(): List<InstalledPackage> = deviceApps().map { InstalledPackage(it.packageName, it.versionCode) }

    private fun PackageInfo.isUserApp(): Boolean {
        val flags = applicationInfo!!.flags
        return flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 ||
            flags and android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0 ||
            isStoreApp(packageName)
    }

    private fun PackageInfo.toLocal() = LocalApp(
        packageName = packageName,
        label = applicationInfo!!.loadLabel(pm).toString(),
        versionName = versionName.orEmpty(),
        versionCode = longVersionCodeCompat(),
    )

    private fun launcherPackages(): Set<String> {
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER)
        val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return list.mapNotNull { it.activityInfo?.packageName }.toSet()
    }

    private fun packageInfo(name: String): PackageInfo? = runCatching { pm.getPackageInfo(name, 0) }.getOrNull()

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

    /** The sensitive ("dangerous") permissions an installed app has requested, by name. */
    fun dangerousPermissions(packageName: String): List<String> = runCatching {
        val info = pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        (info.requestedPermissions?.toList() ?: emptyList()).filter { name ->
            val perm = runCatching { pm.getPermissionInfo(name, 0) }.getOrNull() ?: return@filter false
            val level = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) perm.protection
            else @Suppress("DEPRECATION") (perm.protectionLevel and android.content.pm.PermissionInfo.PROTECTION_MASK_BASE)
            level == android.content.pm.PermissionInfo.PROTECTION_DANGEROUS
        }.sorted()
    }.getOrDefault(emptyList())

    /** SHA-256 (lower-case hex) of every certificate the installed app is signed with. */
    fun certificateShas256(packageName: String): List<String> = runCatching {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        }
        signatures.orEmpty().map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }
    }.getOrDefault(emptyList())

    /**
     * Whether [packageName]'s signer matches what Google Play reports for the app:
     * true = matches, false = a different key (possibly modified or fake), null = can't tell
     * (Play gave no certificate, or the app isn't installed).
     */
    fun matchesOfficialSigner(packageName: String, playShas: List<String>): Boolean? {
        if (playShas.isEmpty()) return null
        val installed = certificateShas256(packageName)
        if (installed.isEmpty()) return null
        val official = playShas.map { it.lowercase() }.toSet()
        return installed.any { it in official }
    }

    /** The installed base APK and the ids Play needs to serve delta patches against it (hashes it: off the main thread). */
    fun patchBase(packageName: String): com.apkorbit.store.data.play.PatchBase? = runCatching {
        com.aurora.gplayapi.android.InstalledPatchBase.read(context, packageName)?.let {
            com.apkorbit.store.data.play.PatchBase(it.baseApkPath, it.baseApkSha1, it.baseApkSha256, it.versionCode, it.derivedApkId, it.frostingId)
        }
    }.getOrNull()

    /** Who installed [packageName] (package name), when Android says. */
    fun installerOf(packageName: String): String? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(packageName).let { it.initiatingPackageName ?: it.installingPackageName }
        } else {
            @Suppress("DEPRECATION") pm.getInstallerPackageName(packageName)
        }
    }.getOrNull()

    /** Apps put there by another store (Aurora, Huawei AppGallery, …), grouped by that store's name. */
    fun fromOtherStores(): Map<String, List<LocalApp>> = deviceApps()
        .mapNotNull { app ->
            val installer = installerOf(app.packageName) ?: return@mapNotNull null
            if (installer == context.packageName || installer in SYSTEM_INSTALLERS || isStoreApp(app.packageName)) return@mapNotNull null
            installer to app
        }
        .groupBy({ it.first }, { it.second })
        .mapKeys { (installer, _) -> labelOf(installer) ?: installer }

    /** Adds apps from other stores to APKOrbit's own list (they were already update-checked). */
    fun adopt(packages: List<String>) = packages.forEach(::markStoreApp)

    fun labelOf(packageName: String): String? = runCatching { pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString() }.getOrNull()

    /** Size of the app's APKs on disk (its data is not included without a special permission). */
    fun apkSize(packageName: String): Long = runCatching {
        val info = pm.getApplicationInfo(packageName, 0)
        (listOf(info.sourceDir) + (info.splitSourceDirs?.toList() ?: emptyList())).sumOf { java.io.File(it).length() }
    }.getOrDefault(0)

    data class AppInfo(val installed: Long, val updated: Long, val installer: String?, val apkBytes: Long, val versionName: String, val targetSdk: Int)

    fun info(packageName: String): AppInfo? = runCatching {
        val p = pm.getPackageInfo(packageName, 0)
        AppInfo(
            installed = p.firstInstallTime,
            updated = p.lastUpdateTime,
            installer = installerOf(packageName)?.let { labelOf(it) ?: it },
            apkBytes = apkSize(packageName),
            versionName = p.versionName.orEmpty(),
            targetSdk = p.applicationInfo?.targetSdkVersion ?: 0,
        )
    }.getOrNull()

    /** The biggest user apps, to suggest when space runs out. */
    fun largest(limit: Int = 4): List<Pair<LocalApp, Long>> =
        deviceApps().map { it to apkSize(it.packageName) }.sortedByDescending { it.second }.take(limit)

    fun launchIntent(packageName: String) = pm.getLaunchIntentForPackage(packageName)

    private companion object {
        const val KEY = "packages"
        /** Installers that are the system itself, not a store. */
        val SYSTEM_INSTALLERS = setOf(
            "com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.shell",
            "android", "com.android.vending",
        )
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
