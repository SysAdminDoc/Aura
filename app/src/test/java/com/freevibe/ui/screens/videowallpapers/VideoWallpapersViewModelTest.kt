package com.freevibe.ui.screens.videowallpapers

import android.content.Context
import android.content.SharedPreferences
import com.freevibe.data.legal.ProviderBuild
import com.freevibe.data.legal.ProviderChannel
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.DEFAULT_FIT_CANVAS_COLOR
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.FavoriteIdentity
import com.freevibe.data.model.FitCanvasMode
import com.freevibe.data.model.RedditFeedDefault
import com.freevibe.data.model.RedditFeedMediaType
import com.freevibe.data.model.RedditFeedPreset
import com.freevibe.data.model.WALLPAPER_PRESENTATION_FILL
import com.freevibe.data.model.favoriteIdentity
import com.freevibe.data.remote.pexels.PexelsApi
import com.freevibe.data.remote.pixabay.PixabayApi
import com.freevibe.data.remote.pixabay.PixabayVideo
import com.freevibe.data.remote.pixabay.PixabayVideoFile
import com.freevibe.data.remote.pixabay.PixabayVideoFiles
import com.freevibe.data.remote.pixabay.PixabayVideoResponse
import com.freevibe.data.repository.CommunityReportRepository
import com.freevibe.data.repository.FavoritesRepository
import com.freevibe.data.repository.RedditRssMediaEntry
import com.freevibe.data.repository.VoteRepository
import com.freevibe.data.repository.createLegacyCompatibleYouTubeSearchHandler
import com.freevibe.data.repository.parseRedditListingPage
import com.freevibe.data.repository.YouTubeRepository
import com.freevibe.service.Av1CodecSupport
import com.freevibe.data.repository.YouTubeVideoMetadata
import com.freevibe.data.repository.sanitizeVoteKey
import com.freevibe.service.SourceMetrics
import com.freevibe.service.VideoPreviewCache
import com.freevibe.service.VideoWallpaperStorage
import com.freevibe.service.YouTubeYtDlpRequestFactory
import com.freevibe.service.YtDlpUpdateManager
import com.freevibe.service.videoClipWindow
import com.freevibe.util.rethrowIfCancelled
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.Headers
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class VideoWallpapersViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>(), any<Throwable>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(android.util.Log::class)
        Dispatchers.resetMain()
    }

    @Test
    fun `play cache drops youtube and legacy entries with their stream urls`() {
        val reddit = VideoWallpaperItem(
            id = "reddit",
            title = "Reddit loop",
            thumbnailUrl = "https://example.com/reddit.jpg",
            source = "Reddit",
            contentSource = ContentSource.REDDIT,
        )
        val pexels = VideoWallpaperItem(
            id = "pexels",
            title = "Pexels loop",
            thumbnailUrl = "https://example.com/pexels.jpg",
            source = "Pexels",
            contentSource = ContentSource.PEXELS,
        )
        val youtube = VideoWallpaperItem(
            id = "youtube",
            title = "YouTube loop",
            thumbnailUrl = "https://example.com/youtube.jpg",
            source = "YouTube",
            contentSource = ContentSource.YOUTUBE,
        )
        val klipy = VideoWallpaperItem(
            id = "klipy",
            title = "Legacy loop",
            thumbnailUrl = "https://example.com/klipy.jpg",
            source = "Klipy",
            contentSource = ContentSource.KLIPY,
        )
        val result = PixabayVideoMetadataResult(
            items = listOf(youtube, klipy, reddit, pexels),
            streamUrls = listOf(youtube, klipy, reddit, pexels)
                .associate { it.id to "https://example.com/${it.id}.mp4" },
        )

        val filtered = filterVideoMetadataForArtifact(
            result = result,
            build = ProviderBuild.FULL,
            channel = ProviderChannel.PLAY,
        )

        assertEquals(listOf("reddit", "pexels"), filtered.items.map { it.id })
        assertEquals(setOf("reddit", "pexels"), filtered.streamUrls.keys)
    }

    @Test
    fun `warm cache keeps one cold load in flight and later pagination appends`() = runTest(dispatcher) {
        val context = mockk<Context>()
        val cachePreferences = mockk<SharedPreferences>()
        val cacheEditor = mockk<SharedPreferences.Editor>()
        // Cache access runs on the IO dispatcher, so the fake store is shared across threads.
        val cacheValues = java.util.Collections.synchronizedMap(mutableMapOf<String, Any?>())
        every { context.applicationContext } returns context
        every { context.getString(com.freevibe.R.string.video_wp_pixabay_fallback_title) } returns "Pixabay video"
        every {
            context.getSharedPreferences("freevibe_pixabay_video_cache", Context.MODE_PRIVATE)
        } returns cachePreferences
        every { cachePreferences.getString(any(), any()) } answers {
            cacheValues[firstArg<String>()] as? String ?: secondArg()
        }
        every { cachePreferences.getLong(any(), any()) } answers {
            cacheValues[firstArg<String>()] as? Long ?: secondArg()
        }
        // The store reads every entry on write to prune the oldest ones.
        every { cachePreferences.all } answers { synchronized(cacheValues) { cacheValues.toMap() } }
        every { cachePreferences.edit() } returns cacheEditor
        every { cacheEditor.clear() } answers { cacheValues.clear(); cacheEditor }
        every { cacheEditor.remove(any()) } answers {
            cacheValues.remove(firstArg<String>())
            cacheEditor
        }
        every { cacheEditor.putString(any(), any()) } answers {
            cacheValues[firstArg<String>()] = secondArg<String?>()
            cacheEditor
        }
        every { cacheEditor.putLong(any(), any()) } answers {
            cacheValues[firstArg<String>()] = secondArg<Long>()
            cacheEditor
        }
        every { cacheEditor.apply() } just runs
        every { cacheEditor.commit() } returns true

        val cachedItem = VideoWallpaperItem(
            id = "cached",
            title = "Cached loop",
            thumbnailUrl = "https://example.com/cached.jpg",
            source = "Pixabay",
            duration = 12,
        )
        cacheValues[videoFeedCacheKey("", OrientationFilter.PORTRAIT, VideoFocusFilter.BEST)] =
            encodePixabayVideoCache(
                CachedPixabayVideoMetadata(
                    result = PixabayVideoMetadataResult(
                        items = listOf(cachedItem),
                        streamUrls = mapOf("cached" to "file:///cached.mp4"),
                    ),
                    cachedAtMs = System.currentTimeMillis(),
                ),
            )

        val prefs = mockk<PreferencesManager>()
        every { prefs.videoWallpaperPresentation } returns flowOf(WALLPAPER_PRESENTATION_FILL)
        every { prefs.videoFitCanvasMode } returns flowOf(FitCanvasMode.AMOLED_BLACK.preferenceValue)
        every { prefs.videoFitCanvasColor } returns flowOf(DEFAULT_FIT_CANVAS_COLOR)
        every { prefs.youtubeProviderEnabled } returns flowOf(false)
        every { prefs.redditProviderEnabled } returns flowOf(false)
        every { prefs.pexelsProviderEnabled } returns flowOf(false)
        every { prefs.pixabayProviderEnabled } returns flowOf(true)
        every { prefs.pexelsApiKey } returns flowOf("")
        every { prefs.pixabayApiKey } returns flowOf("test-key")

        val pixabayApi = mockk<PixabayApi>()
        val requestCount = AtomicInteger(0)
        val firstRequestStarted = CompletableDeferred<Unit>()
        val releaseFirstRequest = CompletableDeferred<Unit>()
        val firstRequestFinished = CompletableDeferred<Unit>()
        val secondRequestStarted = CompletableDeferred<Unit>()
        val secondRequestFinished = CompletableDeferred<Unit>()
        coEvery {
            pixabayApi.searchVideos(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        } coAnswers {
            when (requestCount.incrementAndGet()) {
                1 -> {
                    firstRequestStarted.complete(Unit)
                    releaseFirstRequest.await()
                    firstRequestFinished.complete(Unit)
                    PixabayVideoResponse()
                }
                else -> {
                    secondRequestStarted.complete(Unit)
                    val response = PixabayVideoResponse(
                        hits = listOf(
                            PixabayVideo(
                                id = 42,
                                duration = 12,
                                pictureId = "append",
                                videos = PixabayVideoFiles(
                                    medium = PixabayVideoFile(
                                        url = "https://example.com/appended.mp4",
                                        width = 1080,
                                        height = 1920,
                                    ),
                                ),
                            ),
                        ),
                    )
                    secondRequestFinished.complete(Unit)
                    response
                }
            }
        }

        val viewModel = VideoWallpapersViewModel(
            context = context,
            youtubeRepo = mockk<YouTubeRepository>(relaxed = true),
            redditRepo = mockk(relaxed = true),
            pexelsApi = mockk<PexelsApi>(relaxed = true),
            pixabayApi = pixabayApi,
            prefs = prefs,
            okHttpClient = mockk(relaxed = true),
            videoWallpaperStorage = mockk<VideoWallpaperStorage>(relaxed = true),
            sourceMetrics = SourceMetrics(),
            ytDlpUpdateManager = mockk<YtDlpUpdateManager>(relaxed = true),
            ytDlpRequestFactory = mockk<YouTubeYtDlpRequestFactory>(relaxed = true),
            videoPreviewCache = mockk<VideoPreviewCache>(relaxed = true),
            av1CodecSupport = mockk<Av1CodecSupport>(relaxed = true),
            voteRepo = mockk<VoteRepository>(relaxed = true),
            reportRepo = mockk<CommunityReportRepository>(relaxed = true),
            favoritesRepo = mockk<FavoritesRepository>(relaxed = true) {
                every { getVideos() } returns flowOf(emptyList())
            },
        )

        // The Videos tab asks for the feed when it first shows.
        assertTrue(viewModel.startFeed())
        runCurrent()
        firstRequestStarted.await()
        runCurrent()
        assertEquals(listOf("cached"), viewModel.state.value.items.map { it.id })

        viewModel.loadMore()
        runCurrent()
        assertEquals(1, requestCount.get())

        releaseFirstRequest.complete(Unit)
        firstRequestFinished.await()
        awaitFeedJobCompletion(viewModel)
        advanceUntilIdle()
        assertEquals(listOf("cached"), viewModel.state.value.items.map { it.id })
        assertTrue("Unexpected state after cold load: ${viewModel.state.value}", viewModel.state.value.hasMore)
        assertFalse("Cold load still marked active: ${viewModel.state.value}", viewModel.state.value.isLoading)
        assertFalse("Pagination still marked active: ${viewModel.state.value}", viewModel.state.value.isLoadingMore)

        viewModel.loadMore()
        runCurrent()
        assertTrue("Pagination did not start: ${viewModel.state.value}", viewModel.state.value.isLoadingMore)
        secondRequestStarted.await()
        secondRequestFinished.await()
        awaitFeedJobCompletion(viewModel)
        advanceUntilIdle()

        assertEquals(2, requestCount.get())
        assertEquals(listOf("cached", "pbv_42"), viewModel.state.value.items.map { it.id })
        cacheValues.clear()
    }

    private suspend fun awaitFeedJobCompletion(viewModel: VideoWallpapersViewModel) {
        val loadJobField = VideoWallpapersViewModel::class.java
            .getDeclaredField("loadJob")
            .apply { isAccessible = true }
        while (true) {
            val job = loadJobField.get(viewModel) as? Job ?: return
            job.join()
            if (loadJobField.get(viewModel) == null) return
        }
    }

    private val savedYouTube = FavoriteEntity(
        id = "yt_dQw4w9WgXcQ",
        source = "YOUTUBE",
        type = "VIDEO",
        thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        fullUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        name = "Neon rain loop",
        uploaderName = "Loop Studio",
        sourcePageUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        license = "YouTube",
    )
    private val savedReddit = FavoriteEntity(
        id = "rd_1abc2de",
        source = "REDDIT",
        type = "VIDEO",
        thumbnailUrl = "https://b.thumbs.redditmedia.com/rain.jpg",
        fullUrl = "https://v.redd.it/abc123xyz/HLSPlaylist.m3u8",
        name = "Rain on glass",
        uploaderName = "u/maker",
        sourcePageUrl = "https://www.reddit.com/r/LiveWallpapers/comments/1abc2de/rain_on_glass/",
    )
    private val youtubeFeedItem = VideoWallpaperItem(
        id = "yt_dQw4w9WgXcQ",
        title = "Neon rain loop",
        thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        source = "YouTube",
        duration = 42,
        uploaderName = "Loop Studio",
        videoId = "dQw4w9WgXcQ",
        contentSource = ContentSource.YOUTUBE,
        license = "YouTube",
        sourcePageUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
    )
    private val redditFeedItem = VideoWallpaperItem(
        id = "rd_1abc2de",
        title = "Rain on glass",
        thumbnailUrl = "https://b.thumbs.redditmedia.com/rain.jpg",
        source = "Reddit",
        uploaderName = "u/maker",
        contentSource = ContentSource.REDDIT,
        sourcePageUrl = "https://www.reddit.com/r/LiveWallpapers/comments/1abc2de/rain_on_glass/",
    )

    /** Favorites kept in a list, so a test can read what a tap wrote. */
    private fun favoritesBackedBy(stored: MutableList<FavoriteEntity>) = mockk<FavoritesRepository>(relaxed = true) {
        every { getVideos() } returns flowOf(stored.toList())
        coEvery { getByIdentity(any()) } answers {
            val identity = firstArg<FavoriteIdentity>()
            stored.firstOrNull { it.favoriteIdentity() == identity }
        }
        coEvery { add(any()) } answers {
            stored += firstArg<FavoriteEntity>()
        }
        coEvery { remove(any()) } answers {
            val identity = firstArg<FavoriteIdentity>()
            stored.removeAll { it.favoriteIdentity() == identity }
            Unit
        }
    }

    /** The view model the way Favorites holds it: nothing asks for the feed. */
    private fun savedVideoViewModel(
        youtubeRepo: YouTubeRepository = mockk(relaxed = true),
        favoritesRepo: FavoritesRepository = favoritesBackedBy(mutableListOf()),
        pixabayApi: PixabayApi = mockk(relaxed = true),
        prefs: PreferencesManager = mockk(relaxed = true),
    ): VideoWallpapersViewModel {
        val context = mockk<Context>(relaxed = true)
        every { context.applicationContext } returns context
        every { prefs.videoWallpaperPresentation } returns flowOf(WALLPAPER_PRESENTATION_FILL)
        every { prefs.videoFitCanvasMode } returns flowOf(FitCanvasMode.AMOLED_BLACK.preferenceValue)
        every { prefs.videoFitCanvasColor } returns flowOf(DEFAULT_FIT_CANVAS_COLOR)
        return VideoWallpapersViewModel(
            context = context,
            youtubeRepo = youtubeRepo,
            redditRepo = mockk(relaxed = true),
            pexelsApi = mockk<PexelsApi>(relaxed = true),
            pixabayApi = pixabayApi,
            prefs = prefs,
            okHttpClient = mockk(relaxed = true),
            videoWallpaperStorage = mockk<VideoWallpaperStorage>(relaxed = true),
            sourceMetrics = SourceMetrics(),
            ytDlpUpdateManager = mockk<YtDlpUpdateManager>(relaxed = true),
            ytDlpRequestFactory = mockk<YouTubeYtDlpRequestFactory>(relaxed = true),
            videoPreviewCache = mockk<VideoPreviewCache>(relaxed = true),
            av1CodecSupport = mockk<Av1CodecSupport>(relaxed = true),
            voteRepo = mockk<VoteRepository>(relaxed = true),
            reportRepo = mockk<CommunityReportRepository>(relaxed = true),
            favoritesRepo = favoritesRepo,
        )
    }

    private fun feedLoadsStarted(viewModel: VideoWallpapersViewModel): Long =
        VideoWallpapersViewModel::class.java
            .getDeclaredField("loadGeneration")
            .apply { isAccessible = true }
            .getLong(viewModel)

    private fun cancelFeedLoad(viewModel: VideoWallpapersViewModel) {
        val job = VideoWallpapersViewModel::class.java
            .getDeclaredField("loadJob")
            .apply { isAccessible = true }
            .get(viewModel) as? Job
        job?.cancel()
    }

    @Test
    fun `the feed loads once, and only when the Videos tab asks for it`() = runTest(dispatcher) {
        val pixabayApi = mockk<PixabayApi>(relaxed = true)
        val prefs = mockk<PreferencesManager>(relaxed = true)
        val viewModel = savedVideoViewModel(pixabayApi = pixabayApi, prefs = prefs)

        // Favorites holds this class to preview and apply a saved video. It never asks for the
        // feed, so no provider is searched on its behalf.
        advanceUntilIdle()
        assertEquals(0L, feedLoadsStarted(viewModel))
        assertTrue(viewModel.state.value.items.isEmpty())
        assertFalse(viewModel.state.value.isLoading)
        verify(exactly = 0) { prefs.youtubeProviderEnabled }
        verify(exactly = 0) { prefs.redditProviderEnabled }
        coVerify(exactly = 0) {
            pixabayApi.searchVideos(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }

        assertTrue(viewModel.startFeed())
        assertFalse(viewModel.startFeed())

        assertEquals(1L, feedLoadsStarted(viewModel))
        cancelFeedLoad(viewModel)
    }

    @Test
    fun `a favorite tap saves a YouTube video by its page and a second tap removes it`() = runTest(dispatcher) {
        val stored = mutableListOf<FavoriteEntity>()
        val youtubeRepo = mockk<YouTubeRepository>(relaxed = true)
        val viewModel = savedVideoViewModel(youtubeRepo = youtubeRepo, favoritesRepo = favoritesBackedBy(stored))
        val changes = mutableListOf<VideoFavoriteChange>()

        viewModel.toggleFavorite(youtubeFeedItem) { changes += it }
        advanceUntilIdle()

        assertEquals(listOf(VideoFavoriteChange.ADDED), changes)
        val row = stored.single()
        assertEquals("VIDEO", row.type)
        assertEquals("YOUTUBE", row.source)
        assertEquals("yt_dQw4w9WgXcQ", row.id)
        // The page, which lasts. No stream was resolved to save it, and none is stored.
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", row.fullUrl)
        assertEquals("Loop Studio", row.uploaderName)
        assertEquals("YouTube", row.license)
        assertEquals(42.0, row.duration, 0.0)
        coVerify(exactly = 0) { youtubeRepo.getVideoStreamUrl(any()) }

        viewModel.toggleFavorite(youtubeFeedItem) { changes += it }
        advanceUntilIdle()

        assertEquals(listOf(VideoFavoriteChange.ADDED, VideoFavoriteChange.REMOVED), changes)
        assertTrue(stored.isEmpty())
    }

    @Test
    fun `a video with no stream address yet is not saved and says so`() = runTest(dispatcher) {
        val stored = mutableListOf<FavoriteEntity>()
        val favoritesRepo = favoritesBackedBy(stored)
        val viewModel = savedVideoViewModel(favoritesRepo = favoritesRepo)
        val changes = mutableListOf<VideoFavoriteChange>()

        viewModel.toggleFavorite(redditFeedItem) { changes += it }
        advanceUntilIdle()

        assertEquals(listOf(VideoFavoriteChange.UNAVAILABLE), changes)
        assertTrue(stored.isEmpty())
        coVerify(exactly = 0) { favoritesRepo.add(any()) }
    }

    @Test
    fun `a saved Reddit video plays from its row and can be removed and put back`() = runTest(dispatcher) {
        val stored = mutableListOf(savedReddit)
        val youtubeRepo = mockk<YouTubeRepository>(relaxed = true)
        val viewModel = savedVideoViewModel(youtubeRepo = youtubeRepo, favoritesRepo = favoritesBackedBy(stored))
        val changes = mutableListOf<VideoFavoriteChange>()

        viewModel.resolveSavedVideo(savedReddit)
        advanceUntilIdle()

        // Known at once from the row, with nothing to look up.
        assertEquals("https://v.redd.it/abc123xyz/HLSPlaylist.m3u8", viewModel.getStreamUrl("rd_1abc2de"))
        assertTrue("rd_1abc2de" in viewModel.resolvedIds.value)
        assertFalse("rd_1abc2de" in viewModel.streamFailedIds.value)
        coVerify(exactly = 0) { youtubeRepo.getVideoStreamUrl(any()) }

        viewModel.toggleFavorite(redditFeedItem) { changes += it }
        advanceUntilIdle()
        assertTrue(stored.isEmpty())

        viewModel.toggleFavorite(redditFeedItem) { changes += it }
        advanceUntilIdle()

        assertEquals(listOf(VideoFavoriteChange.REMOVED, VideoFavoriteChange.ADDED), changes)
        assertEquals("https://v.redd.it/abc123xyz/HLSPlaylist.m3u8", stored.single().fullUrl)
        assertEquals("VIDEO", stored.single().type)
    }

    @Test
    fun `a saved YouTube video gets a fresh stream from its video ID`() = runTest(dispatcher) {
        val stream = "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=1760000000"
        val youtubeRepo = mockk<YouTubeRepository>(relaxed = true) {
            coEvery { getVideoStreamUrl("dQw4w9WgXcQ") } returns stream
        }
        val viewModel = savedVideoViewModel(youtubeRepo = youtubeRepo)
        // A Play-channel build has no YouTube preview to resolve.
        assumeTrue(canPreviewVideoInCurrentArtifact(youtubeFeedItem))

        viewModel.resolveSavedVideo(savedYouTube)
        // The page in the row is never what plays.
        assertNull(viewModel.getStreamUrl("yt_dQw4w9WgXcQ"))
        advanceUntilIdle()

        assertEquals(stream, viewModel.getStreamUrl("yt_dQw4w9WgXcQ"))
        assertTrue("yt_dQw4w9WgXcQ" in viewModel.resolvedIds.value)
        assertTrue(viewModel.streamFailedIds.value.isEmpty())
        coVerify(exactly = 1) { youtubeRepo.getVideoStreamUrl("dQw4w9WgXcQ") }
    }

    @Test
    fun `a stream that can't be found is reported and a later try clears it`() = runTest(dispatcher) {
        val stream = "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=1760000000"
        val youtubeRepo = mockk<YouTubeRepository>(relaxed = true) {
            coEvery { getVideoStreamUrl(any()) } returns null
        }
        val viewModel = savedVideoViewModel(youtubeRepo = youtubeRepo)
        assumeTrue(canPreviewVideoInCurrentArtifact(youtubeFeedItem))

        viewModel.resolveSavedVideo(savedYouTube)
        advanceUntilIdle()

        assertEquals(setOf("yt_dQw4w9WgXcQ"), viewModel.streamFailedIds.value)
        assertNull(viewModel.getStreamUrl("yt_dQw4w9WgXcQ"))

        coEvery { youtubeRepo.getVideoStreamUrl(any()) } throws java.io.IOException("offline")
        viewModel.resolveSavedVideo(savedYouTube)
        advanceUntilIdle()
        assertEquals(setOf("yt_dQw4w9WgXcQ"), viewModel.streamFailedIds.value)

        coEvery { youtubeRepo.getVideoStreamUrl(any()) } returns stream
        viewModel.resolveSavedVideo(savedYouTube)
        advanceUntilIdle()

        assertTrue(viewModel.streamFailedIds.value.isEmpty())
        assertEquals(stream, viewModel.getStreamUrl("yt_dQw4w9WgXcQ"))
    }

    @Test
    fun `a new search forgets which streams failed`() = runTest(dispatcher) {
        val youtubeRepo = mockk<YouTubeRepository>(relaxed = true) {
            coEvery { getVideoStreamUrl(any()) } returns null
        }
        val viewModel = savedVideoViewModel(youtubeRepo = youtubeRepo)
        assumeTrue(canPreviewVideoInCurrentArtifact(youtubeFeedItem))
        viewModel.resolveSavedVideo(savedYouTube)
        advanceUntilIdle()
        assertEquals(setOf("yt_dQw4w9WgXcQ"), viewModel.streamFailedIds.value)

        viewModel.search("rain")

        assertTrue(viewModel.streamFailedIds.value.isEmpty())
        cancelFeedLoad(viewModel)
    }

    @Test
    fun `a row that isn't a usable video favorite resolves nothing`() = runTest(dispatcher) {
        val youtubeRepo = mockk<YouTubeRepository>(relaxed = true)
        val viewModel = savedVideoViewModel(youtubeRepo = youtubeRepo)

        viewModel.resolveSavedVideo(savedYouTube.copy(type = "WALLPAPER"))
        viewModel.resolveSavedVideo(savedYouTube.copy(fullUrl = "https://media.example/watch?v=dQw4w9WgXcQ"))
        viewModel.resolveSavedVideo(savedReddit.copy(fullUrl = "https://media.example/abc123xyz/HLSPlaylist.m3u8"))
        advanceUntilIdle()

        assertNull(viewModel.getStreamUrl("yt_dQw4w9WgXcQ"))
        assertNull(viewModel.getStreamUrl("rd_1abc2de"))
        assertTrue(viewModel.resolvedIds.value.isEmpty())
        coVerify(exactly = 0) { youtubeRepo.getVideoStreamUrl(any()) }
    }

    @Test
    fun `the feed knows which videos are saved`() = runTest(dispatcher) {
        val viewModel = savedVideoViewModel(
            favoritesRepo = favoritesBackedBy(mutableListOf(savedYouTube, savedReddit)),
        )
        val collecting = launch { viewModel.favoriteVideoIds.collect {} }
        advanceUntilIdle()

        assertEquals(setOf("yt_dQw4w9WgXcQ", "rd_1abc2de"), viewModel.favoriteVideoIds.value)
        collecting.cancel()
    }

    @Test
    fun `resolveVideoLoadProgress keeps discovery open through a few empty batches then stops`() {
        val first = resolveVideoLoadProgress(previousEmptyLoadCount = 0, newItemCount = 0)
        val second = resolveVideoLoadProgress(previousEmptyLoadCount = first.emptyLoadCount, newItemCount = 0)
        val third = resolveVideoLoadProgress(previousEmptyLoadCount = second.emptyLoadCount, newItemCount = 0)

        // Rotating queries mean a single empty batch is not the end, so early empties stay loadable.
        assertTrue(first.hasMore)
        assertTrue(second.hasMore)
        assertTrue(third.hasMore)
        assertEquals(3, third.emptyLoadCount)

        // ...but once the empty streak reaches the backstop, pagination must terminate so the
        // auto-fill effect cannot spin loadMore forever on an exhausted/offline catalog.
        val atLimit = resolveVideoLoadProgress(
            previousEmptyLoadCount = MAX_CONSECUTIVE_EMPTY_VIDEO_LOADS - 1,
            newItemCount = 0,
        )
        assertEquals(MAX_CONSECUTIVE_EMPTY_VIDEO_LOADS, atLimit.emptyLoadCount)
        assertFalse(atLimit.hasMore)
    }

    @Test
    fun `resolveVideoLoadProgress resets empty streak after new results`() {
        val progress = resolveVideoLoadProgress(previousEmptyLoadCount = 2, newItemCount = 4)

        assertTrue(progress.hasMore)
        assertEquals(0, progress.emptyLoadCount)
    }

    @Test
    fun `resolvePexelsVideoQuery starts from first fallback query on page one`() {
        val query = resolvePexelsVideoQuery(
            page = 1,
            searchQuery = null,
            fallbackQueries = listOf("mobile wallpaper", "phone wallpaper", "abstract background"),
        )

        assertEquals("mobile wallpaper", query)
    }

    @Test
    fun `resolvePexelsOrientationParam omits orientation for all mode`() {
        assertNull(resolvePexelsOrientationParam(OrientationFilter.ALL))
        assertEquals("portrait", resolvePexelsOrientationParam(OrientationFilter.PORTRAIT))
        assertEquals("landscape", resolvePexelsOrientationParam(OrientationFilter.LANDSCAPE))
    }

    @Test
    fun `a search keeps what it found when none of it fits the filter`() {
        fun clip(id: String, width: Int, height: Int) = VideoWallpaperItem(
            id = id,
            title = id,
            thumbnailUrl = "https://example.com/$id.jpg",
            source = "YouTube",
            videoWidth = width,
            videoHeight = height,
        )
        val wide = clip("wide", 1920, 1080)
        val tall = clip("tall", 1080, 1920)
        val unknown = clip("unknown", 0, 0)

        assertEquals(
            listOf(wide),
            videosForOrientation(listOf(wide), OrientationFilter.PORTRAIT, searching = true),
        )
        assertEquals(
            listOf(tall),
            videosForOrientation(listOf(wide, tall), OrientationFilter.PORTRAIT, searching = true),
        )
        assertEquals(
            "unknown shapes pass, so the wide clip stays out",
            listOf(unknown),
            videosForOrientation(listOf(wide, unknown), OrientationFilter.PORTRAIT, searching = true),
        )
        assertEquals(
            "browsing stays strict",
            emptyList<VideoWallpaperItem>(),
            videosForOrientation(listOf(wide), OrientationFilter.PORTRAIT, searching = false),
        )
        assertEquals(listOf(wide), videosForOrientation(listOf(wide), OrientationFilter.ALL, searching = false))
        assertEquals(listOf(wide), videosForOrientation(listOf(wide, tall), OrientationFilter.LANDSCAPE, searching = false))
    }

    @Test
    fun `a title matches a search by every word, in any order`() {
        assertTrue(videoTitleMatchesSearch("Ocean waves at dusk", "waves ocean"))
        assertTrue(videoTitleMatchesSearch("OCEAN WAVES", "  ocean   waves "))
        assertFalse(videoTitleMatchesSearch("Ocean at dusk", "ocean waves"))
        assertTrue(videoTitleMatchesSearch("Anything", null))
        assertTrue(videoTitleMatchesSearch("Anything", "   "))
    }

    @Test
    fun `keepPexelsVideosAsEnhancement drops pexels-only batches`() {
        val items = keepPexelsVideosAsEnhancement(
            listOf(
                VideoWallpaperItem(
                    id = "px_1",
                    title = "by Mira",
                    thumbnailUrl = "https://example.com/px.jpg",
                    source = "Pexels",
                ),
            ),
        )

        assertTrue(items.isEmpty())
    }

    @Test
    fun `keepPexelsVideosAsEnhancement keeps pexels when fallback sources are present`() {
        val items = keepPexelsVideosAsEnhancement(
            listOf(
                VideoWallpaperItem(
                    id = "px_1",
                    title = "by Mira",
                    thumbnailUrl = "https://example.com/px.jpg",
                    source = "Pexels",
                ),
                VideoWallpaperItem(
                    id = "pbv_1",
                    title = "Aurora loop",
                    thumbnailUrl = "https://example.com/pb.jpg",
                    source = "Pixabay",
                ),
            ),
        )

        assertEquals(listOf("Pexels", "Pixabay"), items.map { it.source })
    }

    @Test
    fun `resolvePixabayVideoFetchSpec uses animation catalog when no search query exists`() {
        assertEquals(
            PixabayVideoFetchSpec(query = "abstract loop", videoType = "animation", page = 2),
            resolvePixabayVideoFetchSpec(searchQuery = null, page = 2),
        )
        assertEquals(30, resolvePixabayVideoFetchSpec(searchQuery = null, page = 2).perPage)
        assertEquals(
            PixabayVideoFetchSpec(query = "aurora", videoType = "all", page = 3),
            resolvePixabayVideoFetchSpec(searchQuery = "aurora", page = 3),
        )
    }

    @Test
    fun `video feed cache keys separate orientation focus and search`() {
        val portrait = videoFeedCacheKey("", OrientationFilter.PORTRAIT, VideoFocusFilter.BEST)
        val landscape = videoFeedCacheKey("", OrientationFilter.LANDSCAPE, VideoFocusFilter.BEST)
        val battery = videoFeedCacheKey("", OrientationFilter.PORTRAIT, VideoFocusFilter.LOW_BATTERY)
        val search = videoFeedCacheKey("ocean", OrientationFilter.PORTRAIT, VideoFocusFilter.BEST)

        assertNotEquals(portrait, landscape)
        assertNotEquals(portrait, battery)
        assertNotEquals(portrait, search)
        assertTrue(portrait.startsWith("video_feed_v2_"))
    }

    @Test
    fun `reddit motion feed groups follow the preset two subreddits at a time`() {
        val groups = resolveRedditMotionFeedGroups(RedditFeedDefault.MOTION.preset("Motion wallpapers"))
        val customGroups = resolveRedditMotionFeedGroups(motionPreset("CustomLoops,OLED_Motion,PixelCycles"))

        assertEquals(
            listOf(
                listOf("livewallpapers", "Cinemagraphs"),
                listOf("perfectloops", "phonewallpapers"),
                listOf("AnimatedPixelArt", "LivingBackgrounds"),
                listOf("wallpaperengine"),
            ),
            groups.map { it.subreddits },
        )
        assertEquals(
            listOf(listOf("CustomLoops", "OLED_Motion"), listOf("PixelCycles")),
            customGroups.map { it.subreddits },
        )
    }

    @Test
    fun `reddit motion feed url requests one hundred and continues after t3 cursor`() {
        val group = resolveRedditMotionFeedGroups(motionPreset("Cinemagraphs,perfectloops")).single()
        val after = redditAfterToken("rd_abc123")
        val url = Request.Builder()
            .url(redditRssMotionUrl(group, after))
            .build()
            .url

        assertEquals("100", url.queryParameter("limit"))
        assertEquals("100", url.queryParameter("count"))
        assertEquals("t3_abc123", url.queryParameter("after"))
        assertTrue(url.encodedPath.contains("Cinemagraphs+perfectloops"))
        assertTrue(url.encodedPath.endsWith("/new.json"))
        assertEquals("1", url.queryParameter("raw_json"))

        val deeperPage = Request.Builder()
            .url(redditRssMotionUrl(group, after, count = 300))
            .build()
            .url
        assertEquals("300", deeperPage.queryParameter("count"))
        assertNull("only Top takes a time window", url.queryParameter("t"))
    }

    @Test
    fun `a top preset asks reddit for its time window`() {
        val group = resolveRedditMotionFeedGroups(motionPreset("Cinemagraphs", sort = "top", timeWindow = "month")).single()
        val url = Request.Builder().url(redditRssMotionUrl(group, after = null)).build().url

        assertTrue(url.encodedPath.endsWith("/r/Cinemagraphs/top.json"))
        assertEquals("month", url.queryParameter("t"))
    }

    @Test
    fun `a minimum length drops short reddit clips and keeps the ones it can't measure`() {
        val preset = motionPreset("Cinemagraphs").copy(minDurationSeconds = 6)
        val short = redditEntry("short", "https://v.redd.it/abc123")
        val long = redditEntry("long", "https://v.redd.it/def456")
        val gif = redditEntry("gif", "https://i.redd.it/loop.gif")

        val kept = redditMotionEntriesFor(listOf(short, long, gif), preset, showAdultContent = false, lengths = mapOf("short" to 3, "long" to 9))

        assertEquals(listOf("long", "gif"), kept.map { it.id })
        assertEquals("abc123", redditHostedVideoId(short.mediaUrl))
        assertEquals("abc123", redditHostedVideoId("https://v.redd.it/abc123/HLSPlaylist.m3u8"))
        assertNull("a GIF's length isn't read", redditHostedVideoId(gif.mediaUrl))
    }

    @Test
    fun `reddit clips asking for a wallpaper stay out of the video feed`() {
        val preset = motionPreset("LivingBackgrounds")
        val loop = redditEntry("loop", "https://v.redd.it/abc123")
        val asking = redditEntry("asking", "https://v.redd.it/def456").copy(title = "Anyone know where to get this live wallpaper?")
        val flaired = redditEntry("flaired", "https://i.redd.it/x.gif").copy(flair = "Request")

        val kept = redditMotionEntriesFor(listOf(loop, asking, flaired), preset, showAdultContent = false)

        assertEquals(listOf("loop"), kept.map { it.id })
    }

    @Test
    fun `dash manifests give a clip length in whole seconds`() {
        assertEquals(12, dashManifestDurationSeconds("""<MPD minBufferTime="PT1.5S" mediaPresentationDuration="PT12.48S">"""))
        assertEquals(95, dashManifestDurationSeconds("""<MPD mediaPresentationDuration="PT1M35S">"""))
        assertEquals(1, dashManifestDurationSeconds("""<MPD mediaPresentationDuration="PT0.4S">"""))
        assertNull(dashManifestDurationSeconds("""<MPD mediaPresentationDuration="PT0S">"""))
        assertNull(dashManifestDurationSeconds("<MPD>"))
    }

    @Test
    fun `reddit motion cache keys carry the whole preset`() {
        val base = motionPreset("Cinemagraphs,perfectloops")
        val keys = listOf(
            base,
            base.copy(sort = "top"),
            base.copy(minDurationSeconds = 10),
            base.copy(includeAdult = true),
        ).map { preset -> redditRssMotionCacheKey(resolveRedditMotionFeedGroups(preset, showAdultContent = true).single(), after = null) }

        assertEquals("every change to the preset gets its own pages", keys.size, keys.toSet().size)
        assertEquals(
            "adult posts stay out while Show NSFW is off, so that preset reads the safe pages",
            redditRssMotionCacheKey(resolveRedditMotionFeedGroups(base).single(), after = null),
            redditRssMotionCacheKey(resolveRedditMotionFeedGroups(base.copy(includeAdult = true)).single(), after = null),
        )
    }

    @Test
    fun `bare reddit video urls resolve to public hls playlists`() {
        assertEquals(
            "https://v.redd.it/abc123/HLSPlaylist.m3u8",
            redditPlayableMotionUrl("https://v.redd.it/abc123"),
        )
        assertEquals(
            "https://i.redd.it/loop.gif",
            redditPlayableMotionUrl("https://i.redd.it/loop.gif"),
        )
        assertTrue(isHlsMotionUrl("https://v.redd.it/abc123/HLSPlaylist.m3u8?source=fallback"))
        assertFalse(isHlsMotionUrl("https://i.redd.it/loop.gif"))
    }

    @Test
    fun `reddit motion cache keys separate feed groups and cursors`() {
        val groups = resolveRedditMotionFeedGroups(motionPreset("livewallpapers,Cinemagraphs,perfectloops"))

        val firstPage = redditRssMotionCacheKey(groups[0], after = null)
        val continued = redditRssMotionCacheKey(groups[0], after = "t3_abc123")
        val otherGroup = redditRssMotionCacheKey(groups[1], after = null)

        assertNotEquals(firstPage, continued)
        assertNotEquals(firstPage, otherGroup)
        assertEquals("t3_abc123", redditAfterToken("t3_abc123"))
        assertNull(redditAfterToken("not/a/post"))
    }

    @Test
    fun `reddit motion selection skips exhausted groups without restarting them`() {
        val groups = resolveRedditMotionFeedGroups(motionPreset("livewallpapers,Cinemagraphs,perfectloops,phonewallpapers"))
        val selection = selectRedditMotionFeed(
            groups = groups,
            startIndex = 0,
            afters = mapOf(
                groups[0].key to null,
                groups[1].key to "t3_next",
            ),
        )

        assertEquals(groups[1], selection?.group)
        assertEquals("t3_next", selection?.after)
        assertEquals(2, selection?.nextSubIndex)
        assertNull(
            selectRedditMotionFeed(
                groups = groups,
                startIndex = 0,
                afters = groups.associate { it.key to null },
            ),
        )
    }

    @Test
    fun `reddit motion page ends on short raw listing or missing cursor`() {
        assertFalse(isRedditMotionPageExhausted(rawEntryCount = 100, nextAfter = "t3_next"))
        assertTrue(isRedditMotionPageExhausted(rawEntryCount = 99, nextAfter = "t3_last"))
        assertTrue(isRedditMotionPageExhausted(rawEntryCount = 100, nextAfter = null))
    }

    @Test
    fun `mapPixabayVideosToMetadata filters unsuitable videos and stores stream urls`() {
        val result = mapPixabayVideosToMetadata(
            listOf(
                pixabayVideo(id = 1, duration = 12, mediumUrl = "https://cdn.example.com/one.mp4"),
                pixabayVideo(id = 2, duration = 90, mediumUrl = "https://cdn.example.com/two.mp4"),
                pixabayVideo(id = 3, duration = 10, mediumUrl = ""),
            ),
            fallbackTitle = "Pixabay video",
        )

        assertEquals(listOf("pbv_1"), result.items.map { it.id })
        assertEquals("https://cdn.example.com/one.mp4", result.streamUrls["pbv_1"])
        assertEquals("Pixabay", result.items.first().source)
        assertEquals(720, result.items.first().videoHeight)
    }

    @Test
    fun `youtube mapper does not use thumbnail dimensions as video dimensions`() {
        val item = mapYouTubeVideoSearchItem(
            item = youtubeSearchItem(
                thumbnailWidth = 1280,
                thumbnailHeight = 720,
            ),
            metadata = null,
        )

        assertFalse(item.hasDimensions)
        assertEquals(0, item.videoWidth)
        assertEquals(0, item.videoHeight)
    }

    @Test
    fun `youtube mapper stores probed metadata when available`() {
        val item = mapYouTubeVideoSearchItem(
            item = youtubeSearchItem(duration = 45),
            metadata = YouTubeVideoMetadata(
                width = 1080,
                height = 1920,
                rotationDegrees = 90,
                durationSeconds = 12,
                mimeType = "video/mp4",
                videoCodec = "avc1.640028",
            ),
        )

        assertTrue(item.hasDimensions)
        assertEquals(1080, item.videoWidth)
        assertEquals(1920, item.videoHeight)
        assertEquals(90, item.videoRotationDegrees)
        assertEquals(12L, item.duration)
    }

    @Test
    fun `pixabay video cache round trips fresh metadata`() {
        val result = PixabayVideoMetadataResult(
            items = listOf(
                VideoWallpaperItem(
                    id = "pbv_42",
                    title = "aurora loop",
                    thumbnailUrl = "https://example.com/thumb.jpg",
                    source = "Pixabay",
                    duration = 14,
                    uploaderName = "maker",
                    popularity = 99,
                    videoWidth = 1080,
                    videoHeight = 1920,
                ),
            ),
            streamUrls = mapOf("pbv_42" to "https://example.com/video.mp4"),
        )
        val encoded = encodePixabayVideoCache(
            CachedPixabayVideoMetadata(
                result = result,
                cachedAtMs = 1_000L,
            ),
        )

        val decoded = decodePixabayVideoCache(encoded, nowMs = 2_000L)

        assertNotNull(decoded)
        assertEquals(result.items, decoded!!.result.items)
        assertEquals(result.streamUrls, decoded.result.streamUrls)
    }

    @Test
    fun `pixabay video cache rejects expired fresh reads but allows stale fallback`() {
        val encoded = encodePixabayVideoCache(
            CachedPixabayVideoMetadata(
                result = PixabayVideoMetadataResult(
                    items = listOf(
                        VideoWallpaperItem(
                            id = "pbv_stale",
                            title = "stale",
                            thumbnailUrl = "https://example.com/stale.jpg",
                            source = "Pixabay",
                        ),
                    ),
                    streamUrls = mapOf("pbv_stale" to "https://example.com/stale.mp4"),
                ),
                cachedAtMs = 1_000L,
            ),
        )
        val expiredNow = 1_000L + PIXABAY_VIDEO_CACHE_TTL_MS + 1L

        assertNull(decodePixabayVideoCache(encoded, nowMs = expiredNow, requireFresh = true))
        assertEquals(
            "pbv_stale",
            decodePixabayVideoCache(encoded, nowMs = expiredNow, requireFresh = false)
                ?.result
                ?.items
                ?.single()
                ?.id,
        )
    }

    @Test
    fun `reddit motion metadata uses shorter two hour freshness`() {
        val encoded = encodePixabayVideoCache(
            CachedPixabayVideoMetadata(
                result = PixabayVideoMetadataResult(
                    items = listOf(
                        VideoWallpaperItem(
                            id = "rd_abc123",
                            title = "Cinemagraph",
                            thumbnailUrl = "https://example.com/reddit.jpg",
                            source = "Reddit",
                        ),
                    ),
                    streamUrls = mapOf("rd_abc123" to "https://i.redd.it/loop.gif"),
                ),
                cachedAtMs = 1_000L,
            ),
        )
        val afterRedditTtl = 1_000L + REDDIT_RSS_MOTION_CACHE_TTL_MS + 1L

        assertNull(
            decodePixabayVideoCache(
                raw = encoded,
                nowMs = afterRedditTtl,
                requireFresh = true,
                freshnessTtlMs = REDDIT_RSS_MOTION_CACHE_TTL_MS,
            ),
        )
        assertNotNull(decodePixabayVideoCache(encoded, nowMs = afterRedditTtl, requireFresh = true))
    }

    @Test
    fun `reddit motion cache preserves raw cursor when the listing tail is non media`() {
        val children = listOf("""{"kind":"t3","data":{"id":"motion","title":"Loop","url":"https://i.redd.it/motion.gif"}}""") +
            List(99) { index ->
                """{"kind":"t3","data":{"id":"text$index","title":"Text tail $index","url":"https://www.reddit.com/r/Cinemagraphs/comments/text$index/"}}"""
            }
        val json = """{"kind":"Listing","data":{"after":"t3_text98","children":[${children.joinToString(",")}]}}"""
        val rssPage = parseRedditListingPage(json, "Cinemagraphs")
        val result = PixabayVideoMetadataResult(
            items = listOf(
                VideoWallpaperItem(
                    id = "rd_motion",
                    title = "Loop",
                    thumbnailUrl = "https://example.com/motion.jpg",
                    source = "Reddit",
                ),
            ),
            streamUrls = mapOf("rd_motion" to "https://i.redd.it/motion.gif"),
        )

        val decoded = decodePixabayVideoCache(
            raw = encodePixabayVideoCache(
                CachedPixabayVideoMetadata(
                    result = result,
                    cachedAtMs = 1_000L,
                    nextAfter = rssPage.nextAfter,
                    pageExhausted = isRedditMotionPageExhausted(rssPage.rawEntryCount, rssPage.nextAfter),
                ),
            ),
            nowMs = 2_000L,
        )

        assertEquals(100, rssPage.rawEntryCount)
        assertEquals("t3_text98", decoded?.nextAfter)
        assertEquals(false, decoded?.pageExhausted)
        assertEquals("rd_motion", decoded?.result?.items?.single()?.id)
    }

    @Test
    fun `pixabay video rate-limit backoff reads retry headers`() {
        assertEquals(11_000L, pixabayVideoRateLimitBackoffMillis(http429("Retry-After" to "11")))
        assertEquals(5_000L, pixabayVideoRateLimitBackoffMillis(http429("X-RateLimit-Reset" to "5")))
        assertNull(pixabayVideoRateLimitBackoffMillis(IllegalStateException("not rate limited")))
    }

    @Test
    fun `rethrowIfCancelled rethrows cancellation exceptions`() {
        val expected = CancellationException("cancelled")

        try {
            expected.rethrowIfCancelled()
            fail("Expected cancellation to be rethrown")
        } catch (actual: CancellationException) {
            assertSame(expected, actual)
        }
    }

    @Test
    fun `rethrowIfCancelled ignores ordinary failures`() {
        IllegalStateException("boom").rethrowIfCancelled()
    }

    @Test
    fun `isVideoWallpaperHidden matches sanitized moderation ids`() {
        val item = VideoWallpaperItem(
            id = "reddit/post/42",
            title = "Aurora",
            thumbnailUrl = "https://example.com/thumb.jpg",
            source = "Reddit",
        )

        assertTrue(
            isVideoWallpaperHidden(
                item = item,
                hiddenIds = setOf(sanitizeVoteKey(item.id)),
            )
        )
    }

    @Test
    fun `resolveVideoLoopRange preserves requested range when valid`() {
        val range = resolveVideoLoopRange(
            durationMs = 20_000,
            startFraction = 0.25f,
            endFraction = 0.75f,
        )

        assertEquals(5_000, range.startMs)
        assertEquals(15_000, range.endMs)
        assertEquals(10_000, range.durationMs)
    }

    @Test
    fun `resolveVideoLoopRange expands short selections to minimum loop`() {
        val range = resolveVideoLoopRange(
            durationMs = 10_000,
            startFraction = 0.5f,
            endFraction = 0.55f,
        )

        assertEquals(5_000, range.startMs)
        assertEquals(7_000, range.endMs)
        assertEquals(2_000, range.durationMs)
    }

    @Test
    fun `videoClipWindow keeps the chosen stretch and skips an empty one`() {
        assertEquals(1_250L to 4_750L, videoClipWindow(loopStartMs = 1_250, loopEndMs = 4_750))
        assertEquals(0L to 3_000L, videoClipWindow(loopStartMs = -5, loopEndMs = 3_000))
        assertNull(videoClipWindow(loopStartMs = 2_000, loopEndMs = 2_000))
    }

    @Test
    fun `timelineFrameTimes spreads bounded frame samples across duration`() {
        assertEquals(
            listOf(0L, 2_000L, 4_000L, 6_000L),
            timelineFrameTimes(durationMs = 6_001L, frameCount = 4),
        )
        assertEquals(emptyList<Long>(), timelineFrameTimes(durationMs = 0L, frameCount = 4))
        assertEquals(6, timelineFrameTimes(durationMs = 60_000L, frameCount = 20).size)
    }

    @Test
    fun `video feed queries survive the legacy search handler`() {
        // The video feed appends an orientation suffix to the user's search
        // text before handing it to NewPipe. Those queries carry spaces, and
        // the curated fallbacks carry punctuation, so the handler has to encode
        // them with the API 1 URLEncoder overload rather than NewPipe's own
        // API 33 one (issue #2). searchString must stay verbatim, because the
        // downstream junk-pattern and title filters match against it.
        val userQuery = "northern lights vertical wallpaper"
        val userHandler = createLegacyCompatibleYouTubeSearchHandler(userQuery)

        assertEquals(userQuery, userHandler.searchString)
        assertEquals(
            "https://www.youtube.com/results" +
                "?search_query=northern+lights+vertical+wallpaper&sp=8AEB",
            userHandler.url,
        )

        val curatedQuery = "4k live wallpaper loop (amoled) & dark"
        val curatedHandler = createLegacyCompatibleYouTubeSearchHandler(curatedQuery)

        assertEquals(curatedQuery, curatedHandler.searchString)
        assertEquals(
            "https://www.youtube.com/results" +
                "?search_query=4k+live+wallpaper+loop+%28amoled%29+%26+dark&sp=8AEB",
            curatedHandler.url,
        )
        assertEquals(emptyList<String>(), curatedHandler.contentFilters)
    }

    private fun motionPreset(subreddits: String, sort: String = "new", timeWindow: String = "week") = RedditFeedPreset(
        id = "motion",
        name = "Motion",
        mediaType = RedditFeedMediaType.VIDEO,
        subreddits = subreddits.split(','),
        sort = sort,
        timeWindow = timeWindow,
    )

    private fun redditEntry(id: String, mediaUrl: String) = RedditRssMediaEntry(
        id = id,
        title = "Loop $id",
        author = "maker",
        subreddit = "Cinemagraphs",
        sourcePageUrl = "https://www.reddit.com/r/Cinemagraphs/comments/$id/",
        thumbnailUrl = "",
        mediaUrl = mediaUrl,
        width = 0,
        height = 0,
    )

    private fun pixabayVideo(
        id: Long,
        duration: Int,
        mediumUrl: String,
    ) = PixabayVideo(
        id = id,
        tags = "aurora, loop, amoled",
        duration = duration,
        pictureId = "picture$id",
        videos = PixabayVideoFiles(
            medium = PixabayVideoFile(
                url = mediumUrl,
                width = 1280,
                height = 720,
            ),
        ),
        views = 123,
        user = "Pixabay maker",
    )

    private fun youtubeSearchItem(
        thumbnailWidth: Int = 0,
        thumbnailHeight: Int = 0,
        duration: Long = 16,
    ) = YouTubeVideoSearchItem(
        videoId = "abc123",
        title = "Aurora loop",
        thumbnailUrl = "https://img.youtube.com/vi/abc123/maxresdefault.jpg",
        thumbnailWidth = thumbnailWidth,
        thumbnailHeight = thumbnailHeight,
        duration = duration,
        uploaderName = "Channel",
        viewCount = 12_000,
    )

    private fun http429(vararg headers: Pair<String, String>): HttpException {
        val headerPairs = headers.flatMap { listOf(it.first, it.second) }.toTypedArray()
        val rawResponse = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://pixabay.com/api/videos/").build())
            .protocol(Protocol.HTTP_1_1)
            .code(429)
            .message("Too Many Requests")
            .headers(Headers.headersOf(*headerPairs))
            .build()
        return HttpException(Response.error<Any>("".toResponseBody(null), rawResponse))
    }
}
