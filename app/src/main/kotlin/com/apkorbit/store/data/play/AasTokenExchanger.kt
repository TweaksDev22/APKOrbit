package com.apkorbit.store.data.play

import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Exchanges the short-lived `oauth_token` cookie that Google's EmbeddedSetup sign-in page sets
 * for a long-lived AAS token (`aas_et/...`), the credential gplayapi's [TokenType.AAS] expects.
 *
 * gplayapi does this internally but does not expose it, so this mirrors the same request.
 */
class AasTokenExchanger(
    private val http: OkHttpClient,
    private val url: String = "https://android.clients.google.com/auth",
) {
    suspend fun exchange(email: String, oauthToken: String, locale: Locale = Locale.getDefault()): String =
        withContext(Dispatchers.IO) {
            val body = FormBody.Builder()
                .add("Email", email)
                .add("Token", oauthToken)
                .add("service", "ac2dm")
                .add("add_account", "1")
                .add("get_accountid", "1")
                .add("ACCESS_TOKEN", "1")
                .add("callerPkg", "com.google.android.gms")
                .add("google_play_services_version", GMS_VERSION)
                .add("sdk_version", "34")
                .add("device_country", locale.country.lowercase(Locale.ROOT).ifBlank { "us" })
                .add("lang", locale.language.lowercase(Locale.ROOT).ifBlank { "en" })
                .add("droidguard_results", "null")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("app", "com.google.android.gms")
                .header("User-Agent", "GoogleAuth/1.4")
                .post(body)
                .build()
            try {
                http.newCall(request).execute().use { response ->
                    val text = response.body.string()
                    val values = parse(text)
                    // The ac2dm exchange answers with the master token under "Token".
                    values["Token"]?.takeIf { it.isNotBlank() }
                        ?: throw StoreError.SignInFailed(values["Error"] ?: "HTTP ${response.code}")
                }
            } catch (e: IOException) {
                throw StoreError.Network(e)
            }
        }

    internal companion object {
        const val GMS_VERSION = "244337038"

        /** `key=value` lines; a value may itself contain `=`. */
        fun parse(text: String): Map<String, String> = text.lineSequence()
            .mapNotNull { line ->
                val i = line.indexOf('=')
                if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
            }
            .toMap()
    }
}
