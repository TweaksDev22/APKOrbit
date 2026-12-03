package com.apkorbit.store.security

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Finds known tracking and advertising libraries inside an app, on the device, by the class
 * names in its code (the same idea as Exodus Privacy). It only knows libraries listed here, so
 * "none found" means none of these, not a guarantee.
 */
object TrackerScanner {

    enum class Kind { ADS, ANALYTICS, CRASH, SOCIAL }

    data class Tracker(val name: String, val kind: Kind)

    /** Package prefix -> library. Kept to well-known SDKs, so a match is meaningful. */
    private val SIGNATURES: List<Pair<String, Tracker>> = listOf(
        // Advertising
        "com.google.android.gms.ads" to Tracker("Google AdMob", Kind.ADS),
        "com.google.ads" to Tracker("Google Ads", Kind.ADS),
        "com.facebook.ads" to Tracker("Facebook Audience Network", Kind.ADS),
        "com.applovin" to Tracker("AppLovin", Kind.ADS),
        "com.unity3d.ads" to Tracker("Unity Ads", Kind.ADS),
        "com.unity3d.services" to Tracker("Unity Ads", Kind.ADS),
        "com.ironsource" to Tracker("ironSource", Kind.ADS),
        "com.vungle" to Tracker("Vungle (Liftoff)", Kind.ADS),
        "com.chartboost" to Tracker("Chartboost", Kind.ADS),
        "com.adcolony" to Tracker("AdColony", Kind.ADS),
        "com.mopub" to Tracker("MoPub", Kind.ADS),
        "com.inmobi" to Tracker("InMobi", Kind.ADS),
        "com.tapjoy" to Tracker("Tapjoy", Kind.ADS),
        "com.mbridge.msdk" to Tracker("Mintegral", Kind.ADS),
        "com.bytedance.sdk.openadsdk" to Tracker("Pangle (TikTok Ads)", Kind.ADS),
        "com.startapp" to Tracker("Start.io", Kind.ADS),
        "com.smaato" to Tracker("Smaato", Kind.ADS),
        "com.fyber" to Tracker("Fyber (DT Exchange)", Kind.ADS),
        "com.my.target" to Tracker("myTarget", Kind.ADS),
        "com.yandex.mobile.ads" to Tracker("Yandex Ads", Kind.ADS),
        "com.huawei.hms.ads" to Tracker("Huawei Ads", Kind.ADS),
        "com.amazon.device.ads" to Tracker("Amazon Ads", Kind.ADS),
        "com.criteo" to Tracker("Criteo", Kind.ADS),
        "com.ogury" to Tracker("Ogury", Kind.ADS),
        // Analytics and attribution
        "com.google.firebase.analytics" to Tracker("Google Firebase Analytics", Kind.ANALYTICS),
        "com.google.android.gms.measurement" to Tracker("Google Firebase Analytics", Kind.ANALYTICS),
        "com.google.android.gms.analytics" to Tracker("Google Analytics", Kind.ANALYTICS),
        "com.facebook.appevents" to Tracker("Facebook Analytics", Kind.ANALYTICS),
        "com.appsflyer" to Tracker("AppsFlyer", Kind.ANALYTICS),
        "com.adjust.sdk" to Tracker("Adjust", Kind.ANALYTICS),
        "com.kochava" to Tracker("Kochava", Kind.ANALYTICS),
        "com.singular.sdk" to Tracker("Singular", Kind.ANALYTICS),
        "io.branch" to Tracker("Branch", Kind.ANALYTICS),
        "com.mixpanel" to Tracker("Mixpanel", Kind.ANALYTICS),
        "com.amplitude" to Tracker("Amplitude", Kind.ANALYTICS),
        "com.flurry" to Tracker("Flurry", Kind.ANALYTICS),
        "com.segment.analytics" to Tracker("Segment", Kind.ANALYTICS),
        "com.braze" to Tracker("Braze", Kind.ANALYTICS),
        "com.appboy" to Tracker("Braze", Kind.ANALYTICS),
        "com.clevertap" to Tracker("CleverTap", Kind.ANALYTICS),
        "com.moengage" to Tracker("MoEngage", Kind.ANALYTICS),
        "com.onesignal" to Tracker("OneSignal", Kind.ANALYTICS),
        "com.yandex.metrica" to Tracker("AppMetrica (Yandex)", Kind.ANALYTICS),
        "io.appmetrica" to Tracker("AppMetrica (Yandex)", Kind.ANALYTICS),
        "com.huawei.hms.analytics" to Tracker("Huawei Analytics", Kind.ANALYTICS),
        "com.umeng" to Tracker("Umeng", Kind.ANALYTICS),
        "com.microsoft.appcenter.analytics" to Tracker("App Center Analytics", Kind.ANALYTICS),
        "com.newrelic" to Tracker("New Relic", Kind.ANALYTICS),
        "com.uxcam" to Tracker("UXCam", Kind.ANALYTICS),
        "com.smartlook" to Tracker("Smartlook", Kind.ANALYTICS),
        // Crash reporting
        "com.google.firebase.crashlytics" to Tracker("Google Crashlytics", Kind.CRASH),
        "com.crashlytics" to Tracker("Google Crashlytics", Kind.CRASH),
        "io.sentry" to Tracker("Sentry", Kind.CRASH),
        "com.bugsnag" to Tracker("Bugsnag", Kind.CRASH),
        "com.instabug" to Tracker("Instabug", Kind.CRASH),
        "com.microsoft.appcenter.crashes" to Tracker("App Center Crashes", Kind.CRASH),
        "com.tencent.bugly" to Tracker("Bugly", Kind.CRASH),
        "io.embrace" to Tracker("Embrace", Kind.CRASH),
        // Sign-in and social
        "com.facebook.login" to Tracker("Facebook Login", Kind.SOCIAL),
        "com.facebook.share" to Tracker("Facebook Share", Kind.SOCIAL),
        "com.twitter.sdk" to Tracker("Twitter (X) Kit", Kind.SOCIAL),
    )

    /** Biggest code file read; anything larger is skipped rather than risk running out of memory. */
    private const val MAX_DEX = 96L * 1024 * 1024

    /** Libraries found in [apks] (the base APK and its splits), by name. */
    suspend fun scan(apks: List<File>): List<Tracker> = withContext(Dispatchers.IO) {
        val packages = HashSet<String>()
        apks.forEach { apk ->
            runCatching {
                ZipFile(apk).use { zip ->
                    zip.entries().asSequence()
                        .filter { it.name.matches(Regex("classes\\d*\\.dex")) && it.size in 1..MAX_DEX }
                        .forEach { entry -> packages += classPackages(zip.getInputStream(entry).use { it.readBytes() }) }
                }
            }
        }
        match(packages)
    }

    internal fun match(packages: Set<String>): List<Tracker> =
        SIGNATURES.filter { (prefix, _) -> packages.any { it == prefix || it.startsWith("$prefix.") } }
            .map { it.second }.distinct().sortedWith(compareBy({ it.kind }, { it.name }))

    /**
     * The packages of every class a DEX file defines or uses, read from its type list:
     * "Lcom/facebook/ads/AdView;" -> "com.facebook.ads".
     */
    internal fun classPackages(dex: ByteArray): Set<String> {
        if (dex.size < 0x70 || dex[0] != 'd'.code.toByte() || dex[1] != 'e'.code.toByte() || dex[2] != 'x'.code.toByte()) return emptySet()
        fun u32(at: Int) = (dex[at].toInt() and 0xff) or ((dex[at + 1].toInt() and 0xff) shl 8) or
            ((dex[at + 2].toInt() and 0xff) shl 16) or ((dex[at + 3].toInt() and 0xff) shl 24)
        val stringIdsOff = u32(0x3C)
        val typeIdsSize = u32(0x40)
        val typeIdsOff = u32(0x44)
        val out = HashSet<String>()
        for (i in 0 until typeIdsSize) {
            val typeAt = typeIdsOff + i * 4
            if (typeAt + 4 > dex.size) break
            val stringIndex = u32(typeAt)
            val idAt = stringIdsOff + stringIndex * 4
            if (stringIndex < 0 || idAt + 4 > dex.size) continue
            var p = u32(idAt)
            if (p < 0 || p >= dex.size) continue
            while (p < dex.size && dex[p].toInt() and 0x80 != 0) p++ // skip the ULEB128 length
            p++
            if (p >= dex.size || dex[p] != 'L'.code.toByte()) continue // only classes
            val start = p + 1
            var end = start
            var lastSlash = -1
            while (end < dex.size && dex[end] != ';'.code.toByte() && dex[end] != 0.toByte()) {
                if (dex[end] == '/'.code.toByte()) lastSlash = end
                end++
            }
            if (lastSlash > start) out += String(dex, start, lastSlash - start, Charsets.ISO_8859_1).replace('/', '.')
        }
        return out
    }
}

/**
 * Tracker results per app version, kept so an app's page shows them at once. Installed apps are
 * scanned on demand; new downloads are scanned before they are installed.
 */
class TrackerReports(private val context: Context) {
    private val prefs = context.getSharedPreferences("trackers", Context.MODE_PRIVATE)

    fun cached(packageName: String, versionCode: Long): List<TrackerScanner.Tracker>? {
        val raw = prefs.getString(packageName, null) ?: return null
        val code = raw.substringBefore('|').toLongOrNull() ?: return null
        if (code != versionCode) return null
        return raw.substringAfter('|').split(';').filter { it.isNotBlank() }.mapNotNull {
            val kind = runCatching { TrackerScanner.Kind.valueOf(it.substringBefore(':')) }.getOrNull() ?: return@mapNotNull null
            TrackerScanner.Tracker(it.substringAfter(':'), kind)
        }
    }

    fun save(packageName: String, versionCode: Long, trackers: List<TrackerScanner.Tracker>) =
        prefs.edit { putString(packageName, "$versionCode|" + trackers.joinToString(";") { "${it.kind}:${it.name}" }) }

    suspend fun scan(packageName: String, versionCode: Long, apks: List<File>): List<TrackerScanner.Tracker> =
        cached(packageName, versionCode) ?: TrackerScanner.scan(apks).also { save(packageName, versionCode, it) }

    /** The installed copy of [packageName], or null when it is not installed. */
    suspend fun scanInstalled(packageName: String): List<TrackerScanner.Tracker>? = withContext(Dispatchers.IO) {
        val info = runCatching { context.packageManager.getPackageInfo(packageName, 0) }.getOrNull() ?: return@withContext null
        val app = info.applicationInfo ?: return@withContext null
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        val apks = (listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()).map(::File)
        scan(packageName, code, apks)
    }
}
