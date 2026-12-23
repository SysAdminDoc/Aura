package com.freevibe.data.repository

import com.freevibe.data.legal.ProviderMediaType
import com.freevibe.data.legal.dailyPickSources
import com.freevibe.data.legal.searchReach
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.util.rethrowIfCancelled
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.model.stableKey
import com.freevibe.data.remote.bing.BingDailyApi
import com.freevibe.data.remote.lemmy.LemmyApi
import com.freevibe.data.remote.lemmy.LemmyPost
import com.freevibe.data.remote.lemmy.LemmyPostView
import com.freevibe.data.remote.nasa.NasaApodApi
import com.freevibe.data.remote.pexels.PexelsApi
import com.freevibe.data.remote.pixabay.PixabayApi
import com.freevibe.data.remote.toWallpaper
import com.freevibe.data.remote.wallhaven.WallhavenApi
import com.freevibe.data.remote.wallhaven.WallhavenWallpaper
import com.freevibe.data.remote.wikimedia.WikimediaPotdApi
import com.freevibe.service.SourceMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import javax.net.ssl.SSLException
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random

/** Sources read page after page. The rest get a new search on every Popular page. */
private val READ_IN_ORDER = setOf(ContentSource.WIKIMEDIA, ContentSource.LEMMY, ContentSource.BING)

/**
 * Takes the sources in turn. [maxItems] cuts only the ones that get a new search next time: the next page of a
 * source that's [READ_IN_ORDER] starts where this one ended, so a picture left out here would never be seen.
 */
internal fun mergeDiscoverResults(
    results: List<SearchResult<Wallpaper>?>,
    page: Int,
    maxItems: Int = Int.MAX_VALUE,
): SearchResult<Wallpaper> {
    val bySource = results.filterNotNull().map { it.items.toMutableList() }
    val interleaved = mutableListOf<Wallpaper>()
    var rounds = 0
    while (bySource.any { it.isNotEmpty() } && interleaved.size < maxItems) {
        for (source in bySource) {
            if (source.isNotEmpty()) {
                interleaved.add(source.removeAt(0))
                if (interleaved.size >= maxItems) break
            }
        }
        rounds++
        if (rounds > 200) break
    }
    bySource.flatMapTo(interleaved) { left -> left.filter { it.source in READ_IN_ORDER } }

    val knownTotalCount = results
        .filterNotNull()
        .map { it.totalCount }
        .filter { it >= 0 }
        .sum()

    return SearchResult(
        items = interleaved,
        totalCount = when {
            knownTotalCount > 0 -> maxOf(knownTotalCount, interleaved.size)
            else -> interleaved.size
        },
        currentPage = page,
        hasMore = results.any { it?.hasMore == true },
    )
}

internal fun keepPexelsAsDiscoverEnhancement(
    results: List<SearchResult<Wallpaper>?>,
): List<SearchResult<Wallpaper>> {
    val loadedResults = results.filterNotNull()
    val hasBaseInventory = loadedResults.any { result ->
        result.items.any { it.source != ContentSource.PEXELS }
    }
    if (hasBaseInventory) return loadedResults

    return loadedResults.map { result ->
        val nonPexelsItems = result.items.filter { it.source != ContentSource.PEXELS }
        if (nonPexelsItems.size == result.items.size) {
            result
        } else {
            result.copy(
                items = nonPexelsItems,
                totalCount = nonPexelsItems.size,
                hasMore = false,
            )
        }
    }
}

/** A Lemmy community nobody posts to any more. */
private class QuietCommunityException(newest: Instant?) : Exception(
    if (newest == null) "No posts" else "No posts since ${newest.toString().substringBefore('T')}",
)

/** Lemmy's older servers leave the time zone off. Theirs is UTC as well. */
private fun LemmyPost.publishedAt(): Instant? =
    runCatching { Instant.parse(if (published.endsWith("Z")) published else "${published}Z") }.getOrNull()

/** Wallhaven writes UTC times with a space in the middle and no zone. */
private fun WallhavenWallpaper.uploadedAt(): Instant? =
    runCatching { Instant.parse("${createdAt.trim().replace(' ', 'T')}Z") }.getOrNull()

private val WIKIMEDIA_RESIZED_PREFIX = Regex("""^\d+px-""")

/**
 * Tells one daily pick from another. Wikipedia's picture of the day and Commons give the same photo
 * different ids, so a Wikimedia picture goes by its file name.
 */
fun Wallpaper.dailyPickKey(): String {
    if (source != ContentSource.WIKIMEDIA) return stableKey()
    val fileName = fullUrl.substringBefore('?').substringAfterLast('/')
    return "${source.name}::${fileName.replace(WIKIMEDIA_RESIZED_PREFIX, "")}"
}

/** One place to look for the picture of the day, and the name [SourceMetrics] knows it by. */
private class DailyRead(val metric: String, val pictures: suspend () -> SearchResult<Wallpaper>)

internal fun shouldRetryBingHost(error: Throwable): Boolean = when (error) {
    is UnknownHostException,
    is ConnectException,
    is SocketTimeoutException,
    is SSLException,
    -> true
    else -> false
}

private const val DISCOVER_PER_SOURCE_TIMEOUT_MS = 4_500L
private const val DISCOVER_SECONDARY_SOURCE_BUDGET_MS = 1_200L
private const val SEARCH_PER_SOURCE_TIMEOUT_MS = 8_000L
private const val SAVED_ANSWER_TIMEOUT_MS = 500L
private const val DISCOVER_PAGE_SIZE = 60
private const val NEWEST_PAGE_SIZE = 30
private val LEMMY_QUIET_AFTER: Duration = Duration.ofDays(60)
private const val PIXABAY_MAX_BACKOFF_SECONDS = 24 * 60 * 60L
private const val SOURCE_APOD = "nasa_apod"
private const val SOURCE_WIKI_POTD = "wiki_potd"
private const val SOURCE_COMMONS = "commons"
private const val SOURCE_LEMMY = "lemmy"
private const val SOURCE_BING = "bing"
private const val SOURCE_DISCOVER = "discover"
private const val SOURCE_PEXELS = "pexels"
private const val SOURCE_PIXABAY = "pixabay"
private const val SOURCE_WALLHAVEN = "wallhaven"

/** How long the feed or search asking a source waits for it. Not set when one source is all there is to wait for. */
private class AnswerLimit(val ms: Long) : AbstractCoroutineContextElement(AnswerLimit) {
    companion object Key : CoroutineContext.Key<AnswerLimit>
}

private val COMMONS_FEATURED = listOf("Category:Featured pictures on Wikimedia Commons")

/** Photos a Commons reviewer passed on sharpness, light and size. A new batch goes in every day. */
private val COMMONS_QUALITY = listOf("Category:Quality images")

private val DISCOVER_THEME_QUERIES = listOf(
    "minimal dark",
    "cinematic nature",
    "neon city night",
    "space galaxy",
    "abstract gradient",
    "ocean underwater",
    "mountain fog",
    "anime scenery",
    "architecture geometry",
    "flowers macro",
    "rain window",
    "desert dunes",
)

internal fun discoverThemeForPage(page: Int): String =
    DISCOVER_THEME_QUERIES[(page - 1).coerceAtLeast(0) % DISCOVER_THEME_QUERIES.size]

/**
 * Each rotating theme gets page one before any theme advances to page two. Passing
 * the global feed page directly to every provider made page 40 request page 40 of a
 * query that had only appeared a few times, which prematurely exhausted otherwise
 * deep catalogs.
 */
internal fun discoverSourcePageForPage(page: Int): Int =
    ((page - 1).coerceAtLeast(0) / DISCOVER_THEME_QUERIES.size) + 1

/** The onboarding styles as searches. Wallhaven only finds pictures with every word, so these stay short. */
private val STYLE_QUERIES = mapOf(
    "minimal" to "minimal clean",
    "amoled" to "dark background",
    "nature" to "nature landscape",
    "space" to "space galaxy",
    "anime" to "anime art",
    "abstract" to "abstract colorful",
    "neon" to "neon cyberpunk",
    "city" to "city urban",
    "gradient" to "gradient colorful",
    "dark" to "dark night",
)

/** One of the user's styles for a feed page and the page of its results to ask for, taking the styles in turn. */
internal fun styleQueryForPage(styles: List<String>, page: Int): Pair<String, Int>? {
    val queries = styles.mapNotNull { STYLE_QUERIES[it] }.distinct()
    if (queries.isEmpty()) return null
    val index = (page - 1).coerceAtLeast(0)
    return queries[index % queries.size] to index / queries.size + 1
}

/** Nothing on Wallhaven is tagged "amoled", so that one word would empty any search it's in. */
internal fun wallhavenWords(query: String): String = query.replace(AMOLED_WORD, "dark background")

private val AMOLED_WORD = Regex("\\b(?:amoled|oled)\\b", RegexOption.IGNORE_CASE)

/** What a search found, the sources that were asked, and the ones that failed. */
data class WallpaperSearch(
    val result: SearchResult<Wallpaper>,
    /** Empty when no switched-on source can answer these words. */
    val asked: Set<ContentSource>,
    val failures: Map<ContentSource, Exception> = emptyMap(),
)

/**
 * Wallhaven purity bitfield: bit0=SFW, bit1=Sketchy, bit2=NSFW (string of three '0'/'1').
 * Wallhaven enforces: any non-SFW request requires an authenticated API key. Without a
 * key the user's sketchy/nsfw opt-ins are coerced to SFW-only — the API would reject
 * "110"/"111" without auth and we'd serve no wallpapers.
 *
 * Visible for unit testing.
 */
internal fun computeWallhavenPurity(
    hasApiKey: Boolean,
    sketchyOptIn: Boolean,
    nsfwOptIn: Boolean,
): String {
    if (!hasApiKey) return "100"
    return when {
        nsfwOptIn -> "111" // user wants everything: SFW + Sketchy + NSFW
        sketchyOptIn -> "110" // sketchy but stay clear of explicit nudity
        else -> "100" // SFW only
    }
}

internal fun pixabayRateLimitBackoffMillis(error: Throwable): Long? {
    val response = (error as? HttpException)?.response() ?: return null
    if (response.code() != 429) return null
    val headers = response.headers()
    val seconds = headers["Retry-After"]?.toLongOrNull()
        ?: headers["X-RateLimit-Reset"]?.toLongOrNull()
        ?: return null
    return seconds
        .coerceAtLeast(1L)
        .coerceAtMost(PIXABAY_MAX_BACKOFF_SECONDS)
        .times(1_000L)
}

@Singleton
class WallpaperRepository @Inject constructor(
    private val wallhavenApi: WallhavenApi,
    private val bingApi: BingDailyApi,
    private val nasaApodApi: NasaApodApi,
    private val wikimediaPotdApi: WikimediaPotdApi,
    private val commons: CommonsRepository,
    private val lemmyApi: LemmyApi,
    private val pixabayApi: PixabayApi,
    private val pexelsApi: PexelsApi,
    private val cacheManager: WallpaperCacheManager,
    private val prefs: PreferencesManager,
    private val sourceMetrics: SourceMetrics,
) {
    @Volatile
    private var pixabayRateLimitedUntilMs: Long = 0L

    private val newestLock = Mutex()
    private var newestFeed: NewestFeed? = null

    /** Whether a Lemmy community had gone quiet when its first page was last read. */
    private val quietLemmyCommunities: MutableMap<String, Boolean> = ConcurrentHashMap()

    private suspend fun wallhavenApiKey(): String = prefs.wallhavenApiKey.first()
    private suspend fun pixabayApiKey(): String = prefs.pixabayApiKey.first()
    private suspend fun pexelsApiKey(): String = prefs.pexelsApiKey.first()
    private suspend fun wallhavenProviderEnabled(): Boolean = prefs.wallhavenProviderEnabled.first()
    private suspend fun bingProviderEnabled(): Boolean = prefs.bingProviderEnabled.first()
    private suspend fun wikimediaProviderEnabled(): Boolean = prefs.wikimediaProviderEnabled.first()
    private suspend fun nasaProviderEnabled(): Boolean = prefs.nasaProviderEnabled.first()
    private suspend fun pixabayProviderEnabled(): Boolean = prefs.pixabayProviderEnabled.first()
    private suspend fun pexelsProviderEnabled(): Boolean = prefs.pexelsProviderEnabled.first()

    private suspend fun wallhavenPurity(): String =
        computeWallhavenPurity(
            hasApiKey = wallhavenApiKey().isNotBlank(),
            sketchyOptIn = prefs.showSketchyContent.first(),
            nsfwOptIn = prefs.showNsfwContent.first(),
        )

    private suspend fun wallhavenMinRes(): String = prefs.preferredResolution.first()

    // -- Wallhaven (toplist by default) --

    suspend fun getWallhaven(
        query: String = "",
        page: Int = 1,
        topRange: String = "1M",
    ): SearchResult<Wallpaper> {
        if (!wallhavenProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_WALLHAVEN)
            return emptySourceResult(page)
        }
        val cacheKey = if (query.isBlank()) {
            "wallhaven_toplist_${topRange}_$page"
        } else {
            "wallhaven_search_${query.hashCode()}_$page"
        }
        return withCacheFallback(cacheKey, ContentSource.WALLHAVEN) {
            sourceMetrics.measure(SOURCE_WALLHAVEN) {
                val response = wallhavenApi.search(
                    query = wallhavenWords(query),
                    sorting = if (query.isBlank()) "toplist" else "relevance",
                    topRange = topRange,
                    categories = "111",
                    purity = wallhavenPurity(),
                    minResolution = wallhavenMinRes(),
                    page = page,
                    apiKey = wallhavenApiKey(),
                )
                SearchResult(
                    items = response.data.map { it.toWallpaper() },
                    totalCount = response.meta.total,
                    currentPage = response.meta.currentPage,
                    hasMore = response.meta.currentPage < response.meta.lastPage,
                )
            }
        }
    }

    suspend fun searchWallhaven(query: String, page: Int = 1) =
        getWallhaven(query = query, page = page)

    /** Find wallpapers similar to a Wallhaven wallpaper by its ID (uses like: syntax) */
    suspend fun findSimilar(wallhavenId: String, page: Int = 1): SearchResult<Wallpaper> =
        getWallhaven(query = "like:$wallhavenId", page = page)

    /** Get random wallpapers from Wallhaven */
    suspend fun getRandomWallhaven(): SearchResult<Wallpaper> {
        if (!wallhavenProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_WALLHAVEN)
            return emptySourceResult(1)
        }
        return sourceMetrics.measure(SOURCE_WALLHAVEN) {
            val apiKey = wallhavenApiKey()
            val response = wallhavenApi.search(
                sorting = "random",
                categories = "111",
                purity = wallhavenPurity(),
                minResolution = wallhavenMinRes(),
                apiKey = apiKey,
            )
            SearchResult(
                items = response.data.map { it.toWallpaper() },
                totalCount = response.meta.total,
                currentPage = 1,
                hasMore = true,
            )
        }
    }

    /**
     * Asks every switched-on source the registry lets search. A source that fails is reported next to what the
     * others found, never in place of it.
     */
    suspend fun searchAll(query: String, page: Int = 1): WallpaperSearch = supervisorScope {
        val attempts = prefs.providerSetup.first().searchReach(ProviderMediaType.WALLPAPER).sources
            .mapNotNull { source -> searchRequest(source, query, page)?.let { source to it } }
            .map { (source, request) -> source to async { attemptWithin(SEARCH_PER_SOURCE_TIMEOUT_MS, request) } }
            .associate { (source, attempt) -> source to attempt.await() }
        WallpaperSearch(
            result = mergeDiscoverResults(attempts.values.map { it.getOrNull() }, page),
            asked = attempts.keys,
            failures = buildMap {
                attempts.forEach { (source, attempt) -> (attempt.exceptionOrNull() as? Exception)?.let { put(source, it) } }
            },
        )
    }

    /** Null when [source] has no way to look for these words. */
    private fun searchRequest(
        source: ContentSource,
        query: String,
        page: Int,
    ): (suspend () -> SearchResult<Wallpaper>)? = when (source) {
        ContentSource.WIKIMEDIA -> {
            val categories = commonsCategoriesFor(query)
            val cacheKey = "commons_search_${categories.hashCode()}_$page"
            if (categories.isEmpty()) null else suspend { getCommonsPictures(cacheKey, categories, page) }
        }
        ContentSource.WALLHAVEN -> suspend { getWallhaven(query = query, page = page) }
        ContentSource.PEXELS -> suspend { getPexels(query = query, page = page) }
        ContentSource.PIXABAY -> suspend { getPixabay(query = query, page = page) }
        else -> null
    }

    // -- Newest --

    /**
     * What Commons and Wallhaven added last, as one feed by date. Page one starts it over, and each later page goes
     * on from the last one. A source that's off is left out.
     */
    suspend fun getNewest(page: Int = 1): SearchResult<Wallpaper> = newestLock.withLock {
        val feed = newestFeed.takeIf { page > 1 } ?: startNewestFeed().also { newestFeed = it }
        val pictures = try {
            feed.next(NEWEST_PAGE_SIZE)
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            // Saved pictures only stand in for the first page. Further down they'd be out of order.
            val saved = if (page == 1) savedNewest() else emptyList()
            if (saved.isEmpty()) throw e
            return@withLock cachedSourceResult(saved, page)
        }
        if (pictures.isNotEmpty()) cacheManager.cache("newest_$page", pictures)
        SearchResult(items = pictures, totalCount = pictures.size, currentPage = page, hasMore = feed.hasMore)
    }

    private suspend fun startNewestFeed(): NewestFeed {
        val sources: List<suspend (Int) -> SearchResult<DatedWallpaper>> =
            listOf(::newCommonsPictures, ::newWallhavenPictures)
        // With one source on there's nothing else to show, so it gets as long as it needs.
        val bothOn = wikimediaProviderEnabled() && wallhavenProviderEnabled()
        return NewestFeed(if (bothOn) sources.map(::answeringInTime) else sources)
    }

    private fun answeringInTime(
        read: suspend (Int) -> SearchResult<DatedWallpaper>,
    ): suspend (Int) -> SearchResult<DatedWallpaper> = { page ->
        withTimeoutOrNull(DISCOVER_PER_SOURCE_TIMEOUT_MS) { read(page) }
            ?: throw SocketTimeoutException("No answer in time")
    }

    private suspend fun newCommonsPictures(page: Int): SearchResult<DatedWallpaper> {
        if (!wikimediaProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_COMMONS)
            return SearchResult(emptyList(), totalCount = 0, currentPage = page, hasMore = false)
        }
        return sourceMetrics.measure(SOURCE_COMMONS) { commons.getDatedPictures(COMMONS_QUALITY, page) }
    }

    private suspend fun newWallhavenPictures(page: Int): SearchResult<DatedWallpaper> {
        if (!wallhavenProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_WALLHAVEN)
            return SearchResult(emptyList(), totalCount = 0, currentPage = page, hasMore = false)
        }
        return sourceMetrics.measure(SOURCE_WALLHAVEN) {
            val response = wallhavenApi.search(
                sorting = "date_added",
                categories = "111",
                purity = wallhavenPurity(),
                minResolution = wallhavenMinRes(),
                page = page,
                apiKey = wallhavenApiKey(),
            )
            SearchResult(
                items = response.data.map { DatedWallpaper(it.toWallpaper(), it.uploadedAt()) },
                totalCount = response.meta.total,
                currentPage = response.meta.currentPage,
                hasMore = response.meta.currentPage < response.meta.lastPage,
            )
        }
    }

    /** The first page as it was last seen, without the sources that have been switched off since. */
    private suspend fun savedNewest(): List<Wallpaper> {
        val off = buildSet {
            if (!wikimediaProviderEnabled()) add(ContentSource.WIKIMEDIA)
            if (!wallhavenProviderEnabled()) add(ContentSource.WALLHAVEN)
        }
        return cacheManager.getStaleCached("newest_1").orEmpty().filterNot { it.source in off }
    }

    // -- Wallhaven color search --

    /** Wallhaven only accepts these specific hex colors */
    private val wallhavenColors = listOf(
        0x660000, 0x990000, 0xcc0000, 0xcc3333, 0xea4c88,
        0x993399, 0x663399, 0x333399, 0x0066cc, 0x0099cc,
        0x66cccc, 0x77cc33, 0x669900, 0x336600, 0x666600,
        0x999900, 0xcccc33, 0xffff00, 0xffcc33, 0xff9900,
        0xff6600, 0xcc6633, 0x996633, 0x663300, 0x000000,
        0x999999, 0xcccccc, 0xffffff, 0x424153,
    )

    /** Map an arbitrary hex color to the nearest Wallhaven-supported color */
    private fun nearestWallhavenColor(hex: String): String {
        val rgb = hex.removePrefix("#").lowercase(java.util.Locale.ROOT).let {
            runCatching { it.toInt(16) }.getOrDefault(0)
        }
        val r1 = (rgb shr 16) and 0xFF
        val g1 = (rgb shr 8) and 0xFF
        val b1 = rgb and 0xFF
        val nearest = wallhavenColors.minBy { c ->
            val r2 = (c shr 16) and 0xFF
            val g2 = (c shr 8) and 0xFF
            val b2 = c and 0xFF
            (r1 - r2) * (r1 - r2) + (g1 - g2) * (g1 - g2) + (b1 - b2) * (b1 - b2)
        }
        return String.format(java.util.Locale.ROOT, "%06x", nearest)
    }

    suspend fun searchByColor(color: String, page: Int = 1): SearchResult<Wallpaper> {
        if (!wallhavenProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_WALLHAVEN)
            return emptySourceResult(page)
        }
        val mapped = nearestWallhavenColor(color)
        return withCacheFallback("wallhaven_color_${mapped}_$page", ContentSource.WALLHAVEN) {
            sourceMetrics.measure(SOURCE_WALLHAVEN) {
                val response = wallhavenApi.search(
                    query = "",
                    sorting = "relevance",
                    categories = "111",
                    purity = wallhavenPurity(),
                    page = page,
                    apiKey = wallhavenApiKey(),
                    colors = mapped,
                )
                SearchResult(
                    items = response.data.map { it.toWallpaper() },
                    totalCount = response.meta.total,
                    currentPage = response.meta.currentPage,
                    hasMore = response.meta.currentPage < response.meta.lastPage,
                )
            }
        }
    }

    // -- Bing Daily --

    suspend fun getBingDaily(page: Int = 1): SearchResult<Wallpaper> {
        if (!bingProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_BING)
            return emptySourceResult(page)
        }
        return withCacheFallback("bing_$page", ContentSource.BING) {
            sourceMetrics.measure(SOURCE_BING) {
                val marketsCount = BingDailyApi.MARKETS.size
                val idx = (page - 1) / marketsCount
                val marketIndex = (page - 1) % marketsCount
                val market = BingDailyApi.MARKETS[marketIndex]
                val (response, workingBaseUrl) = fetchBingImages(
                    idx = (idx * 8).coerceAtMost(7),
                    market = market,
                )
                SearchResult(
                    items = response.images.map { it.toWallpaper(workingBaseUrl) },
                    totalCount = marketsCount * 8,
                    currentPage = page,
                    hasMore = page < marketsCount,
                )
            }
        }
    }

    // -- NASA picture of the day --

    /** The newest picture. On a day with a video that's the day before's. */
    suspend fun getNasaApod(): Wallpaper? {
        if (!nasaProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_APOD)
            return null
        }
        return try {
            sourceMetrics.measure(SOURCE_APOD) {
                val cached = cacheManager.getCached("nasa_apod_today", ContentSource.NASA)
                if (!cached.isNullOrEmpty()) return@measure cached.first()
                val wallpaper = nasaPictures(page = 1).firstOrNull() ?: return@measure null
                cacheManager.cache("nasa_apod_today", listOf(wallpaper))
                wallpaper
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    /** A handful of past pictures from a random spot in NASA's archive. */
    suspend fun getNasaApodRandom(random: Random = Random.Default): SearchResult<Wallpaper> {
        if (!nasaProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_APOD)
            return emptySourceResult(1)
        }
        return try {
            sourceMetrics.measure(SOURCE_APOD) {
                val wallpapers = nasaPictures(page = random.nextInt(2, NasaApodApi.HISTORY_PAGES + 1))
                SearchResult(
                    items = wallpapers,
                    totalCount = wallpapers.size,
                    currentPage = 1,
                    hasMore = false,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptySourceResult(1)
        }
    }

    private suspend fun nasaPictures(page: Int): List<Wallpaper> {
        val entries = withTimeoutOrNull(8_000L) { nasaApodApi.getEntries(page = page) }
            ?: throw SocketTimeoutException("NASA APOD request timed out")
        return entries.mapNotNull { it.toWallpaper() }
    }

    // -- Wikimedia Commons --

    /** Commons' reviewed best photos, newest first. */
    suspend fun getCommonsFeatured(page: Int = 1): SearchResult<Wallpaper> =
        getCommonsPictures("commons_featured_$page", COMMONS_FEATURED, page)

    private suspend fun getCommonsPictures(
        cacheKey: String,
        categories: List<String>,
        page: Int,
    ): SearchResult<Wallpaper> {
        if (!wikimediaProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_COMMONS)
            return emptySourceResult(page)
        }
        return withCacheFallback(cacheKey, ContentSource.WIKIMEDIA) {
            sourceMetrics.measure(SOURCE_COMMONS) { commons.getPictures(categories, page) }
        }
    }

    suspend fun getWikipediaPotd(): Wallpaper? {
        if (!wikimediaProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_WIKI_POTD)
            return null
        }
        return try {
            sourceMetrics.measure(SOURCE_WIKI_POTD) {
                // The en-featured feed keys entries by UTC date; a device-local date can
                // 404 for hours each morning in UTC+ timezones.
                val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
                val year = String.format(Locale.ROOT, "%04d", cal.get(Calendar.YEAR))
                val month = String.format(Locale.ROOT, "%02d", cal.get(Calendar.MONTH) + 1)
                val day = String.format(Locale.ROOT, "%02d", cal.get(Calendar.DAY_OF_MONTH))
                // Saved under its date, so a copy from last night isn't taken for today's.
                val cacheKey = "wiki_potd_$year-$month-$day"
                val cached = cacheManager.getCached(cacheKey, ContentSource.WIKIMEDIA)
                if (!cached.isNullOrEmpty()) return@measure cached.first()
                val response = withTimeoutOrNull(8_000L) {
                    wikimediaPotdApi.getFeatured(year, month, day)
                } ?: throw SocketTimeoutException("Wikipedia POTD request timed out")
                val wallpaper = response.image?.toWallpaper("$year-$month-$day")
                    ?: return@measure null
                cacheManager.cache(cacheKey, listOf(wallpaper))
                wallpaper
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            null
        }
    }

    suspend fun getLemmyWallpapers(page: Int = 1): SearchResult<Wallpaper> {
        return try {
            withCacheFallback("lemmy_new_$page", ContentSource.LEMMY) {
                sourceMetrics.measure(SOURCE_LEMMY) { readLemmyCommunities(page) }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptySourceResult(page)
        }
    }

    private suspend fun readLemmyCommunities(page: Int): SearchResult<Wallpaper> = coroutineScope {
        val failures = ConcurrentLinkedQueue<Exception>()
        val posts = LemmyApi.COMMUNITIES.map { community ->
            async {
                try {
                    newLemmyPosts(community, page)
                } catch (e: Exception) {
                    e.rethrowIfCancelled()
                    sourceMetrics.recordFailure(community, e)
                    failures.add(e)
                    emptyList()
                }
            }
        }.awaitAll()
        if (posts.all { it.isEmpty() }) failures.peek()?.let { throw it }
        val merged = mergeDiscoverResults(
            results = posts.map { newest ->
                val pictures = newest.mapNotNull { it.toWallpaper() }
                // Paging goes by the posts sent, since a full page can hold links and text posts.
                SearchResult(pictures, pictures.size, page, hasMore = newest.size >= LemmyApi.PAGE_SIZE)
            },
            page = page,
        )
        merged.copy(items = merged.items.distinctBy { it.fullUrl })
    }

    /**
     * One page of a community, newest first, or nothing once its newest post is older than
     * [LEMMY_QUIET_AFTER]. The first page decides that, so a later page asks for it when it hasn't been
     * read yet. Source diagnostics list each community under its own name.
     */
    private suspend fun newLemmyPosts(community: String, page: Int): List<LemmyPostView> {
        val startedAt = System.currentTimeMillis()
        val firstPage = if (page == 1 || community !in quietLemmyCommunities) lemmyPosts(community, page = 1) else null
        if (firstPage != null) {
            // A pinned post comes first whatever its age, so the first one isn't always the newest.
            val newest = firstPage.mapNotNull { it.post.publishedAt() }.maxOrNull()
            val quiet = firstPage.isEmpty() ||
                newest != null && newest < Instant.now().minus(LEMMY_QUIET_AFTER)
            quietLemmyCommunities[community] = quiet
            if (quiet) sourceMetrics.recordFailure(community, QuietCommunityException(newest))
        }
        if (quietLemmyCommunities[community] == true) return emptyList()
        val posts = if (page == 1) firstPage.orEmpty() else lemmyPosts(community, page)
        sourceMetrics.recordSuccess(community, System.currentTimeMillis() - startedAt)
        return posts
    }

    private suspend fun lemmyPosts(community: String, page: Int): List<LemmyPostView> =
        withTimeoutOrNull(8_000L) { lemmyApi.getPosts(communityName = community, page = page) }?.posts
            ?: throw SocketTimeoutException("Lemmy request timed out")

    /**
     * Today's picture from the first daily source that's switched on and has one. A source that keeps
     * failing is asked last. [notAgain] is the [dailyPickKey] of a picture to pass over.
     */
    suspend fun getWallpaperOfTheDay(notAgain: String? = null): Wallpaper? {
        val reads = prefs.providerSetup.first().dailyPickSources()
            .flatMap(::dailyReads)
            .sortedBy { sourceMetrics.isDegraded(it.metric) }
        for (read in reads) {
            attemptWithin(SEARCH_PER_SOURCE_TIMEOUT_MS, read.pictures).getOrNull()
                ?.items
                ?.firstOrNull { it.dailyPickKey() != notAgain }
                ?.let { return it }
        }
        return null
    }

    private fun dailyReads(source: ContentSource): List<DailyRead> = when (source) {
        ContentSource.WIKIMEDIA -> listOf(
            DailyRead(SOURCE_WIKI_POTD) { cachedSourceResult(listOfNotNull(getWikipediaPotd()), page = 1) },
            DailyRead(SOURCE_COMMONS) { getCommonsFeatured() },
        )
        ContentSource.NASA -> listOf(
            DailyRead(SOURCE_APOD) { cachedSourceResult(listOfNotNull(getNasaApod()), page = 1) },
        )
        ContentSource.BING -> listOf(DailyRead(SOURCE_BING) { getBingDaily(page = 1) })
        ContentSource.WALLHAVEN -> listOf(DailyRead(SOURCE_WALLHAVEN) { getWallhaven(page = 1, topRange = "1d") })
        else -> emptyList()
    }

    // -- Pixabay --

    suspend fun getPixabay(page: Int = 1, query: String = ""): SearchResult<Wallpaper> {
        if (!pixabayProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_PIXABAY)
            return emptySourceResult(page)
        }
        val key = pixabayApiKey()
        if (key.isBlank()) return emptySourceResult(page)
        val cacheKey = "pixabay_${query.hashCode()}_$page"
        val fresh = cacheManager.getCached(cacheKey, ContentSource.PIXABAY)
        if (!fresh.isNullOrEmpty()) return cachedSourceResult(fresh, page)
        if (System.currentTimeMillis() < pixabayRateLimitedUntilMs) {
            val stale = cacheManager.getStaleCached(cacheKey)
            return if (!stale.isNullOrEmpty()) cachedSourceResult(stale, page) else emptySourceResult(page)
        }
        return try {
            sourceMetrics.measure(SOURCE_PIXABAY) {
                val response = pixabayApi.searchPhotos(
                    apiKey = key,
                    query = query.ifBlank { "wallpaper" },
                    page = page,
                    editorsChoice = query.isBlank(),
                )
                SearchResult(
                    items = response.hits.map { it.toWallpaper() },
                    totalCount = response.totalHits,
                    currentPage = page,
                    hasMore = page * 30 < response.totalHits,
                )
                    .also { result ->
                        if (result.items.isNotEmpty()) {
                            cacheManager.cache(cacheKey, result.items)
                        }
                    }
            }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            pixabayRateLimitBackoffMillis(e)?.let { backoff ->
                pixabayRateLimitedUntilMs = maxOf(pixabayRateLimitedUntilMs, System.currentTimeMillis() + backoff)
            }
            val stale = cacheManager.getStaleCached(cacheKey)
            if (!stale.isNullOrEmpty()) cachedSourceResult(stale, page) else throw e
        }
    }

    suspend fun searchPixabay(query: String, page: Int = 1) =
        getPixabay(page = page, query = query)

    // -- Pexels curated photos --

    suspend fun getPexelsCurated(page: Int = 1): SearchResult<Wallpaper> {
        if (!pexelsProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_PEXELS)
            return emptySourceResult(page)
        }
        val key = pexelsApiKey()
        if (key.isBlank()) return emptySourceResult(page)
        return withCacheFallback("pexels_curated_$page", ContentSource.PEXELS) {
            sourceMetrics.measure(SOURCE_PEXELS) {
                val response = pexelsApi.curatedPhotos(apiKey = key, page = page)
                SearchResult(
                    items = response.photos.map { photo ->
                        Wallpaper(
                            id = "px_${photo.id}",
                            source = ContentSource.PEXELS,
                            thumbnailUrl = photo.src.medium,
                            fullUrl = photo.src.original,
                            width = photo.width,
                            height = photo.height,
                            sourcePageUrl = photo.url,
                            uploaderName = photo.photographer,
                        )
                    },
                    totalCount = response.totalResults,
                    currentPage = response.page,
                    hasMore = response.nextPage != null,
                )
            }
        }
    }

    suspend fun getPexels(page: Int = 1, query: String = ""): SearchResult<Wallpaper> {
        if (!pexelsProviderEnabled()) {
            sourceMetrics.recordDisabled(SOURCE_PEXELS)
            return emptySourceResult(page)
        }
        val key = pexelsApiKey()
        if (key.isBlank()) return emptySourceResult(page)
        return withCacheFallback("pexels_${query.hashCode()}_$page", ContentSource.PEXELS) {
            sourceMetrics.measure(SOURCE_PEXELS) {
                val response = pexelsApi.searchPhotos(
                    apiKey = key,
                    query = query.ifBlank { "wallpaper" },
                    page = page,
                )
                SearchResult(
                    items = response.photos.map { photo ->
                        Wallpaper(
                            id = "px_${photo.id}",
                            source = ContentSource.PEXELS,
                            thumbnailUrl = photo.src.medium,
                            fullUrl = photo.src.original,
                            width = photo.width,
                            height = photo.height,
                            sourcePageUrl = photo.url,
                            uploaderName = photo.photographer,
                        )
                    },
                    totalCount = response.totalResults,
                    currentPage = response.page,
                    hasMore = response.nextPage != null,
                )
            }
        }
    }

    // -- Discover feed (mixed from ALL sources for diversity) --

    /** Return cached discover results if available (instant, no network) */
    suspend fun getCachedDiscover(page: Int = 1): List<Wallpaper>? {
        return cacheManager.getStaleCached("discover_secondary_v2_$page")
            ?: cacheManager.getStaleCached("discover_$page")
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun getDiscover(page: Int = 1, userStyles: List<String> = emptyList()): SearchResult<Wallpaper> =
        sourceMetrics.measure(SOURCE_DISCOVER) {
            supervisorScope {
                val rotatingTheme = discoverThemeForPage(page)
                val sourcePage = discoverSourcePageForPage(page)
                val failures = ConcurrentLinkedQueue<Exception>()
                val primarySources = mutableListOf(
                    async { loadSourceSafely(failures::add) { getCommonsFeatured(page = page) } },
                    async { loadSourceSafely(failures::add) { getWallhaven(query = rotatingTheme, page = sourcePage) } },
                    async { loadSourceSafely(failures::add) { getPixabay(query = rotatingTheme, page = sourcePage) } },
                    async { loadSourceSafely(failures::add) { getPexelsCurated(page = sourcePage) } },
                )
                styleQueryForPage(userStyles, page)?.let { (styleQuery, stylePage) ->
                    primarySources.add(async { loadSourceSafely(failures::add) { getWallhaven(query = styleQuery, page = stylePage) } })
                    // Also bias Pexels and Pixabay by style
                    primarySources.add(async { loadSourceSafely(failures::add) { getPixabay(query = styleQuery, page = stylePage) } })
                    primarySources.add(async { loadSourceSafely(failures::add) { getPexels(query = styleQuery, page = stylePage) } })
                }
                val secondarySources = listOf(
                    async { loadSourceSafely(failures::add) { getBingDaily(page = page) } },
                    async {
                        if (page == 1) {
                            getNasaApod()?.let {
                                SearchResult(listOf(it), 1, 1, false)
                            }
                        } else {
                            loadSourceSafely(failures::add) { getNasaApodRandom() }
                        }
                    },
                    async {
                        if (page == 1) {
                            getWikipediaPotd()?.let {
                                SearchResult(listOf(it), 1, 1, false)
                            }
                        } else {
                            null
                        }
                    },
                    async { loadSourceSafely(failures::add) { getLemmyWallpapers(page = page) } },
                )

                val primaryResults = primarySources.awaitAll()
                val secondaryResults = withTimeoutOrNull(DISCOVER_SECONDARY_SOURCE_BUDGET_MS) {
                    secondarySources.awaitAll()
                } ?: secondarySources.map { deferred ->
                    // Budget elapsed: keep whatever finished and cancel the stragglers —
                    // otherwise supervisorScope blocks on their internal timeouts while
                    // their results are discarded anyway.
                    if (deferred.isCompleted) {
                        runCatching { deferred.getCompleted() }.getOrNull()
                    } else {
                        deferred.cancel()
                        null
                    }
                }
                val merged = mergeDiscoverResults(
                    results = keepPexelsAsDiscoverEnhancement(primaryResults + secondaryResults),
                    page = page,
                    maxItems = DISCOVER_PAGE_SIZE,
                )

                // Cache combined discover result for instant startup next time
                if (merged.items.isNotEmpty()) {
                    cacheManager.cache("discover_secondary_v2_$page", merged.items)
                } else {
                    // Other sources stand in for one that failed. With nothing at all to show, the reason
                    // goes up, so the screen can say the phone is offline instead of "nothing here".
                    failures.peek()?.let { throw it }
                }

                merged
            }
        }

    // -- Error handling with cache fallback --

    private suspend fun withCacheFallback(
        cacheKey: String,
        source: ContentSource,
        fetch: suspend () -> SearchResult<Wallpaper>,
    ): SearchResult<Wallpaper> {
        return try {
            val limit = currentCoroutineContext()[AnswerLimit]
            val result = if (limit == null) {
                fetch()
            } else {
                withTimeoutOrNull(limit.ms) { fetch() } ?: throw SocketTimeoutException("No answer in time")
            }
            if (result.items.isNotEmpty()) {
                cacheManager.cache(cacheKey, result.items)
            }
            result
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            val cached = cacheManager.getStaleCached(cacheKey)
            if (cached != null && cached.isNotEmpty()) {
                SearchResult(
                    items = cached,
                    totalCount = cached.size,
                    currentPage = 1,
                    hasMore = false,
                )
            } else {
                throw e
            }
        }
    }

    private suspend fun loadSourceSafely(
        onFailure: (Exception) -> Unit = {},
        fetch: suspend () -> SearchResult<Wallpaper>,
    ): SearchResult<Wallpaper>? {
        val attempt = attemptWithin(DISCOVER_PER_SOURCE_TIMEOUT_MS, fetch)
        (attempt.exceptionOrNull() as? Exception)?.let(onFailure)
        return attempt.getOrNull()
    }

    /** Gives a source [limitMs] to answer, and a moment more to hand over what it has saved when it doesn't. */
    private suspend fun attemptWithin(
        limitMs: Long,
        fetch: suspend () -> SearchResult<Wallpaper>,
    ): Result<SearchResult<Wallpaper>> = try {
        withContext(AnswerLimit(limitMs)) { withTimeoutOrNull(limitMs + SAVED_ANSWER_TIMEOUT_MS) { fetch() } }
            ?.let { Result.success(it) }
            ?: Result.failure(SocketTimeoutException("No answer in time"))
    } catch (e: Exception) {
        e.rethrowIfCancelled()
        Result.failure(e)
    }

    private fun emptySourceResult(page: Int) = SearchResult<Wallpaper>(
        items = emptyList(),
        totalCount = 0,
        currentPage = page,
        hasMore = false,
    )

    private fun cachedSourceResult(items: List<Wallpaper>, page: Int) = SearchResult(
        items = items,
        totalCount = items.size,
        currentPage = page,
        hasMore = false,
    )

    private suspend fun fetchBingImages(
        idx: Int,
        market: String,
    ): Pair<com.freevibe.data.remote.bing.BingImageResponse, String> {
        var lastRetryableError: Exception? = null
        for (baseUrl in BingDailyApi.FALLBACK_BASE_URLS) {
            try {
                val response = bingApi.getImages(
                    url = BingDailyApi.archiveUrl(baseUrl),
                    idx = idx,
                    n = 8,
                    market = market,
                )
                return response to baseUrl
            } catch (e: Exception) {
                e.rethrowIfCancelled()
                if (!shouldRetryBingHost(e)) throw e
                lastRetryableError = e
            }
        }
        throw lastRetryableError ?: IllegalStateException("Unable to load Bing Daily wallpapers")
    }
}
