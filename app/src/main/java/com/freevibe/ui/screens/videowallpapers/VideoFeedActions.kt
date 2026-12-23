package com.freevibe.ui.screens.videowallpapers

import android.content.Context
import android.util.Log
import com.freevibe.data.legal.searchReach
import com.freevibe.data.local.PixabayVideoCacheStore
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.remote.pexels.PexelsApi
import com.freevibe.data.remote.pixabay.PixabayApi
import com.freevibe.data.repository.YouTubeRepository
import com.freevibe.data.repository.createLegacyCompatibleYouTubeSearchHandler
import com.freevibe.service.SourceMetrics
import com.freevibe.util.rethrowIfCancelled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem

private const val PIXABAY_VIDEO_RATE_LIMITED_UNTIL_KEY = "pixabay_video_rate_limited_until_ms"
private const val YOUTUBE_VIDEO_METADATA_PROBE_LIMIT = 30
private const val MAX_CACHED_VIDEO_FEED_ITEMS = 120

internal class VideoFeedActions(
    private val context: Context,
    private val youtubeRepo: YouTubeRepository,
    private val pexelsApi: PexelsApi,
    private val pixabayApi: PixabayApi,
    private val prefs: PreferencesManager,
    private val sourceMetrics: SourceMetrics,
    private val state: MutableStateFlow<VideoWallpapersState>,
    private val resolvedIds: MutableStateFlow<Set<String>>,
    private val streamUrls: MutableMap<String, String>,
    private val ensureStreamResolved: (VideoWallpaperItem) -> Unit,
    private val rememberStreamUrl: (VideoWallpaperItem, String) -> Unit,
) {
    private val pixabayVideoCache = PixabayVideoCacheStore(context)
    @Volatile
    private var pixabayVideoRateLimitedUntilMs: Long = 0L

    private val junkPatterns = listOf(
        "top \\d+", "\\d+ best", "how to", "tutorial", "review", "setup",
        "compilation", "reaction", "podcast", "interview", "unboxing",
        "FAQ", "help", "guide", "install", "download app", "engine",
        "ranked", "tier list", "vs\\.", "comparison", "explained",
        "official", "trailer", "teaser", "behind the scenes",
        "i tested", "i tried", "i bought", "i found", "must have",
        "you need", "don.?t buy", "worth it", "honest",
        "\\bmake\\b",
        "3d live", "app demo", "free download", "link in",
        "showing my", "on my phone", "on my android", "on my iphone",
        "samsung galaxy", "\\bios\\b", "\\bsettings\\b", "\\bidea\\b",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }

    private val youtubePortraitQueries = listOf(
        "phone live wallpaper vertical loop",
        "AMOLED live wallpaper vertical phone loop",
        "vertical video wallpaper phone 4K loop",
        "live wallpaper android vertical abstract",
        "vertical neon cyberpunk live wallpaper 4K",
        "vertical space galaxy live wallpaper loop",
        "vertical anime scenery live wallpaper loop",
        "vertical nature rain live wallpaper 4K",
        "vertical ocean waves live wallpaper loop",
        "vertical dark AMOLED particles wallpaper",
        "vertical city night live wallpaper loop",
        "vertical relaxing ambient wallpaper 4K",
    )
    private val youtubeLandscapeQueries = listOf(
        "live wallpaper desktop 4K loop",
        "landscape live wallpaper widescreen loop",
        "cinematic background loop 4K",
        "nature landscape video wallpaper loop",
        "space nebula live wallpaper 4K loop",
        "cyberpunk city live wallpaper widescreen",
        "anime scenery live wallpaper 4K loop",
        "ambient rain window live wallpaper loop",
        "ocean waves cinematic wallpaper loop 4K",
        "dark AMOLED particles wallpaper loop",
        "forest waterfall live wallpaper 4K",
        "minimal abstract motion wallpaper loop",
    )
    private val youtubeAllQueries = listOf(
        "live wallpaper loop 4K",
        "AMOLED live wallpaper loop",
        "abstract video wallpaper loop",
        "live wallpaper android loop",
        "space galaxy live wallpaper 4K loop",
        "neon cyberpunk live wallpaper loop",
        "anime scenery live wallpaper loop 4K",
        "nature rain live wallpaper loop",
        "ocean waves video wallpaper 4K",
        "dark particles AMOLED live wallpaper",
        "cinematic city night wallpaper loop",
        "minimal ambient motion wallpaper loop",
    )

    private val pexelsQueries = listOf(
        "mobile wallpaper", "phone wallpaper", "abstract background",
        "nature loop", "neon lights", "space", "ocean waves",
        "rain window", "city night", "forest waterfall", "ink motion",
        "smoke", "particles", "underwater", "aurora",
    )

    /**
     * One load of the feed: the body the ViewModel runs inside its load job. [scope] is that job's scope,
     * so the stream pre-resolves launched at the end belong to the job the way they did before the split.
     */
    suspend fun loadBatch(loadMore: Boolean, scope: CoroutineScope) {
    if (!loadMore) {
        state.update {
            it.copy(
                isLoading = !it.isRefreshing && it.items.isEmpty(),
                error = null,
                degradedSources = emptyList(),
            )
        }
    }

    val s = state.value
    val searchQ = s.searchQuery.ifBlank { null }
    if (!loadMore && !s.isRefreshing && s.items.isEmpty()) {
        readPixabayVideoCache(
            cacheKey = videoFeedCacheKey(s.searchQuery, s.orientation, s.focusFilter),
            freshOnly = true,
        )?.let { cachedFeed ->
            val warmFeed = cachedFeed.copy(
                items = rankVideoWallpapers(cachedFeed.items, s.focusFilter, s.orientation),
            ).let(::filterVideoMetadataForCurrentArtifact)
            rememberPixabayVideoMetadata(warmFeed)
            state.update { current ->
                current.copy(items = warmFeed.items, isLoading = false)
            }
            warmFeed.items.take(2).forEach(ensureStreamResolved)
            if (com.freevibe.BuildConfig.DEBUG) {
                Log.d("VideoWP", "Warm feed ready: ${warmFeed.items.size} cached items")
            }
        }
    }
    val newItems = mutableListOf<VideoWallpaperItem>()
    val attemptedSources = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    val failedSources = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    val youtubeEnabled = prefs.youtubeProviderEnabled.first()
    val pexelsEnabled = prefs.pexelsProviderEnabled.first()
    val pixabayEnabled = prefs.pixabayProviderEnabled.first()
    // Same rule Universal Search uses: Pexels alone can't fill the feed, and keyless
    // providers are skipped, so say so instead of showing an empty feed with no reason.
    val videoReach = com.freevibe.data.legal.ProviderSetup(
        enabled = mapOf(
            com.freevibe.data.model.ContentSource.YOUTUBE to youtubeEnabled,
            com.freevibe.data.model.ContentSource.PEXELS to pexelsEnabled,
            com.freevibe.data.model.ContentSource.PIXABAY to pixabayEnabled,
        ),
        keyed = buildSet {
            if (prefs.pexelsApiKey.first().isNotBlank()) add(com.freevibe.data.model.ContentSource.PEXELS)
            if (prefs.pixabayApiKey.first().isNotBlank()) add(com.freevibe.data.model.ContentSource.PIXABAY)
        },
    ).searchReach(com.freevibe.data.legal.ProviderMediaType.VIDEO)

    kotlinx.coroutines.supervisorScope {
        // 1. Pexels
        val pexelsJob = async(Dispatchers.IO) {
            if (!pexelsEnabled) {
                sourceMetrics.recordDisabled("pexels")
                return@async emptyList<VideoWallpaperItem>()
            }
            try {
                val key = prefs.pexelsApiKey.first()
                if (key.isBlank()) return@async emptyList()
                attemptedSources += "Pexels"
                val query = resolvePexelsVideoQuery(
                    page = s.pexelsPage,
                    searchQuery = searchQ,
                    fallbackQueries = pexelsQueries,
                )
                val orientation = resolvePexelsOrientationParam(s.orientation)
                val response = pexelsApi.searchVideos(apiKey = key, query = query, orientation = orientation, perPage = 30, page = s.pexelsPage)
                response.videos.filter { it.duration in 5..120 }.mapNotNull { video ->
                    val file = video.videoFiles
                        .filter { it.fileType == "video/mp4" || it.link.endsWith(".mp4") }
                        .sortedByDescending { it.height ?: 0 }
                        .firstOrNull { (it.height ?: 0) <= 1920 }
                        ?: video.videoFiles.firstOrNull { it.link.endsWith(".mp4") }
                    file?.let {
                        val item = VideoWallpaperItem(id = "px_${video.id}", title = context.getString(com.freevibe.R.string.video_wp_by_creator, video.user.name), thumbnailUrl = video.image, source = "Pexels", duration = video.duration.toLong(), uploaderName = video.user.name, videoWidth = video.width, videoHeight = video.height, contentSource = com.freevibe.data.model.ContentSource.PEXELS, license = "Pexels License", sourcePageUrl = video.url)
                        rememberStreamUrl(item, it.link)
                        resolvedIds.update { it + item.id }
                        item
                    }
                }
            } catch (e: Throwable) {
                e.rethrowIfCancelled()
                failedSources += "Pexels"
                if (com.freevibe.BuildConfig.DEBUG) Log.e("VideoWP", "Pexels: ${e.message}")
                emptyList()
            }
        }

        // 2. YouTube
        val ytJob = async(Dispatchers.IO) {
            if (!youtubeEnabled) {
                sourceMetrics.recordDisabled("youtube")
                return@async emptyList<VideoWallpaperItem>()
            }
            try {
                attemptedSources += "YouTube"
                val service = NewPipe.getService(ServiceList.YouTube.serviceId)
                val ytQueries = when (s.orientation) {
                    OrientationFilter.PORTRAIT -> youtubePortraitQueries
                    OrientationFilter.LANDSCAPE -> youtubeLandscapeQueries
                    OrientationFilter.ALL -> youtubeAllQueries
                }
                val orientSuffix = when (s.orientation) {
                    OrientationFilter.PORTRAIT -> " vertical wallpaper"
                    OrientationFilter.LANDSCAPE -> " landscape wallpaper"
                    OrientationFilter.ALL -> " wallpaper"
                }
                val query = searchQ?.let { "$it$orientSuffix" } ?: ytQueries[s.ytQueryIndex % ytQueries.size]
                val extractor = service.getSearchExtractor(
                    createLegacyCompatibleYouTubeSearchHandler(query),
                )
                extractor.fetchPage()
                val youtubeCandidates = extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .filter { it.duration in 5..120 }
                    .filter { item -> junkPatterns.none { it.containsMatchIn(item.name) } }
                    .filter { !it.name.contains("#") }
                    .sortedByDescending { it.viewCount }
                    .take(YOUTUBE_VIDEO_METADATA_PROBE_LIMIT)
                    .map { item ->
                        val vid = item.url.substringAfter("v=").substringBefore("&")
                        val thumb = item.thumbnails.firstOrNull { it.width > 0 && it.height > 0 }
                            ?: item.thumbnails.firstOrNull()
                        YouTubeVideoSearchItem(
                            videoId = vid,
                            title = item.name,
                            thumbnailUrl = thumb?.url ?: "",
                            thumbnailWidth = thumb?.width?.takeIf { it > 0 } ?: 0,
                            thumbnailHeight = thumb?.height?.takeIf { it > 0 } ?: 0,
                            duration = item.duration,
                            uploaderName = item.uploaderName ?: "",
                            viewCount = item.viewCount,
                        )
                    }
                val metadataProbeSemaphore = Semaphore(4)
                youtubeCandidates.map { candidate ->
                    async(Dispatchers.IO) {
                        val metadata = metadataProbeSemaphore.withPermit {
                            youtubeRepo.getVideoMetadata(candidate.videoId)
                        }
                        mapYouTubeVideoSearchItem(candidate, metadata)
                    }
                }.awaitAll()
            } catch (e: Throwable) {
                e.rethrowIfCancelled()
                failedSources += "YouTube"
                if (com.freevibe.BuildConfig.DEBUG) Log.e("VideoWP", "YouTube: ${e.message}")
                emptyList()
            }
        }

        // 3. Pixabay Videos (animated loops + short videos)
        val pixabayJob = async(Dispatchers.IO) {
            if (!pixabayEnabled) {
                sourceMetrics.recordDisabled("pixabay")
                return@async emptyList<VideoWallpaperItem>()
            }
            try {
                val pbKey = prefs.pixabayApiKey.first()
                if (pbKey.isBlank()) return@async emptyList<VideoWallpaperItem>()
                attemptedSources += "Pixabay"
                val spec = resolvePixabayVideoFetchSpec(searchQuery = searchQ, page = s.pixabayPage)
                val result = loadPixabayVideoMetadata(apiKey = pbKey, spec = spec)
                if (result == null) {
                    failedSources += "Pixabay"
                    emptyList()
                } else {
                    rememberPixabayVideoMetadata(result)
                    result.items
                }
            } catch (e: Throwable) {
                e.rethrowIfCancelled()
                failedSources += "Pixabay"
                if (com.freevibe.BuildConfig.DEBUG) Log.e("VideoWP", "Pixabay: ${e.message}")
                emptyList()
            }
        }

        newItems.addAll(pexelsJob.await())
        newItems.addAll(pixabayJob.await())
        newItems.addAll(ytJob.await())
    }

    val enhancementSafeItems = keepPexelsVideosAsEnhancement(newItems)
    val orientedItems = videosForOrientation(enhancementSafeItems, s.orientation, searching = !searchQ.isNullOrBlank())

    // Deduplicate against existing items, then rank by fit / loop / battery heuristics.
    val existingIds = if (loadMore) s.items.map { it.id }.toSet() else emptySet()
    val deduped = orientedItems.filter { it.id !in existingIds }.distinctBy { it.id }
    val mixed = rankVideoWallpapers(
        items = deduped,
        filter = s.focusFilter,
        orientation = s.orientation,
    )

    val loadProgress = resolveVideoLoadProgress(
        previousEmptyLoadCount = s.emptyLoadCount,
        newItemCount = mixed.size,
    )
    val sourceFailures = failedSources.toList().sorted()
    val sourceFailureSet = sourceFailures.toSet()
    val attemptedCount = attemptedSources.size
    val allAttemptedFailed = attemptedCount > 0 && sourceFailures.size == attemptedCount
    val preserveCurrentFeed = !loadMore && mixed.isEmpty() && state.value.items.isNotEmpty()

    currentCoroutineContext().ensureActive()
    state.update {
        it.copy(
            items = when {
                loadMore -> it.items + mixed
                preserveCurrentFeed -> it.items
                else -> mixed
            },
            isLoading = false,
            isLoadingMore = false,
            isRefreshing = false,
            error = when {
                videoReach.block != null && mixed.isEmpty() && !loadMore && !preserveCurrentFeed ->
                    context.getString(com.freevibe.R.string.video_wp_no_sources)
                allAttemptedFailed && preserveCurrentFeed ->
                    context.getString(com.freevibe.R.string.video_wp_sources_stale)
                allAttemptedFailed -> context.getString(com.freevibe.R.string.video_wp_sources_unavailable)
                sourceFailures.isNotEmpty() && mixed.isEmpty() && !preserveCurrentFeed ->
                    context.getString(com.freevibe.R.string.video_wp_sources_limited)
                else -> null
            },
            degradedSources = sourceFailures,
            hasMore = loadProgress.hasMore,
            pexelsPage = if ("Pexels" !in sourceFailureSet && "Pexels" in attemptedSources) it.pexelsPage + 1 else it.pexelsPage,
            pixabayPage = if ("Pixabay" !in sourceFailureSet && "Pixabay" in attemptedSources) it.pixabayPage + 1 else it.pixabayPage,
            ytQueryIndex = if ("YouTube" !in sourceFailureSet && "YouTube" in attemptedSources) it.ytQueryIndex + 1 else it.ytQueryIndex,
            emptyLoadCount = loadProgress.emptyLoadCount,
        )
    }
    if (com.freevibe.BuildConfig.DEBUG) {
        Log.d("VideoWP", "Feed ready: ${state.value.items.size} items; batch=${mixed.size}; loadMore=$loadMore")
    }
    cacheVisibleVideoFeed(s)
    state.value.items.take(3).forEach(ensureStreamResolved)

    // Pre-resolve YouTube URLs
    mixed.filter { youtubeEnabled && it.source == "YouTube" && !streamUrls.containsKey(it.id) }.take(4).let { ytItems ->
        val sem = Semaphore(5)
        ytItems.forEach { item ->
            scope.launch {
                sem.acquire()
                try {
                    youtubeRepo.getVideoStreamUrl(item.videoId)?.let { url ->
                        rememberStreamUrl(item, url)
                    }
                } catch (t: Throwable) {
                    t.rethrowIfCancelled()
                } finally {
                    sem.release()
                }
            }
        }
    }
    }

    private suspend fun loadPixabayVideoMetadata(
        apiKey: String,
        spec: PixabayVideoFetchSpec,
    ): PixabayVideoMetadataResult? {
        val cacheKey = pixabayVideoCacheKey(spec)
        readPixabayVideoCache(cacheKey, freshOnly = true)?.let { return it }
        if (System.currentTimeMillis() < activePixabayVideoRateLimitUntilMs()) {
            return readPixabayVideoCache(cacheKey, freshOnly = false)
        }
        return try {
            val response = sourceMetrics.measure("pixabay") {
                pixabayApi.searchVideos(
                    apiKey = apiKey,
                    query = spec.query,
                    videoType = spec.videoType,
                    page = spec.page,
                    perPage = spec.perPage,
                )
            }
            mapPixabayVideosToMetadata(
                response.hits,
                context.getString(com.freevibe.R.string.video_wp_pixabay_fallback_title),
            )
                .also { result ->
                    if (result.items.isNotEmpty()) writePixabayVideoCache(cacheKey, result)
                }
        } catch (e: Throwable) {
            e.rethrowIfCancelled()
            pixabayVideoRateLimitBackoffMillis(e)?.let { backoff ->
                updatePixabayVideoRateLimit(backoff)
            }
            readPixabayVideoCache(cacheKey, freshOnly = false) ?: throw e
        }
    }

    private suspend fun readPixabayVideoCache(
        cacheKey: String,
        freshOnly: Boolean,
    ): PixabayVideoMetadataResult? {
        val raw = pixabayVideoCache.readString(cacheKey) ?: return null
        // A cached feed holds up to MAX_CACHED_VIDEO_FEED_ITEMS rows; keep the parse off the main thread.
        return withContext(Dispatchers.Default) {
            decodePixabayVideoCache(
                raw = raw,
                nowMs = System.currentTimeMillis(),
                requireFresh = freshOnly,
            )?.let { cached ->
                // A cache written before a source was retired can hold nothing else.
                filterVideoMetadataForCurrentArtifact(cached.result).takeIf { it.items.isNotEmpty() }
            }
        }
    }

    private suspend fun writePixabayVideoCache(
        cacheKey: String,
        result: PixabayVideoMetadataResult,
    ) {
        val encoded = withContext(Dispatchers.Default) {
            encodePixabayVideoCache(
                CachedPixabayVideoMetadata(
                    result = result,
                    cachedAtMs = System.currentTimeMillis(),
                ),
            )
        }
        pixabayVideoCache.writeString(cacheKey, encoded)
    }

    private fun rememberPixabayVideoMetadata(result: PixabayVideoMetadataResult) {
        val filtered = filterVideoMetadataForCurrentArtifact(result)
        filtered.items.forEach { item ->
            filtered.streamUrls[item.id]?.let { url -> rememberStreamUrl(item, url) }
        }
    }

    private suspend fun cacheVisibleVideoFeed(snapshot: VideoWallpapersState) {
        val items = state.value.items.take(MAX_CACHED_VIDEO_FEED_ITEMS)
        val urls = items.mapNotNull { item -> streamUrls[item.id]?.let { item.id to it } }.toMap()
        if (urls.isEmpty()) return
        writePixabayVideoCache(
            cacheKey = videoFeedCacheKey(snapshot.searchQuery, snapshot.orientation, snapshot.focusFilter),
            result = PixabayVideoMetadataResult(
                items = items.filter { it.id in urls },
                streamUrls = urls,
            ),
        )
    }

    private suspend fun activePixabayVideoRateLimitUntilMs(): Long {
        val persisted = pixabayVideoCache.readLong(PIXABAY_VIDEO_RATE_LIMITED_UNTIL_KEY)
        pixabayVideoRateLimitedUntilMs = maxOf(pixabayVideoRateLimitedUntilMs, persisted)
        return pixabayVideoRateLimitedUntilMs
    }

    private suspend fun updatePixabayVideoRateLimit(backoffMs: Long) {
        val untilMs = System.currentTimeMillis() + backoffMs
        pixabayVideoRateLimitedUntilMs = maxOf(pixabayVideoRateLimitedUntilMs, untilMs)
        pixabayVideoCache.writeLong(PIXABAY_VIDEO_RATE_LIMITED_UNTIL_KEY, pixabayVideoRateLimitedUntilMs)
    }
}
