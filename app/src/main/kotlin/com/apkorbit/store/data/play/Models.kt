package com.apkorbit.store.data.play

/**
 * UI-facing models. Screens never see gplayapi types directly, so a library upgrade only
 * touches [PlayMapper].
 */
@kotlinx.serialization.Serializable
data class AppSummary(
    val packageName: String,
    val name: String,
    val developer: String,
    val iconUrl: String,
    val rating: Float,
    val isFree: Boolean,
    val price: String,
)

@kotlinx.serialization.Serializable
data class AppDetails(
    val summary: AppSummary,
    val versionName: String,
    val versionCode: Long,
    val offerType: Int,
    val sizeBytes: Long,
    val downloads: String,
    val ratingCount: Long,
    val shortDescription: String,
    val description: String,
    val whatsNew: String,
    val updatedOn: String,
    val screenshots: List<String>,
    val coverUrl: String,
    val containsAds: Boolean,
    val inAppPurchases: Boolean,
    val permissions: List<String>,
    val shareUrl: String,
    /** False when Play restricts the app for this device or country: delivery would refuse it. */
    val installable: Boolean,
    /** The app's beta (testing) program, when it has one open to this account. */
    val beta: Beta? = null,
    val developerId: String = "",
    /** Count of 5,4,3,2,1-star ratings, in that order. */
    val stars: List<Long> = emptyList(),
    /** SHA-256 of the signing certificate(s) Google Play reports, hex, for fake-app detection. */
    val certificateShas: List<String> = emptyList(),
) {
    @kotlinx.serialization.Serializable
    data class Beta(val subscribed: Boolean, val email: String)
}

/** Google Play's "Data safety" section for an app. */
@kotlinx.serialization.Serializable
data class PrivacyReport(
    val collected: List<PrivacySection>,
    val shared: List<PrivacySection>,
    val security: List<String>,
    val privacyUrl: String,
)

@kotlinx.serialization.Serializable
data class PrivacySection(val title: String, val items: List<String>)

@kotlinx.serialization.Serializable
data class AppSection(
    val id: String,
    val title: String,
    val apps: List<AppSummary>,
)

/** Recently launched apps for the "New this week" shelf; [days] is the window they fell in. */
@kotlinx.serialization.Serializable
data class FreshApps(val apps: List<AppSummary>, val days: Int)

data class SearchPage(
    val apps: List<AppSummary>,
    /** Opaque; pass back to [PlayStoreRepository.searchMore]. Null when there are no more pages. */
    val next: SearchCursor?,
)

/** Wraps gplayapi's cursor so screens can hold it without importing the library. */
class SearchCursor internal constructor(internal val value: com.aurora.gplayapi.model.BundleCursor)

data class InstalledPackage(
    val packageName: String,
    val versionCode: Long,
)

data class AppUpdate(
    val app: AppSummary,
    val installedVersionCode: Long,
    val newVersionCode: Long,
    val newVersionName: String,
    val offerType: Int,
    val downloadBytes: Long,
    val changes: String,
)

data class DownloadFile(
    val name: String,
    val url: String,
    val size: Long,
    val sha256: String,
    val sha1: String,
    val kind: Kind,
    /** A delta against the installed copy, when Play offers one. */
    val patch: Patch? = null,
) {
    enum class Kind { BASE, SPLIT, OBB, OTHER }

    data class Patch(val url: String, val baseSha256: String, val baseSha1: String, val maxSize: Long, val format: Int)
}

/** The installed base APK a delta applies to. */
data class PatchBase(val path: String, val sha1: String, val sha256: String, val versionCode: Long, val derivedApkId: Int?, val frostingId: Long?)

data class Profile(
    val name: String,
    val email: String,
    val avatarUrl: String,
)

/** Failures screens can explain to the user; everything else is [Other]. */
sealed class StoreError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class NeedsAccount(feature: String) : StoreError("Needs a Google account: $feature")
    class NotPurchased(val packageName: String) : StoreError("Not purchased: $packageName")
    class NotFound : StoreError("Not found")
    class Unavailable(reason: String) : StoreError(reason)
    class RateLimited : StoreError("Rate limited")
    class SignInFailed(reason: String, cause: Throwable? = null) : StoreError(reason, cause)
    class Network(cause: Throwable) : StoreError(cause.message ?: "Network error", cause)
    class Other(cause: Throwable) : StoreError(cause.message ?: cause.toString(), cause)
}

@kotlinx.serialization.Serializable
data class UserReview(
    val id: String,
    val author: String,
    val avatarUrl: String,
    val rating: Int,
    val title: String,
    val comment: String,
    val timeMillis: Long,
    val appVersion: String,
    val reply: String,
)

data class ReviewPage(val reviews: List<UserReview>, val next: String?)

enum class ReviewFilter { ALL, NEWEST, POSITIVE, CRITICAL }

/** Google Play's top charts. */
enum class ChartKind { TOP_FREE, TOP_PAID, TOP_GROSSING, TRENDING }

@kotlinx.serialization.Serializable
data class CategoryInfo(val title: String, val imageUrl: String, val browseUrl: String)

data class DeveloperPage(
    val name: String,
    val description: String,
    val imageUrl: String,
    val coverUrl: String,
    val sections: List<AppSection>,
)
