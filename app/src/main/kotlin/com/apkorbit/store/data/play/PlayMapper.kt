package com.apkorbit.store.data.play

import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.DataSafetyEntryType
import com.aurora.gplayapi.model.DataSafetyReport
import com.aurora.gplayapi.model.Restriction
import com.aurora.gplayapi.model.Review
import com.aurora.gplayapi.model.ReviewCluster
import com.aurora.gplayapi.model.StreamCluster

internal object PlayMapper {

    /** Play sends certificate hashes as hex or URL-safe base64; compare everything in lower-case hex. */
    private fun normalizeHex(value: String): String {
        val v = value.trim().removePrefix("sha256:").replace(":", "")
        if (v.matches(Regex("[0-9a-fA-F]+"))) return v.lowercase()
        return runCatching {
            java.util.Base64.getUrlDecoder().decode(v.trimEnd('=')).joinToString("") { "%02x".format(it) }
        }.getOrDefault(v.lowercase())
    }

    fun summary(app: App): AppSummary = AppSummary(
        packageName = app.packageName,
        name = app.displayName.ifBlank { app.packageName },
        developer = app.developerName,
        iconUrl = app.iconArtwork.url,
        rating = app.rating.average,
        isFree = app.isFree,
        price = app.price,
    )

    fun details(app: App): AppDetails = AppDetails(
        summary = summary(app),
        versionName = app.versionName,
        versionCode = app.versionCode,
        offerType = app.offerType,
        sizeBytes = app.size,
        downloads = app.downloadString,
        ratingCount = app.rating.count,
        shortDescription = app.shortDescription,
        description = app.description,
        whatsNew = app.changes,
        updatedOn = app.updatedOn,
        screenshots = app.screenshots.map { it.url }.filter { it.isNotBlank() },
        coverUrl = app.coverArtwork.url,
        containsAds = app.containsAds,
        inAppPurchases = app.inAppPurchases.isNotBlank(),
        permissions = app.permissions,
        shareUrl = app.shareUrl,
        installable = app.restriction == Restriction.AVAILABLE,
        beta = app.testingProgram?.takeIf { it.isAvailable }?.let { AppDetails.Beta(it.isSubscribed, it.email) },
        developerId = app.developerId,
        stars = with(app.rating) { listOf(fiveStar, fourStar, threeStar, twoStar, oneStar) }.takeIf { it.sum() > 0 }.orEmpty(),
        certificateShas = (app.certificateSetList.map { it.sha256 } + app.certificateHashList)
            .map { normalizeHex(it) }.filter { it.length == 64 }.distinct(),
    )

    fun review(r: Review) = UserReview(
        id = r.commentId, author = r.userName, avatarUrl = r.userPhotoUrl, rating = r.rating,
        title = r.title, comment = r.comment, timeMillis = r.timeStamp, appVersion = r.appVersion, reply = r.replyText,
    )

    fun reviewPage(cluster: ReviewCluster) = ReviewPage(cluster.reviews.map(::review), cluster.nextPageUrl.ifBlank { null })

    fun privacy(report: DataSafetyReport): PrivacyReport {
        fun sections(type: DataSafetyEntryType) = report.entries.filter { it.type == type }.flatMap { entry ->
            // An entry is a category ("Location") with the concrete data items under it.
            val groups = entry.subEntries.ifEmpty { listOf(entry) }
            groups.map { g -> PrivacySection(g.name, g.data.map { it.name }.ifEmpty { listOfNotNull(g.description.ifBlank { null }) }) }
        }.filter { it.title.isNotBlank() }
        return PrivacyReport(
            collected = sections(DataSafetyEntryType.DATA_COLLECTED),
            shared = sections(DataSafetyEntryType.DATA_SHARED),
            security = report.entries.filter { it.type == DataSafetyEntryType.SECURITY_PRACTICES }
                .flatMap { e -> e.subEntries.ifEmpty { listOf(e) } }.map { it.name }.filter { it.isNotBlank() },
            privacyUrl = report.privacyUrl,
        )
    }

    fun section(cluster: StreamCluster): AppSection = AppSection(
        id = cluster.id,
        title = cluster.title,
        apps = cluster.apps.map(::summary),
    )

    fun file(file: AppFile): DownloadFile = DownloadFile(
        name = file.name,
        url = file.url,
        size = file.size,
        sha256 = file.sha256,
        sha1 = file.sha1,
        kind = when (file.type) {
            AppFile.Type.BASE -> DownloadFile.Kind.BASE
            AppFile.Type.SPLIT -> DownloadFile.Kind.SPLIT
            AppFile.Type.OBB -> DownloadFile.Kind.OBB
            AppFile.Type.PATCH -> DownloadFile.Kind.OTHER
        },
        patch = file.patch?.takeIf { it.url.isNotBlank() }?.let {
            DownloadFile.Patch(it.url, it.baseSha256, it.baseSha1, it.maxSize, it.format)
        },
    )
}
