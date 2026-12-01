package com.apkorbit.store.system

import android.content.Context
import android.net.Uri
import android.os.Build
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * APKOrbit updates itself from its GitHub releases: the latest release's tag (v1.2.3) is compared
 * with the installed version, and its .apk asset is downloaded and installed over this one
 * (same signing key, so it installs as an update).
 */
class SelfUpdate(private val context: Context, private val http: OkHttpClient) {

    data class Release(val version: String, val notes: String, val apkUrl: String, val apkSize: Long, val page: String) {
        /** The SHA-256 the release notes publish for the APK, if they do. */
        val sha256: String? get() = shaIn(notes)
    }

    /** The downloaded APK is not the official one: its hash or its signing key differs. */
    class VerificationFailed(message: String) : Exception(message)

    private val _available = MutableStateFlow<Release?>(null)
    /** The newer release, once found. */
    val available: StateFlow<Release?> = _available.asStateFlow()

    val currentVersion: String
        get() = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    /** Asks GitHub for the latest release; returns it if it is newer than this build. */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.github.com/repos/$REPO/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .build()
        val body = http.newCall(request).execute().use { if (it.isSuccessful) it.body.string() else null } ?: return@withContext null
        val json = Json.parseToJsonElement(body).jsonObject
        val tag = json["tag_name"]?.jsonPrimitive?.content?.removePrefix("v") ?: return@withContext null
        val asset = json["assets"]?.jsonArray?.map { it.jsonObject }
            ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true } ?: return@withContext null
        val release = Release(
            version = tag,
            notes = json["body"]?.jsonPrimitive?.content.orEmpty(),
            apkUrl = asset["browser_download_url"]!!.jsonPrimitive.content,
            apkSize = asset["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0,
            page = json["html_url"]?.jsonPrimitive?.content.orEmpty(),
        )
        (if (isNewer(release.version, currentVersion)) release else null).also { _available.value = it }
    }

    /** Release notes of [version] (its GitHub release body), or null. */
    suspend fun notesFor(version: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.github.com/repos/$REPO/releases/tags/v$version")
            .header("Accept", "application/vnd.github+json").build()
        val body = http.newCall(request).execute().use { if (it.isSuccessful) it.body.string() else null } ?: return@withContext null
        Json.parseToJsonElement(body).jsonObject["body"]?.jsonPrimitive?.content
            ?.lines()?.filterNot { it.contains("SHA-256") }?.joinToString("\n")?.trim()
    }

    /** Downloads the release's APK, reporting progress 0..1, and returns the file. */
    suspend fun download(release: Release, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "self-update/APKOrbit-${release.version}.apk").apply { parentFile?.mkdirs() }
        http.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val total = response.body.contentLength().takeIf { it > 0 } ?: release.apkSize
            var done = 0L
            response.body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        }
        try {
            verify(release, file)
        } catch (e: VerificationFailed) {
            file.delete()
            throw e
        }
        file
    }

    /**
     * Checks the APK before it is installed: its SHA-256 must match the one in the release notes,
     * and it must be signed with the same key as this build (Android would refuse it anyway, but
     * this says why instead of a vague install error).
     */
    private fun verify(release: Release, file: File) {
        release.sha256?.let { expected ->
            if (!sha256Of(file).equals(expected, ignoreCase = true)) throw VerificationFailed(context.getString(com.apkorbit.store.R.string.self_update_bad_hash))
        }
        val mine = signerOf(null)
        val theirs = signerOf(file)
        if (mine != null && theirs != mine) throw VerificationFailed(context.getString(com.apkorbit.store.R.string.self_update_bad_signer))
    }

    /** SHA-256 of the signing certificate of [apk], or of this app when null. */
    private fun signerOf(apk: File?): String? = runCatching {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        else @Suppress("DEPRECATION") android.content.pm.PackageManager.GET_SIGNATURES
        val info = if (apk == null) pm.getPackageInfo(context.packageName, flags) else pm.getPackageArchiveInfo(apk.path, flags)
        val cert = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info?.signingInfo?.apkContentsSigners?.firstOrNull()
        else @Suppress("DEPRECATION") info?.signatures?.firstOrNull()
        cert?.let { hex(java.security.MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }
    }.getOrNull()

    companion object {
        const val REPO = "TweaksDev22/APKOrbit"
        const val ISSUES = "https://github.com/$REPO/issues"

        private val SHA = Regex("SHA-256[^0-9a-fA-F]{0,12}([0-9a-fA-F]{64})")

        internal fun shaIn(notes: String): String? = SHA.find(notes)?.groupValues?.get(1)?.lowercase()

        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

        internal fun sha256Of(file: File): String {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(128 * 1024)
                while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
            }
            return hex(digest.digest())
        }

        /** "0.13.0" > "0.12.4"; non-numeric parts are ignored. */
        fun isNewer(remote: String, local: String): Boolean {
            fun parts(v: String) = v.split('.', '-').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val a = parts(remote)
            val b = parts(local)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }
                val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }

        /** A new GitHub issue, using the bug template, pre-filled with this device's details. */
        fun reportUrl(context: Context, version: String): Uri {
            val device = "APKOrbit $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}"
            return Uri.parse("https://github.com/$REPO/issues/new").buildUpon()
                .appendQueryParameter("template", "bug_report.yml")
                .appendQueryParameter("version", version)
                .appendQueryParameter("device", device)
                .build()
        }
    }
}
