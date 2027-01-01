package com.freevibe.ui.screens.videowallpapers

import android.content.Context
import android.content.SharedPreferences
import com.freevibe.R
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.DEFAULT_FIT_CANVAS_COLOR
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.FitCanvasMode
import com.freevibe.data.model.WALLPAPER_PRESENTATION_FILL
import com.freevibe.data.repository.CommunityReportRepository
import com.freevibe.data.repository.FavoritesRepository
import com.freevibe.data.repository.VideoRemoteRepository
import com.freevibe.data.repository.VoteRepository
import com.freevibe.data.repository.YouTubeRepository
import com.freevibe.data.repository.YouTubeVideoMetadata
import com.freevibe.service.Av1CodecSupport
import com.freevibe.service.SourceMetrics
import com.freevibe.service.VideoPreviewCache
import com.freevibe.service.VideoWallpaperStorage
import com.freevibe.service.YouTubeYtDlpRequestFactory
import com.freevibe.service.YtDlpUpdateManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.StreamingService
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler
import org.schabi.newpipe.extractor.search.SearchExtractor
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.atomic.AtomicInteger

/**
 * Drives the Videos feed through the view model's public entry points with a faked YouTube search.
 * It pins the load orchestration (what a load adds, how the query moves on, when a source counts as
 * failed), the load job's ownership and the stream URL cache's eviction, so the view model can be
 * split without changing any of it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoFeedLoadCharacterizationTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>(), any<Throwable>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
        // NewPipe is a static service locator, so the YouTube search is faked through it.
        mockkStatic(NewPipe::class)
        every { NewPipe.getService(any<Int>()) } throws IllegalStateException("NewPipe isn't initialised")
    }

    @After
    fun tearDown() {
        unmockkStatic(NewPipe::class)
        unmockkStatic(android.util.Log::class)
        Dispatchers.resetMain()
    }

    private val cacheValues: MutableMap<String, Any?> = java.util.Collections.synchronizedMap(mutableMapOf())

    private fun fakeContext(): Context {
        val context = mockk<Context>(relaxed = true)
        val cachePreferences = mockk<SharedPreferences>()
        val cacheEditor = mockk<SharedPreferences.Editor>()
        every { context.applicationContext } returns context
        every {
            context.getSharedPreferences("freevibe_pixabay_video_cache", Context.MODE_PRIVATE)
        } returns cachePreferences
        every { cachePreferences.getString(any(), any()) } answers {
            cacheValues[firstArg<String>()] as? String ?: secondArg()
        }
        every { cachePreferences.getLong(any(), any()) } answers {
            cacheValues[firstArg<String>()] as? Long ?: secondArg()
        }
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
        every { context.getString(R.string.video_wp_no_sources) } returns "NO_SOURCES"
        every { context.getString(R.string.video_wp_sources_unavailable) } returns "UNAVAILABLE"
        every { context.getString(R.string.video_wp_sources_limited) } returns "LIMITED"
        every { context.getString(R.string.video_wp_sources_stale) } returns "STALE"
        return context
    }

    private fun fakePrefs(youtube: Boolean = false): PreferencesManager = mockk(relaxed = true) {
        every { videoWallpaperPresentation } returns flowOf(WALLPAPER_PRESENTATION_FILL)
        every { videoFitCanvasMode } returns flowOf(FitCanvasMode.AMOLED_BLACK.preferenceValue)
        every { videoFitCanvasColor } returns flowOf(DEFAULT_FIT_CANVAS_COLOR)
        every { youtubeProviderEnabled } returns flowOf(youtube)
    }

    /** A YouTube repository that knows every clip is a 12 second portrait loop and where it streams from. */
    private fun fakeYouTube(
        metadata: suspend (videoId: String) -> YouTubeVideoMetadata? = { portraitLoop() },
    ): YouTubeRepository = mockk(relaxed = true) {
        coEvery { getVideoMetadata(any()) } coAnswers { metadata(firstArg()) }
        coEvery { getVideoStreamUrl(any()) } answers { "https://cdn.example.com/${firstArg<String>()}.mp4" }
    }

    private fun portraitLoop() = YouTubeVideoMetadata(width = 1080, height = 1920, durationSeconds = 12, mimeType = "video/mp4")

    /** Each YouTube search in turn finds the next list of video ids. */
    private fun youtubeSearchesFind(vararg batches: List<String>) {
        val extractors = batches.map { ids ->
            val items: List<InfoItem> = ids.map { id ->
                StreamInfoItem(0, "https://www.youtube.com/watch?v=$id", "Aurora loop $id", StreamType.VIDEO_STREAM).apply {
                    duration = 12
                    viewCount = 1_000
                    uploaderName = "maker"
                    thumbnails = listOf(Image("https://i.ytimg.com/vi/$id/hq.jpg", 1920, 1080, Image.ResolutionLevel.HIGH))
                }
            }
            mockk<SearchExtractor>(relaxed = true) {
                every { initialPage } returns ListExtractor.InfoItemsPage(items, null, emptyList())
            }
        }
        val service = mockk<StreamingService> {
            every { getSearchExtractor(any<SearchQueryHandler>()) } returnsMany extractors
        }
        every { NewPipe.getService(any<Int>()) } returns service
    }

    private fun viewModel(
        context: Context = fakeContext(),
        prefs: PreferencesManager = fakePrefs(),
        youtubeRepo: YouTubeRepository = fakeYouTube(),
        okHttpClient: OkHttpClient = mockk(relaxed = true),
    ) = VideoWallpapersViewModel(
        context = context,
        youtubeRepo = youtubeRepo,
        prefs = prefs,
        videoRemote = VideoRemoteRepository(context, okHttpClient),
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

    private fun loadJob(viewModel: VideoWallpapersViewModel): Job? =
        VideoWallpapersViewModel::class.java.getDeclaredField("loadJob")
            .apply { isAccessible = true }
            .get(viewModel) as? Job

    private fun loadGeneration(viewModel: VideoWallpapersViewModel): Long =
        VideoWallpapersViewModel::class.java.getDeclaredField("loadGeneration")
            .apply { isAccessible = true }
            .getLong(viewModel)

    private suspend fun awaitLoad(viewModel: VideoWallpapersViewModel) {
        while (true) {
            val job = loadJob(viewModel) ?: return
            job.join()
            if (loadJob(viewModel) == null) return
        }
    }

    @Test
    fun `a first load takes YouTube's clips, resolves their streams and moves the query on`() = runTest(dispatcher) {
        youtubeSearchesFind(listOf("a1", "b2"))
        val viewModel = viewModel(prefs = fakePrefs(youtube = true))

        assertTrue(viewModel.startFeed())
        awaitLoad(viewModel)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(setOf("yt_a1", "yt_b2"), state.items.map { it.id }.toSet())
        assertEquals(1, state.ytQueryIndex)
        assertNull(state.error)
        assertTrue(state.degradedSources.isEmpty())
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertNull(loadJob(viewModel))
        assertEquals("https://cdn.example.com/a1.mp4", viewModel.getStreamUrl("yt_a1"))
    }

    @Test
    fun `a refresh cancels the running load and the stale one can't touch the newer results`() = runTest(dispatcher) {
        youtubeSearchesFind(listOf("old"), listOf("new"))
        val started = AtomicInteger(0)
        val firstStarted = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        val youtube = fakeYouTube { videoId ->
            if (videoId == "old") {
                started.incrementAndGet()
                firstStarted.complete(Unit)
                // The first request outlives its cancellation, the way a slow network call does.
                withContext(NonCancellable) { firstGate.await() }
            } else if (videoId == "new") {
                started.incrementAndGet()
                secondStarted.complete(Unit)
                secondGate.await()
            }
            portraitLoop()
        }
        val viewModel = viewModel(prefs = fakePrefs(youtube = true), youtubeRepo = youtube)

        viewModel.startFeed()
        runCurrent()
        firstStarted.await()
        runCurrent()
        val firstJob = loadJob(viewModel)
        assertNotNull(firstJob)
        assertEquals(1L, loadGeneration(viewModel))
        assertTrue(viewModel.state.value.isLoading)

        viewModel.refresh()
        runCurrent()
        secondStarted.await()
        runCurrent()
        assertEquals(2L, loadGeneration(viewModel))
        assertTrue(firstJob!!.isCancelled)
        val secondJob = loadJob(viewModel)
        assertNotNull(secondJob)
        assertTrue(secondJob !== firstJob)

        // The stale load unwinds after the refresh took over. It must not clear the refresh's flags
        // or its job, and it must not publish its item.
        firstGate.complete(Unit)
        firstJob.join()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isRefreshing)
        assertTrue(viewModel.state.value.items.isEmpty())
        assertTrue(loadJob(viewModel) === secondJob)

        secondGate.complete(Unit)
        awaitLoad(viewModel)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("yt_new"), state.items.map { it.id })
        assertFalse(state.isRefreshing)
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertNull(loadJob(viewModel))
        assertEquals(2L, loadGeneration(viewModel))
        assertEquals(2, started.get())
    }

    @Test
    fun `YouTube failing leaves an empty feed, says so and keeps its query for the next try`() = runTest(dispatcher) {
        val viewModel = viewModel(prefs = fakePrefs(youtube = true))

        viewModel.startFeed()
        awaitLoad(viewModel)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.items.isEmpty())
        assertEquals(listOf("YouTube"), state.degradedSources)
        assertEquals("UNAVAILABLE", state.error)
        assertEquals(0, state.ytQueryIndex)
        assertEquals(1, state.emptyLoadCount)
        assertFalse(state.isLoading)
        verify(exactly = 1) { NewPipe.getService(any<Int>()) }
    }

    @Test
    fun `with no source turned on the feed says there is nothing to search`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.startFeed()
        awaitLoad(viewModel)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.items.isEmpty())
        assertEquals("NO_SOURCES", state.error)
        assertTrue(state.degradedSources.isEmpty())
        assertFalse(state.isLoading)
        verify(exactly = 0) { NewPipe.getService(any<Int>()) }
    }

    @Test
    fun `four empty batches in a row end discovery and a fifth load more does nothing`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.startFeed()
        awaitLoad(viewModel)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.hasMore)
        assertEquals(1, viewModel.state.value.emptyLoadCount)

        repeat(3) {
            viewModel.loadMore()
            awaitLoad(viewModel)
            advanceUntilIdle()
        }
        assertEquals(4, viewModel.state.value.emptyLoadCount)
        assertFalse(viewModel.state.value.hasMore)

        val generation = loadGeneration(viewModel)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(generation, loadGeneration(viewModel))
        assertNull(loadJob(viewModel))
    }

    private fun savedClip(index: Int) = FavoriteEntity(
        id = "rd_$index",
        source = "REDDIT",
        type = "VIDEO",
        thumbnailUrl = "https://b.thumbs.redditmedia.com/$index.jpg",
        fullUrl = "https://v.redd.it/clip$index/HLSPlaylist.m3u8",
        name = "Clip $index",
        uploaderName = "u/maker",
        sourcePageUrl = "https://www.reddit.com/r/LiveWallpapers/comments/$index/clip/",
    )

    @Test
    fun `the stream cache holds 200 and evicts the least recently used one with its resolved mark`() = runTest(dispatcher) {
        val viewModel = viewModel()

        for (index in 0 until 200) viewModel.resolveSavedVideo(savedClip(index))
        advanceUntilIdle()
        assertEquals(200, viewModel.resolvedIds.value.size)
        assertEquals("https://v.redd.it/clip0/HLSPlaylist.m3u8", viewModel.getStreamUrl("rd_0"))

        // Reading rd_0 made it the newest, so the next entry pushes rd_1 out instead.
        viewModel.resolveSavedVideo(savedClip(200))
        advanceUntilIdle()
        assertNull(viewModel.getStreamUrl("rd_1"))
        assertFalse("rd_1" in viewModel.resolvedIds.value)
        assertEquals("https://v.redd.it/clip0/HLSPlaylist.m3u8", viewModel.getStreamUrl("rd_0"))
        assertTrue("rd_0" in viewModel.resolvedIds.value)
        assertTrue("rd_200" in viewModel.resolvedIds.value)
        assertEquals(200, viewModel.resolvedIds.value.size)

        viewModel.resolveSavedVideo(savedClip(201))
        advanceUntilIdle()
        assertNull(viewModel.getStreamUrl("rd_2"))
        assertFalse("rd_2" in viewModel.resolvedIds.value)
        assertEquals(200, viewModel.resolvedIds.value.size)
    }

    @Test
    fun `changing the orientation or searching drops the cached streams`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.resolveSavedVideo(savedClip(1))
        advanceUntilIdle()
        assertEquals("https://v.redd.it/clip1/HLSPlaylist.m3u8", viewModel.getStreamUrl("rd_1"))

        viewModel.setOrientation(OrientationFilter.LANDSCAPE)
        assertNull(viewModel.getStreamUrl("rd_1"))
        assertTrue(viewModel.resolvedIds.value.isEmpty())
        assertTrue(viewModel.streamFailedIds.value.isEmpty())
        awaitLoad(viewModel)
        advanceUntilIdle()

        viewModel.resolveSavedVideo(savedClip(2))
        advanceUntilIdle()
        assertEquals("https://v.redd.it/clip2/HLSPlaylist.m3u8", viewModel.getStreamUrl("rd_2"))

        viewModel.search("rain")
        assertNull(viewModel.getStreamUrl("rd_2"))
        assertTrue(viewModel.resolvedIds.value.isEmpty())
        assertEquals("rain", viewModel.state.value.searchQuery)
        awaitLoad(viewModel)
        advanceUntilIdle()
    }

    @Test
    fun `a feed saved before Reddit, Pexels and Pixabay were retired shows only what's still a source`() = runTest(dispatcher) {
        youtubeSearchesFind(listOf("live2"))
        val asked = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val youtube = fakeYouTube {
            asked.complete(Unit)
            gate.await()
            portraitLoop()
        }
        val viewModel = viewModel(prefs = fakePrefs(youtube = true), youtubeRepo = youtube)
        fun cached(id: String, source: String) = VideoWallpaperItem(
            id = id,
            title = "Aurora loop",
            thumbnailUrl = "https://example.com/$id.jpg",
            source = source,
            duration = 12,
            videoWidth = 1080,
            videoHeight = 1920,
        )
        val key = viewModel.state.value.let { videoFeedCacheKey(it.searchQuery, it.orientation, it.focusFilter) }
        cacheValues[key] = encodeVideoFeedCache(
            CachedVideoFeed(
                result = VideoFeedMetadata(
                    items = listOf(
                        cached("rd_clip1", "Reddit"),
                        cached("pbv_1", "Pixabay"),
                        cached("px_7", "Pexels"),
                        cached("yt_live1", "YouTube"),
                    ),
                    streamUrls = mapOf(
                        "rd_clip1" to "https://v.redd.it/clip1/HLSPlaylist.m3u8",
                        "pbv_1" to "https://cdn.pixabay.com/video/pb1.mp4",
                        "px_7" to "https://videos.pexels.com/video-files/7/px7.mp4",
                        "yt_live1" to "https://cdn.example.com/live1.mp4",
                    ),
                ),
                cachedAtMs = System.currentTimeMillis(),
            ),
        )

        viewModel.startFeed()
        runCurrent()
        asked.await()
        runCurrent()
        assertEquals("the saved feed shows at once", listOf("yt_live1"), viewModel.state.value.items.map { it.id })
        assertNull(viewModel.getStreamUrl("rd_clip1"))
        assertNull(viewModel.getStreamUrl("pbv_1"))
        assertNull(viewModel.getStreamUrl("px_7"))

        gate.complete(Unit)
        awaitLoad(viewModel)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.items.all { it.source == "YouTube" })
    }
}
