package com.apkorbit.store.data.play

import com.aurora.gplayapi.PlayClient
import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.api.MyAppsType
import com.aurora.gplayapi.api.TopChartType
import com.aurora.gplayapi.model.Review
import com.aurora.gplayapi.device.DeviceProfile
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.engine.OkHttpEngine
import com.aurora.gplayapi.model.ContentType
import com.aurora.gplayapi.model.ItemFields
import com.aurora.gplayapi.model.Restriction
import com.aurora.gplayapi.session.AuthSessionSource
import com.aurora.gplayapi.session.AuthenticatedSession
import com.aurora.gplayapi.session.DefaultPlaySessions
import com.aurora.gplayapi.session.SessionFactory
import com.aurora.gplayapi.session.TokenType
import com.aurora.gplayapi.web.WebPlayClient
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * APKOrbit's single door to Google Play, built on Aurora's gplayapi 4.
 *
 * Two lanes, so the store works before anyone signs in:
 * - **Web lane** ([WebPlayClient]): home sections, search and suggestions. Needs no account.
 * - **Device lane** ([PlayClient]): details, update checks, delivery, library and paid apps,
 *   signed in with the microG account that [accounts] supplies.
 *
 * Every call runs on [Dispatchers.IO] and turns library exceptions into [StoreError].
 */
class PlayStoreRepository(
    http: OkHttpClient,
    /** Where the last good copy of lists and app pages is kept, for offline use. Null: memory only. */
    private val diskCache: java.io.File? = null,
    private val accounts: AccountSource,
    private val locale: () -> Locale = { Locale.getDefault() },
    /** The device Play is asked as; read on every session so a settings change applies at once. */
    private val device: () -> DeviceProfile = { DeviceRegistry.default },
) {
    private val engine = OkHttpEngine(http)

    // The device lane must ask in the signed-in session's own locale: gplayapi only uses an
    // account session whose locale matches, and would otherwise fall back to anonymous. After a
    // language change [refresh] re-mints the session in the new locale.
    private val sessions = DefaultPlaySessions(
        engine = engine,
        device = { device() },
        locale = { accounts.currentSession()?.locale ?: locale() },
        authenticated = AuthSessionSource { accounts.currentSession() },
    )

    private val play = PlayClient(engine, sessions)
    private val web = WebPlayClient(engine, { locale() })
    private val sessionFactory = SessionFactory(engine)

    val isSignedIn: Boolean get() = accounts.currentSession() != null

    /** The device Play is asked as right now (a live read of the lambda, for tests). */
    internal fun currentDevice(): DeviceProfile = device()

    /** Short-lived memory cache: going back to a list or an app is instant, and stays fresh. */
    private val cache = object : LinkedHashMap<String, Pair<Long, Any>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, Any>>?) = size > 120
    }

    private val _offline = kotlinx.coroutines.flow.MutableStateFlow(false)
    /** True while answers come from the saved copy because the network failed. */
    val offline: kotlinx.coroutines.flow.StateFlow<Boolean> = _offline

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, ttlMinutes: Long = 10, load: suspend () -> T): T {
        val fullKey = "${locale().toLanguageTag()}|$key"
        synchronized(cache) {
            cache[fullKey]?.let { (time, value) -> if (System.currentTimeMillis() - time < ttlMinutes * 60_000) return value as T }
        }
        // One request per key: a prefetch and the screen asking for the same app share it.
        val job = synchronized(inflight) { inflight.getOrPut(fullKey) { background.async { load() } } }
        return try {
            (job.await() as T).also {
                _offline.value = false
                synchronized(cache) { cache[fullKey] = System.currentTimeMillis() to it }
            }
        } finally {
            synchronized(inflight) { if (inflight[fullKey] === job) inflight.remove(fullKey) }
        }
    }

    private val inflight = HashMap<String, kotlinx.coroutines.Deferred<Any>>()
    private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /** Starts loading an app's page before it is opened (on press), so it opens at once. */
    fun prefetch(packageName: String) {
        background.launch { runCatching { details(packageName) } }
    }

    /**
     * Like [cached], and also keeps the last good answer on disk: when the network is down the
     * saved copy is shown instead of an error ([offline] turns true).
     */
    private suspend inline fun <reified T : Any> persisted(key: String, ttlMinutes: Long = 10, noinline load: suspend () -> T): T {
        val file = diskCache?.let { java.io.File(it, (locale().toLanguageTag() + "_" + key).replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json") }
        return try {
            cached(key, ttlMinutes, load).also { value ->
                if (file != null) withContext(Dispatchers.IO) {
                    runCatching { file.parentFile?.mkdirs(); file.writeText(json.encodeToString(kotlinx.serialization.serializer<T>(), value)) }
                }
            }
        } catch (e: StoreError.Network) {
            val saved = file?.takeIf { it.exists() }?.let { f ->
                withContext(Dispatchers.IO) { runCatching { json.decodeFromString(kotlinx.serialization.serializer<T>(), f.readText()) }.getOrNull() }
            } ?: throw e
            _offline.value = true
            saved
        }
    }

    fun forget(packageName: String) = synchronized(cache) { cache.keys.removeAll { it.endsWith("|details_$packageName") } }

    /** Bytes used by the saved offline copies. */
    fun diskCacheSize(): Long = diskCache?.walkBottomUp()?.filter { it.isFile }?.sumOf { it.length() } ?: 0

    fun clearCaches() {
        synchronized(cache) { cache.clear() }
        diskCache?.deleteRecursively()
    }

    // ---- Discover & search (web lane, no account needed) -------------------------------

    suspend fun home(type: ContentType = ContentType.APPLICATION): List<AppSection> = persisted("home_$type") { homeUncached(type) }

    private suspend fun homeUncached(type: ContentType): List<AppSection> = call {
        web.streams.categoryStream(type).clusters
            .map(PlayMapper::section)
            .filter { it.apps.isNotEmpty() }
    }

    suspend fun search(query: String): SearchPage = call {
        val bundle = web.search.results(query)
        SearchPage(
            apps = bundle.clusters.flatMap { it.apps }.map(PlayMapper::summary).distinctBy { it.packageName },
            next = bundle.next?.let(::SearchCursor),
        )
    }

    suspend fun searchMore(query: String, cursor: SearchCursor): SearchPage = call {
        val bundle = web.search.next(query, cursor.value)
        SearchPage(
            apps = bundle.clusters.flatMap { it.apps }.map(PlayMapper::summary),
            next = bundle.next?.let(::SearchCursor),
        )
    }

    suspend fun suggestions(query: String): List<String> = call {
        web.search.suggestions(query)
            .map { it.suggestedQuery.ifBlank { it.title } }
            .filter { it.isNotBlank() }
            .distinct()
    }

    // ---- Details, updates, delivery (device lane, works anonymously) ---------------------

    suspend fun details(packageName: String): AppDetails = persisted("details_$packageName", ttlMinutes = 5) {
        call { PlayMapper.details(play.apps.details(packageName)) }
    }

    /** Names and icons for packages, in one request; packages Play does not know are left out. */
    suspend fun summaries(packageNames: List<String>): Map<String, AppSummary> = call {
        if (packageNames.isEmpty()) return@call emptyMap()
        packageNames.chunked(UPDATE_BATCH).flatMap { play.apps.details(it, ItemFields.SUMMARY) }
            .associate { it.packageName to PlayMapper.summary(it) }
    }

    /**
     * One bulk request for every installed package. Play leaves out packages it does not know,
     * so the result is matched by package name, not position.
     */
    suspend fun checkUpdates(installed: List<InstalledPackage>): List<AppUpdate> = call {
        if (installed.isEmpty()) return@call emptyList()
        val byName = installed.associateBy { it.packageName }
        installed.chunked(UPDATE_BATCH).flatMap { batch ->
            play.apps.details(batch.map { it.packageName }, ItemFields.UPDATE)
        }.mapNotNull { app ->
            val local = byName[app.packageName] ?: return@mapNotNull null
            if (app.versionCode <= local.versionCode) return@mapNotNull null
            if (app.restriction != Restriction.AVAILABLE) return@mapNotNull null
            AppUpdate(
                app = PlayMapper.summary(app),
                installedVersionCode = local.versionCode,
                newVersionCode = app.versionCode,
                newVersionName = app.versionName,
                offerType = app.offerType,
                downloadBytes = app.updateDownloadSize(local.versionCode),
                changes = app.changes,
            )
        }
    }

    /**
     * The files to download for one version: base APK, splits and OBBs. For an update pass the
     * installed signing certificate's SHA-256 so Play serves splits that install over it.
     * Paid apps need the account that bought them, else [StoreError.NotPurchased].
     */
    suspend fun resolveFiles(
        packageName: String,
        versionCode: Long,
        offerType: Int,
        certificateHash: String? = null,
        base: PatchBase? = null,
    ): List<DownloadFile> = call {
        // Describing the installed copy lets Play attach small delta patches to the files it changed.
        play.delivery.resolve(
            packageName = packageName,
            versionCode = versionCode,
            offerType = offerType,
            certificateHash = certificateHash,
            installedVersionCode = base?.versionCode,
            installedDerivedApkId = base?.derivedApkId,
            installedFrostingId = base?.frostingId,
        ).map(PlayMapper::file)
    }

    // ---- Account-only features ----------------------------------------------------------

    suspend fun library(): List<AppSummary> = call {
        requireAccount("library")
        play.streams.myApps(MyAppsType.LIBRARY).apps.map(PlayMapper::summary)
    }

    suspend fun wishlist(): List<AppSummary> = call {
        requireAccount("wishlist")
        play.library.wishlist().map(PlayMapper::summary)
    }

    suspend fun addToWishlist(packageName: String) = call {
        requireAccount("wishlist")
        play.library.addToWishlist(packageName)
        Unit
    }

    suspend fun removeFromWishlist(packageName: String) = call {
        requireAccount("wishlist")
        play.library.removeFromWishlist(packageName)
        Unit
    }

    /** Join ([join] = true) or leave an app's beta program. Returns whether the account is now subscribed. */
    suspend fun setBeta(packageName: String, join: Boolean): Boolean = call {
        requireAccount("testing program")
        val status = play.apps.testingProgram(packageName, join)
        if (join) status.subscribed else !status.unsubscribed
    }

    /** Google Play's Data safety report. Uses the web lane, so it works without an account. */
    suspend fun privacy(packageName: String): PrivacyReport = call {
        PlayMapper.privacy(web.dataSafety.fetch(packageName))
    }

    // ---- Reviews (account) -----------------------------------------------------------------

    suspend fun reviews(packageName: String, filter: ReviewFilter): ReviewPage = call {
        val f = when (filter) {
            ReviewFilter.ALL -> Review.Filter.ALL
            ReviewFilter.NEWEST -> Review.Filter.NEWEST
            ReviewFilter.POSITIVE -> Review.Filter.POSITIVE
            ReviewFilter.CRITICAL -> Review.Filter.CRITICAL
        }
        PlayMapper.reviewPage(play.reviews.reviews(packageName, f))
    }

    suspend fun moreReviews(cursor: String): ReviewPage = call { PlayMapper.reviewPage(play.reviews.next(cursor)) }

    suspend fun myReview(packageName: String): UserReview? = call {
        if (!isSignedIn) return@call null
        play.reviews.userReview(packageName)?.takeIf { it.rating > 0 }?.let(PlayMapper::review)
    }

    suspend fun writeReview(packageName: String, rating: Int, title: String, comment: String): UserReview = call {
        requireAccount("reviews")
        PlayMapper.review(play.reviews.add(packageName, title, comment, rating))
    }

    suspend fun deleteReview(packageName: String) = call {
        requireAccount("reviews")
        play.reviews.delete(packageName)
    }

    // ---- Charts, categories, related, developer (web lane unless noted) ---------------------

    suspend fun chart(type: ContentType, kind: ChartKind): List<AppSummary> = persisted("chart_${type}_$kind") { chartUncached(type, kind) }

    private suspend fun chartUncached(type: ContentType, kind: ChartKind): List<AppSummary> = call {
        val chart = when (kind) {
            ChartKind.TOP_FREE -> TopChartType.TOP_SELLING_FREE
            ChartKind.TOP_PAID -> TopChartType.TOP_SELLING_PAID
            ChartKind.TOP_GROSSING -> TopChartType.TOP_GROSSING
            ChartKind.TRENDING -> TopChartType.MOVERS_SHAKERS
        }
        web.charts.cluster(type.value, chart).apps.map(PlayMapper::summary)
    }

    suspend fun categories(type: ContentType): List<CategoryInfo> = persisted("categories_$type", ttlMinutes = 60) { categoriesUncached(type) }

    private suspend fun categoriesUncached(type: ContentType): List<CategoryInfo> = call {
        web.categories.all(type).map { CategoryInfo(it.title, it.imageUrl, it.browseUrl) }
    }

    suspend fun category(browseUrl: String): List<AppSection> = call {
        web.categories.stream(browseUrl).clusters.map(PlayMapper::section).filter { it.apps.isNotEmpty() }
    }

    suspend fun related(packageName: String): List<AppSection> = persisted("related_$packageName") { relatedUncached(packageName) }

    private suspend fun relatedUncached(packageName: String): List<AppSection> = call {
        web.apps.relatedClusters(packageName).map(PlayMapper::section).filter { it.apps.isNotEmpty() }
    }

    /**
     * "New this week": Play has no list of new releases, so this looks up the launch date of the
     * apps in the trending and top charts and on the home page, newest first. Falls back to the
     * last 30 days when too few launched this week.
     */
    suspend fun fresh(type: ContentType): FreshApps = persisted("fresh_$type", ttlMinutes = 60) { freshUncached(type) }

    private suspend fun freshUncached(type: ContentType): FreshApps {
        val pool = buildList {
            runCatching { addAll(chart(type, ChartKind.TRENDING)) }
            runCatching { home(type).forEach { addAll(it.apps) } }
            runCatching { addAll(chart(type, ChartKind.TOP_FREE)) }
        }.distinctBy { it.packageName }.take(Fresh.FRESH_POOL)
        if (pool.isEmpty()) return FreshApps(emptyList(), Fresh.FRESH_DAYS)
        val launched = call {
            pool.map { it.packageName }.chunked(UPDATE_BATCH).flatMap { play.apps.details(it) }
        }.mapNotNull { a -> Fresh.launchMillis(a.releasedAt).takeIf { it > 0 }?.let { PlayMapper.summary(a) to it } }
        return Fresh.pickFresh(launched, System.currentTimeMillis())
    }


    suspend fun developer(developerId: String): DeveloperPage = call {
        val d = play.apps.developerStream(developerId)
        DeveloperPage(
            name = d.title, description = d.description, imageUrl = d.imgUrl, coverUrl = d.coverImgUrl,
            sections = d.streamBundle.clusters.map(PlayMapper::section).filter { it.apps.isNotEmpty() },
        )
    }

    suspend fun profile(): Profile? = call {
        if (!isSignedIn) return@call null
        play.profile.me()?.let { Profile(it.name, it.email, it.artwork.url) }
    }

    // ---- Sign-in (token comes from microG) ---------------------------------------------

    /**
     * Mints a Play session for a microG account. [playToken] is the OAuth token microG issued
     * for the Play scope; gplayapi uses it as given ([TokenType.AUTH]) after device checkin.
     */
    suspend fun signIn(email: String, playToken: String): StoredAccount = call {
        StoredAccount(email = email, session = mint(email, playToken, TokenType.AUTH))
    }

    /**
     * Re-checks a stored account on launch and after a language or device-profile change. When
     * Play no longer accepts the session, or it was minted for another locale or device, asks
     * microG for a fresh token via [freshToken] and mints a new one. Returns false only when Play
     * rejects the credentials outright (sign in again); when microG cannot answer silently the
     * old session is kept and the re-mint is retried on the next launch.
     */
    suspend fun refresh(account: StoredAccount, freshToken: suspend () -> String?): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val sameLocale = account.session.locale == locale()
                // validate() fails without a network call when the session's device fingerprint differs.
                val sameDevice = sessionFactory.validate(account.session, expectedDevice = device())
                if (sameLocale && sameDevice) return@withContext true
                val session = if (account.aasToken != null) {
                    mint(account.email, account.aasToken, TokenType.AAS)
                } else {
                    // microG cannot answer silently (consent needed, or a hiccup): never drop the account
                    // for that; keep the old session and try the re-mint again next launch.
                    mint(account.email, freshToken() ?: return@withContext true, TokenType.AUTH)
                }
                accounts.replaceSession(account.email, session)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: PlayException.Unauthorized) {
                false
            } catch (e: IOException) {
                true // Offline: keep the old session and try again later.
            }
        }

    private suspend fun mint(email: String, token: String, type: TokenType): AuthenticatedSession =
        sessionFactory.authenticate(
            email = email,
            token = token,
            tokenType = type,
            device = device(),
            locale = locale(),
        )

    // ---- Plumbing -----------------------------------------------------------------------

    private fun requireAccount(feature: String) {
        if (!isSignedIn) throw StoreError.NeedsAccount(feature)
    }

    private suspend fun <T> call(block: suspend () -> T): T = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: StoreError) {
            throw e
        } catch (e: Exception) {
            throw translate(e)
        }
    }

    private fun translate(e: Exception): StoreError = when (e) {
        is PlayException.RequiresAccount -> StoreError.NeedsAccount(e.message ?: "")
        is PlayException.AppNotPurchased -> StoreError.NotPurchased(e.message ?: "")
        is PlayException.NotFound, is PlayException.AppRemoved -> StoreError.NotFound()
        is PlayException.AppNotSupported -> StoreError.Unavailable(e.reason)
        is PlayException.NoFilesAvailable -> StoreError.Unavailable(e.reason)
        is PlayException.RateLimited -> StoreError.RateLimited()
        is PlayException.Unauthorized -> StoreError.SignInFailed(e.reason, e)
        is IOException -> StoreError.Network(e)
        else -> StoreError.Other(e)
    }

    private companion object {
        const val UPDATE_BATCH = 50
    }
}

/** Picks the "New this week" apps from launch times. */
internal object Fresh {
    const val FRESH_POOL = 150
    const val FRESH_DAYS = 7
    private const val FRESH_FALLBACK_DAYS = 30
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** Play gives the launch time in seconds or milliseconds depending on the endpoint. */
    internal fun launchMillis(raw: Long): Long = when {
        raw <= 0 -> 0
        raw < 100_000_000_000L -> raw * 1000
        else -> raw
    }

    /** Launched in the last week, or the last month when the week has fewer than 3; newest first. */
    internal fun pickFresh(launched: List<Pair<AppSummary, Long>>, now: Long, max: Int = 20): FreshApps {
        fun within(days: Int) = launched.filter { (_, t) -> t <= now && now - t <= days * DAY_MS }
        val week = within(FRESH_DAYS)
        val (days, list) = if (week.size >= 3) FRESH_DAYS to week else FRESH_FALLBACK_DAYS to within(FRESH_FALLBACK_DAYS)
        return FreshApps(list.sortedByDescending { it.second }.map { it.first }.take(max), days)
    }
}

/**
 * The device profile a stored settings id names: a bundled id resolves to its profile, null or an
 * id the library no longer bundles falls back to this device, never crashes.
 */
internal fun resolveDevice(id: String?): DeviceProfile =
    id?.let { runCatching { DeviceRegistry.byId(it) }.getOrNull() } ?: DeviceRegistry.default
