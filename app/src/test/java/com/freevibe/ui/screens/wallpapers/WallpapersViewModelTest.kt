package com.freevibe.ui.screens.wallpapers

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.CommunityBlockReason
import com.freevibe.data.model.CommunityReportReason
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.DEFAULT_FIT_CANVAS_COLOR
import com.freevibe.data.model.FavoriteIdentity
import com.freevibe.data.model.FitCanvasMode
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.SearchHistoryEntity
import com.freevibe.data.model.WALLPAPER_PRESENTATION_FILL
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.model.WallpaperCollectionEntity
import com.freevibe.data.model.favoriteIdentity
import com.freevibe.data.model.stableKey
import com.freevibe.data.repository.CollectionRepository
import com.freevibe.data.repository.AiWallpaperRepository
import com.freevibe.data.repository.CommunityBlockRepository
import com.freevibe.data.repository.CommunityReportRepository
import com.freevibe.data.repository.FavoritesRepository
import com.freevibe.data.repository.OwnSourceException
import com.freevibe.data.repository.OwnSourceProblem
import com.freevibe.data.repository.OwnSourceRepository
import com.freevibe.data.repository.RedditHttpException
import com.freevibe.data.repository.RedditRepository
import com.freevibe.data.repository.RedditSearchPage
import com.freevibe.data.repository.SearchHistoryRepository
import com.freevibe.data.repository.VoteRepository
import com.freevibe.data.repository.WallpaperRepository
import com.freevibe.data.repository.WallpaperSearch
import com.freevibe.data.repository.WallpaperUploadRepository
import com.freevibe.service.ColorExtractor
import com.freevibe.service.DownloadManager
import com.freevibe.service.DualWallpaperService
import com.freevibe.service.OfflineFavoritesManager
import com.freevibe.service.SeasonalContentManager
import com.freevibe.service.SelectedContentHolder
import com.freevibe.service.testSelectedContentHolder
import com.freevibe.service.WallpaperApplier
import com.freevibe.service.WallpaperHistoryManager
import io.mockk.clearMocks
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WallpapersViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val ownSources = mockk<OwnSourceRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>(), any<Throwable>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
    }

    @After
    fun tearDown() {
        unmockkStatic(android.util.Log::class)
        Dispatchers.resetMain()
    }

    @Test
    fun `clearActiveFilter returns to previous wallpaper tab`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        coEvery { wallpaperRepo.getPexelsCurated(1) } returns emptyWallpaperResult()
        coEvery { wallpaperRepo.searchAll("mountain", 1) } returns WallpaperSearch(
            result = SearchResult(
                items = listOf(wallpaper("wh_search", color = "#112233")),
                totalCount = 1,
                currentPage = 1,
                hasMore = false,
            ),
            asked = setOf(ContentSource.WALLHAVEN),
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        viewModel.selectTab(WallpaperTab.PEXELS)
        advanceUntilIdle()
        viewModel.search("mountain")
        advanceUntilIdle()

        assertEquals(WallpaperTab.SEARCH, viewModel.state.value.selectedTab)
        assertEquals(WallpaperTab.PEXELS, viewModel.state.value.browseTab)

        viewModel.clearActiveFilter()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(WallpaperTab.PEXELS, state.selectedTab)
        assertEquals(WallpaperTab.PEXELS, state.browseTab)
        assertEquals("", state.query)
        assertNull(state.selectedColor)
    }

    @Test
    fun `findSimilarById resolves wallpaper from shared holder`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val selectedContent = testSelectedContentHolder()
        val source = wallpaper(id = "wh_123", color = "#112233")
        selectedContent.selectWallpaper(source, listOf(source))

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        coEvery { wallpaperRepo.findSimilar("123", 1) } returns SearchResult(
            items = listOf(wallpaper(id = "wh_like", color = "#112233")),
            totalCount = 1,
            currentPage = 1,
            hasMore = false,
        )
        coEvery { wallpaperRepo.searchByColor("112233", 1) } returns SearchResult(
            items = listOf(wallpaper(id = "wh_color", color = "#112233")),
            totalCount = 1,
            currentPage = 1,
            hasMore = false,
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            selectedContent = selectedContent,
        )

        viewModel.findSimilarById("wh_123")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(WallpaperTab.SEARCH, state.selectedTab)
        assertEquals("Similar", state.query)
        assertEquals(setOf("wh_like", "wh_color"), state.wallpapers.map { it.id }.toSet())
    }

    @Test
    fun `findSimilarById uses route identity when raw ids collide across providers`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val selectedContent = testSelectedContentHolder()
        val pexelsWallpaper = wallpaper(
            id = "shared_42",
            color = "#112233",
            source = ContentSource.PEXELS,
            fullUrl = "https://example.com/pexels-shared_42.jpg",
        )
        val pixabayWallpaper = wallpaper(
            id = "shared_42",
            color = "#445566",
            source = ContentSource.PIXABAY,
            fullUrl = "https://example.com/pixabay-shared_42.jpg",
        )
        selectedContent.selectWallpaper(pexelsWallpaper, listOf(pexelsWallpaper, pixabayWallpaper))

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        coEvery { wallpaperRepo.searchByColor("445566", 1) } returns SearchResult(
            items = listOf(
                wallpaper(
                    id = "pixabay_like",
                    color = "#445566",
                    source = ContentSource.PIXABAY,
                    fullUrl = "https://example.com/pixabay-like.jpg",
                )
            ),
            totalCount = 1,
            currentPage = 1,
            hasMore = false,
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            selectedContent = selectedContent,
        )

        viewModel.findSimilarById(
            wallpaperId = "shared_42",
            source = ContentSource.PIXABAY,
            fullUrl = "https://example.com/pixabay-shared_42.jpg",
        )
        advanceUntilIdle()

        coVerify(exactly = 1) { wallpaperRepo.searchByColor("445566", 1) }
        coVerify(exactly = 0) { wallpaperRepo.searchByColor("112233", 1) }
        assertEquals(listOf("pixabay_like"), viewModel.state.value.wallpapers.map { it.id })
    }

    @Test
    fun `refresh preserves discover feed but updates pagination when refreshed results are empty`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val seededWallpaper = wallpaper(id = "wh_seed", color = "#101820")

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        coEvery { wallpaperRepo.getDiscover(any(), any()) } returnsMany listOf(
            SearchResult(
                items = listOf(seededWallpaper),
                totalCount = 1,
                currentPage = 1,
                hasMore = true,
            ),
            emptyWallpaperResult(),
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        advanceUntilIdle()
        assertEquals(listOf("wh_seed"), viewModel.state.value.wallpapers.map { it.id })

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("wh_seed"), state.wallpapers.map { it.id })
        assertEquals(false, state.hasMore)
        assertNull(state.error)
    }

    @Test
    fun `reddit cooldown retry does not repeat discover provider fan out`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        val secondary = wallpaper(id = "wh_secondary", color = "#101820")
        val reddit = wallpaper(
            id = "reddit_retry",
            color = "#202830",
            source = ContentSource.REDDIT,
        )

        stubCommonDependencies(wallpaperRepo, redditRepo)
        coEvery { cacheManager.getByIds(any()) } returns emptyList()
        coEvery { wallpaperRepo.getDiscover(1, any()) } returns SearchResult(
            items = listOf(secondary),
            totalCount = 1,
            currentPage = 1,
            hasMore = false,
        )
        coEvery {
            redditRepo.getMultiSubreddit(page = 1, preset = null)
        } returnsMany listOf(
            SearchResult(emptyList(), -1, 1, true),
            SearchResult(listOf(reddit), -1, 1, false),
        )
        coEvery { redditRepo.retryDelayMs() } returns 0L

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            cacheManagerOverride = cacheManager,
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        advanceUntilIdle()

        coVerify(exactly = 1) { wallpaperRepo.getDiscover(1, any()) }
        coVerify(exactly = 2) { redditRepo.getMultiSubreddit(page = 1, preset = null) }
        assertEquals(listOf("reddit_retry", "wh_secondary"), viewModel.state.value.wallpapers.map { it.id })
        assertEquals(false, viewModel.state.value.hasMore)
    }

    @Test
    fun `reddit disabled keeps daily pick on active sources and redirects reddit tab to discover`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )
        coEvery { wallpaperRepo.getWallpaperOfTheDay() } returns wallpaper(
            id = "bing_daily",
            color = "#101820",
            source = ContentSource.BING,
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            redditProviderEnabled = false,
        )

        advanceUntilIdle()
        assertEquals("bing_daily", viewModel.dailyPick.value?.id)
        coVerify(exactly = 0) { redditRepo.getDailyTopWallpaper() }

        viewModel.selectTab(WallpaperTab.REDDIT)
        advanceUntilIdle()

        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 0) { redditRepo.getMultiSubreddit() }
    }

    @Test
    fun `disabled pexels and pixabay tabs redirect to discover`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
        )

        advanceUntilIdle()

        viewModel.selectTab(WallpaperTab.PEXELS)
        advanceUntilIdle()
        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 0) { wallpaperRepo.getPexelsCurated(any()) }

        viewModel.selectTab(WallpaperTab.PIXABAY)
        advanceUntilIdle()
        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 0) { wallpaperRepo.getPixabay(any(), any()) }
    }

    @Test
    fun `the palette reads the shown image from cache once and retries when it lands`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        val url = "https://w.wallhaven.cc/full/ab/wallhaven-ab.jpg"
        val palette = ColorExtractor.WallpaperPalette(dominantColor = 0x112233)
        val extractor = mockk<ColorExtractor>()
        // The first read comes before the image is cached; the second after it lands.
        coEvery { extractor.extractFromUrl(url, false) } returnsMany listOf(null, palette)
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo, colorExtractorOverride = extractor)

        viewModel.extractColors(url)
        advanceUntilIdle()
        viewModel.extractColors(url)
        viewModel.onWallpaperImageLoaded("https://w.wallhaven.cc/full/cd/other.jpg")
        advanceUntilIdle()
        assertNull(viewModel.colorPalette.value)

        viewModel.onWallpaperImageLoaded(url)
        advanceUntilIdle()

        assertEquals(palette, viewModel.colorPalette.value)
        coVerify(exactly = 2) { extractor.extractFromUrl(url, false) }
        coVerify(exactly = 0) { extractor.extractFromUrl(any(), true) }
    }

    @Test
    fun `an image that lands while the first palette read runs still gets a palette`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        val url = "https://w.wallhaven.cc/full/ab/wallhaven-ab.jpg"
        val palette = ColorExtractor.WallpaperPalette(dominantColor = 0x445566)
        val firstRead = CompletableDeferred<ColorExtractor.WallpaperPalette?>()
        var reads = 0
        val extractor = mockk<ColorExtractor>()
        coEvery { extractor.extractFromUrl(url, false) } coAnswers {
            reads++
            if (reads == 1) firstRead.await() else palette
        }
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo, colorExtractorOverride = extractor)

        viewModel.extractColors(url)
        viewModel.onWallpaperImageLoaded(url)
        firstRead.complete(null)
        advanceUntilIdle()

        assertEquals(palette, viewModel.colorPalette.value)
        assertEquals(2, reads)
    }

    @Test
    fun `a swipe while the first palette read runs never lands that wallpaper's colors`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        val first = "https://w.wallhaven.cc/full/ab/wallhaven-ab.jpg"
        val second = "https://w.wallhaven.cc/full/cd/wallhaven-cd.jpg"
        val firstPalette = ColorExtractor.WallpaperPalette(dominantColor = 0x112233)
        val secondPalette = ColorExtractor.WallpaperPalette(dominantColor = 0x445566)
        val firstRead = CompletableDeferred<ColorExtractor.WallpaperPalette?>()
        val extractor = mockk<ColorExtractor>()
        coEvery { extractor.extractFromUrl(first, false) } coAnswers { firstRead.await() }
        coEvery { extractor.extractFromUrl(second, false) } returns secondPalette
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo, colorExtractorOverride = extractor)

        viewModel.extractColors(first)
        viewModel.onWallpaperImageLoaded(first)
        viewModel.extractColors(second)
        advanceUntilIdle()
        firstRead.complete(firstPalette)
        advanceUntilIdle()

        assertEquals(secondPalette, viewModel.colorPalette.value)
    }

    @Test
    fun `Newest counts keys, not just switches`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        // Pixabay is switched on but has no key, and Pexels has one.
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            redditProviderEnabled = false,
            keyed = setOf(ContentSource.PEXELS),
        )

        advanceUntilIdle()

        assertFalse(viewModel.state.value.newestAvailable)
        viewModel.selectTab(WallpaperTab.NEWEST)
        advanceUntilIdle()
        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 0) { wallpaperRepo.getNewest(any()) }
    }

    @Test
    fun `color tone only shows while Wallhaven can run it or a color is on`() {
        assertTrue(wallpaperColorToneAvailable(wallhavenEnabled = true, selectedColor = null))
        assertFalse(wallpaperColorToneAvailable(wallhavenEnabled = false, selectedColor = null))
        assertTrue("so the color can be cleared", wallpaperColorToneAvailable(wallhavenEnabled = false, selectedColor = "#112233"))
    }

    @Test
    fun `related looks leave out provider labels and Reddit's subreddit`() {
        fun tagged(source: ContentSource, vararg tags: String) =
            wallpaper("id", color = "#112233", source = source).copy(tags = tags.toList())

        assertEquals(emptyList<String>(), tagged(ContentSource.REDDIT, "reddit", "wallpapers").relatedLookTags())
        assertEquals(emptyList<String>(), tagged(ContentSource.BING, "bing", "daily", "curated").relatedLookTags())
        assertEquals(listOf("space"), tagged(ContentSource.NASA, "nasa", "apod", "space").relatedLookTags())
        assertEquals(
            (1..8).map { "tag$it" },
            tagged(ContentSource.WALLHAVEN, *Array(10) { "tag${it + 1}" }).relatedLookTags(),
        )
    }

    @Test
    fun `a search finds Reddit wallpapers with only Reddit switched on`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.searchWallpapers("temple", 1) } returns RedditSearchPage(
            result = SearchResult(
                items = listOf(wallpaper("rd_temple", color = "#112233", source = ContentSource.REDDIT)),
                totalCount = -1,
                currentPage = 1,
                hasMore = true,
            ),
            waiting = false,
        )
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )
        advanceUntilIdle()

        viewModel.search("temple")
        advanceUntilIdle()

        assertEquals(listOf("rd_temple"), viewModel.state.value.wallpapers.map { it.id })
        assertFalse(viewModel.state.value.waitingForReddit)
    }

    @Test
    fun `a search Reddit holds back says it's waiting, then fills in`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.retryDelayMs() } returns 60_000L
        coEvery { redditRepo.searchWallpapers("temple", 1) } returns RedditSearchPage(
            result = emptyWallpaperResult().copy(hasMore = true),
            waiting = true,
        ) andThen RedditSearchPage(
            result = SearchResult(
                items = listOf(wallpaper("rd_temple", color = "#112233", source = ContentSource.REDDIT)),
                totalCount = -1,
                currentPage = 1,
                hasMore = false,
            ),
            waiting = false,
        )
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        advanceUntilIdle()

        viewModel.search("temple")
        runCurrent()
        assertTrue(viewModel.state.value.waitingForReddit)
        assertTrue(viewModel.state.value.wallpapers.isEmpty())

        advanceTimeBy(61_000L)
        runCurrent()

        assertFalse(viewModel.state.value.waitingForReddit)
        assertEquals(listOf("rd_temple"), viewModel.state.value.wallpapers.map { it.id })
    }

    @Test
    fun `a home feed with only Reddit on says so when Reddit turns it away`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.getMultiSubreddit(page = any(), preset = null) } throws RedditHttpException(403)
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.wallpapers.isEmpty())
        assertEquals(REDDIT_BLOCKED, viewModel.state.value.error)
    }

    @Test
    fun `a blocked Reddit hands a fresh install's home feed to the default sources`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.getMultiSubreddit(page = any(), preset = null) } throws RedditHttpException(403)
        coEvery { wallpaperRepo.getDiscover(any(), any()) } returns SearchResult(
            items = listOf(wallpaper(id = "lemmy_aurora", color = "#102040", source = ContentSource.LEMMY)),
            totalCount = 1,
            currentPage = 1,
            hasMore = true,
        )
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        advanceUntilIdle()

        assertEquals(listOf("lemmy_aurora"), viewModel.state.value.wallpapers.map { it.id })
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `Popular asks Commons alongside Reddit, once`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.getMultiSubreddit(page = any(), preset = null) } coAnswers {
            delay(30_000L)
            throw RedditHttpException(403)
        }
        coEvery { wallpaperRepo.getDiscover(any(), any()) } returns SearchResult(
            items = listOf(wallpaper(id = "commons_1", color = "#102040", source = ContentSource.WIKIMEDIA)),
            totalCount = 1,
            currentPage = 1,
            hasMore = true,
        )
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            wikimediaProviderEnabled = true,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        runCurrent()
        coVerify(exactly = 1) { wallpaperRepo.getDiscover(any(), any()) }

        advanceUntilIdle()
        assertEquals(listOf("commons_1"), viewModel.state.value.wallpapers.map { it.id })
        coVerify(exactly = 1) { wallpaperRepo.getDiscover(any(), any()) }
    }

    @Test
    fun `a Reddit page held back by its one-a-minute budget hands the home feed to the default sources`() = runTest(dispatcher) {
        // Retry right after a failed first load: Reddit's budget is spent, so the page comes back
        // empty without a request, and Popular used to say nothing was ready.
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        holdRedditBackForAMinute(redditRepo)
        coEvery { wallpaperRepo.getDiscover(any(), any()) } returns SearchResult(
            items = listOf(wallpaper(id = "lemmy_aurora", color = "#102040", source = ContentSource.LEMMY)),
            totalCount = 1,
            currentPage = 1,
            hasMore = true,
        )
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        runCurrent()

        assertEquals(listOf("lemmy_aurora"), viewModel.state.value.wallpapers.map { it.id })
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a held-back Reddit page with the phone offline says so instead of an empty feed`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        holdRedditBackForAMinute(redditRepo)
        coEvery { wallpaperRepo.getDiscover(any(), any()) } throws java.net.UnknownHostException("lemmy.world")
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        runCurrent()

        assertTrue(viewModel.state.value.wallpapers.isEmpty())
        assertEquals(NO_INTERNET, viewModel.state.value.error)
    }

    @Test
    fun `a Reddit-only home feed that works never asks the other sources`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.getMultiSubreddit(page = any(), preset = null) } returns SearchResult(
            items = listOf(wallpaper(id = "rd_lake", color = "#204060", source = ContentSource.REDDIT)),
            totalCount = -1,
            currentPage = 1,
            hasMore = false,
        )
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        advanceUntilIdle()

        assertEquals(listOf("rd_lake"), viewModel.state.value.wallpapers.map { it.id })
        coVerify(exactly = 0) { wallpaperRepo.getDiscover(any(), any()) }
    }

    @Test
    fun `a blocked Reddit leaves the other sources' wallpapers on the home feed`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.getMultiSubreddit(page = any(), preset = null) } throws RedditHttpException(403)
        coEvery { wallpaperRepo.getDiscover(any(), any()) } returns SearchResult(
            items = listOf(wallpaper(id = "wh_forest", color = "#203020")),
            totalCount = 1,
            currentPage = 1,
            hasMore = false,
        )
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)

        viewModel.handleRouteFilters(query = null, color = null, similarId = null)
        advanceUntilIdle()

        assertEquals(listOf("wh_forest"), viewModel.state.value.wallpapers.map { it.id })
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a search Reddit turns away says so when nothing else found anything`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.searchWallpapers("temple", 1) } throws RedditHttpException(200, blocked = true)
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
            pexelsProviderEnabled = false,
            pixabayProviderEnabled = false,
            keyed = emptySet(),
        )
        advanceUntilIdle()

        viewModel.search("temple")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.wallpapers.isEmpty())
        assertEquals("No answer from Reddit. $REDDIT_BLOCKED", viewModel.state.value.error)
        assertFalse(viewModel.state.value.searchNeedsSource)
    }

    @Test
    fun `a search every source failed names them all`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { wallpaperRepo.searchAll("forest", 1) } returns WallpaperSearch(
            result = emptyWallpaperResult(),
            asked = setOf(ContentSource.WIKIMEDIA, ContentSource.WALLHAVEN),
            failures = mapOf(
                ContentSource.WIKIMEDIA to java.net.UnknownHostException(),
                ContentSource.WALLHAVEN to java.net.UnknownHostException(),
            ),
        )
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo, redditProviderEnabled = false)
        advanceUntilIdle()

        viewModel.search("forest")
        advanceUntilIdle()

        assertEquals("No answer from Wikimedia Commons, Wallhaven. $NO_INTERNET", viewModel.state.value.error)
        assertFalse(viewModel.state.value.searchNeedsSource)
    }

    @Test
    fun `a source that answers with nothing is no error, whatever the others did`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.searchWallpapers("zzz", 1) } throws RedditHttpException(403)
        coEvery { wallpaperRepo.searchAll("zzz", 1) } returns WallpaperSearch(emptyWallpaperResult(), asked = setOf(ContentSource.WALLHAVEN))
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        advanceUntilIdle()

        viewModel.search("zzz")
        advanceUntilIdle()

        assertNull(viewModel.state.value.error)
        assertFalse(viewModel.state.value.searchNeedsSource)
    }

    @Test
    fun `a search nobody can answer offers Wallhaven, and turning it on searches again`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { wallpaperRepo.searchAll("anime", 1) } returns
            WallpaperSearch(emptyWallpaperResult(), asked = emptySet()) andThen
            WallpaperSearch(
                result = emptyWallpaperResult().copy(items = listOf(wallpaper("wh_anime", color = "#112233"))),
                asked = setOf(ContentSource.WALLHAVEN),
            )
        var turnedOn = false
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
            redditProviderEnabled = false,
            onWallhavenSwitched = { turnedOn = it },
        )
        advanceUntilIdle()

        viewModel.search("anime")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.searchNeedsSource)
        assertEquals(NEEDS_SOURCE, viewModel.state.value.error)

        viewModel.turnOnWallhaven()
        advanceUntilIdle()
        assertTrue(turnedOn)
        assertFalse(viewModel.state.value.searchNeedsSource)
        assertNull(viewModel.state.value.error)
        assertEquals(listOf("wh_anime"), viewModel.state.value.wallpapers.map { it.id })
    }

    @Test
    fun `a new search stops the old one's retry`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        coEvery { redditRepo.retryDelayMs() } returns 60_000L
        coEvery { redditRepo.searchWallpapers("temple", 1) } returns RedditSearchPage(
            result = emptyWallpaperResult().copy(hasMore = true),
            waiting = true,
        )
        coEvery { redditRepo.searchWallpapers("mountain", 1) } returns RedditSearchPage(
            result = SearchResult(
                items = listOf(wallpaper("rd_mountain", color = "#112233", source = ContentSource.REDDIT)),
                totalCount = -1,
                currentPage = 1,
                hasMore = false,
            ),
            waiting = false,
        )
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        advanceUntilIdle()

        viewModel.search("temple")
        runCurrent()
        viewModel.search("mountain")
        advanceTimeBy(61_000L)
        runCurrent()

        assertEquals(listOf("rd_mountain"), viewModel.state.value.wallpapers.map { it.id })
        coVerify(exactly = 1) { redditRepo.searchWallpapers("temple", 1) }
    }

    @Test
    fun `another feed's held back request doesn't keep a search retrying`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        every { redditRepo.hasDeferredRequest() } returns true
        coEvery { redditRepo.retryDelayMs() } returns 60_000L
        coEvery { redditRepo.searchWallpapers("temple", 1) } returns RedditSearchPage(
            result = emptyWallpaperResult(),
            waiting = false,
        )
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        runCurrent()

        viewModel.search("temple")
        advanceTimeBy(600_000L)
        runCurrent()

        assertFalse(viewModel.state.value.waitingForReddit)
        coVerify(exactly = 1) { redditRepo.searchWallpapers("temple", 1) }
    }

    @Test
    fun `repeating a search starts it from the top`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        advanceUntilIdle()
        clearMocks(redditRepo, answers = false)

        viewModel.search("temple")
        advanceUntilIdle()
        verify(exactly = 1) { redditRepo.resetPagination(false) }

        viewModel.refresh()
        advanceUntilIdle()
        verify(exactly = 1) { redditRepo.resetPagination(true) }
    }

    @Test
    fun `wallhaven disabled redirects tab and blocks wallhaven only actions`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallhavenProviderEnabled = false,
        )

        advanceUntilIdle()

        viewModel.selectTab(WallpaperTab.WALLHAVEN)
        advanceUntilIdle()
        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 0) { wallpaperRepo.getWallhaven(any(), any(), any()) }

        viewModel.searchByColor("112233")
        advanceUntilIdle()
        assertEquals("Wallhaven source is disabled in Settings", viewModel.state.value.error)
        coVerify(exactly = 0) { wallpaperRepo.searchByColor(any(), any()) }

        viewModel.loadRandom()
        advanceUntilIdle()
        assertEquals("Wallhaven source is disabled in Settings", viewModel.state.value.error)
        coVerify(exactly = 0) { wallpaperRepo.getRandomWallhaven() }
    }

    @Test
    fun `similar is only offered when wallhaven has something to search with`() {
        val reddit = wallpaper(id = "rd_1", color = "#101820", source = ContentSource.REDDIT)
        val wallhaven = wallpaper(id = "wh_1", color = "#101820")

        assertEquals(true, reddit.canFindSimilar(wallhavenEnabled = true))
        assertEquals(false, reddit.canFindSimilar(wallhavenEnabled = false))
        assertEquals(false, reddit.copy(colors = emptyList()).canFindSimilar(wallhavenEnabled = true))
        assertEquals(true, wallhaven.copy(colors = emptyList()).canFindSimilar(wallhavenEnabled = true))
        assertEquals(false, wallhaven.canFindSimilar(wallhavenEnabled = false))
    }

    @Test
    fun `a second tap on the same filter searches again but the screen coming back does not`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        advanceUntilIdle()

        viewModel.handleRouteFilters(query = null, color = "112233", request = "first")
        advanceUntilIdle()
        viewModel.selectTab(WallpaperTab.DISCOVER)
        advanceUntilIdle()

        viewModel.handleRouteFilters(query = null, color = "112233", request = "first")
        advanceUntilIdle()
        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 1) { wallpaperRepo.searchByColor("112233", 1) }

        viewModel.handleRouteFilters(query = null, color = "112233", request = "second")
        advanceUntilIdle()
        assertEquals(WallpaperTab.COLOR, viewModel.state.value.selectedTab)
        coVerify(exactly = 2) { wallpaperRepo.searchByColor("112233", 1) }
    }

    @Test
    fun `community disabled skips top votes and redirects community tab to discover`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val voteRepo = mockk<VoteRepository>().also {
            every { it.hiddenIds } returns flowOf(emptySet())
            every { it.sanitizeKey(any()) } answers {
                firstArg<String>().replace(Regex("[.#$\\[\\]/]"), "_")
            }
            coEvery { it.getTopVotedIds(any()) } returns listOf("WALLPAPER::COMMUNITY::cw_one" to 4)
        }

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            voteRepoOverride = voteRepo,
            communityProviderEnabled = false,
        )

        advanceUntilIdle()
        assertTrue(viewModel.topVoted.value.isEmpty())
        coVerify(exactly = 0) { voteRepo.getTopVotedIds(any()) }

        viewModel.selectTab(WallpaperTab.COMMUNITY)
        advanceUntilIdle()

        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
    }

    @Test
    fun `the user's own sources keep their order, and one that fails says which and why`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo, redditRepo)
        val mine = listOf("b", "a").map { wallpaper(id = it, color = "#223344", source = ContentSource.SELF_HOSTED) }
        val nas = OwnSource("nas", "https://nas.example.test/walls/")
        coEvery { ownSources.getWallpapers() } returns SearchResult(mine, totalCount = 2, currentPage = 1, hasMore = false) andThenThrows
            OwnSourceException(nas, OwnSourceProblem.SIGN_IN)
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            ownSourcesEnabled = true,
        )
        advanceUntilIdle()

        viewModel.selectTab(WallpaperTab.OWN)
        advanceUntilIdle()
        assertEquals(mine, viewModel.state.value.wallpapers)

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals("nas.example.test/walls: refused", viewModel.state.value.error)
        assertEquals(WallpaperTab.OWN.name, viewModel.state.value.errorSource)
    }

    @Test
    fun `the own sources tab opens nothing while they're off`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        stubCommonDependencies(wallpaperRepo, redditRepo)
        val viewModel = createViewModel(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        advanceUntilIdle()

        viewModel.selectTab(WallpaperTab.OWN)
        advanceUntilIdle()

        assertEquals(WallpaperTab.DISCOVER, viewModel.state.value.selectedTab)
        coVerify(exactly = 0) { ownSources.getWallpapers() }
    }

    @Test
    fun `reportWallpaper submits report metadata`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val reportRepo = mockk<CommunityReportRepository>()
        stubCommonDependencies(wallpaperRepo, redditRepo)
        coEvery { reportRepo.submitReport(any()) } returns Result.success("report-1")

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            reportRepoOverride = reportRepo,
        )
        advanceUntilIdle()
        val wallpaper = wallpaper(id = "cw_1", source = ContentSource.COMMUNITY, color = "#223344")
            .copy(communityUploaderId = "creator-1")

        viewModel.reportWallpaper(wallpaper, CommunityReportReason.SOURCE_REMOVED, "gone upstream")
        advanceUntilIdle()

        assertEquals("Report submitted", viewModel.state.value.applySuccess)
        coVerify {
            reportRepo.submitReport(
                match {
                        it.contentId == wallpaper.stableKey() &&
                        it.contentType == "WALLPAPER" &&
                        it.reason == CommunityReportReason.SOURCE_REMOVED &&
                        it.uploaderUid == "creator-1"
                },
            )
        }
    }

    @Test
    fun `reportWallpaper submits generated content report when community source is disabled`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val reportRepo = mockk<CommunityReportRepository>()
        stubCommonDependencies(wallpaperRepo, redditRepo)
        coEvery { reportRepo.submitReport(any()) } returns Result.success("report-1")

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            reportRepoOverride = reportRepo,
            communityProviderEnabled = false,
        )
        val wallpaper = wallpaper(id = "generated-1", source = ContentSource.AI_GENERATED, color = "#223344")
            .copy(fullUrl = "file:///cache/generated-1.png")

        viewModel.reportWallpaper(wallpaper, CommunityReportReason.OFFENSIVE, "offensive output")
        advanceUntilIdle()

        assertEquals("Report submitted", viewModel.state.value.applySuccess)
        coVerify {
            reportRepo.submitReport(
                match {
                    it.contentId == wallpaper.stableKey() &&
                        it.contentType == "WALLPAPER" &&
                        it.contentSource == ContentSource.AI_GENERATED &&
                        it.reason == CommunityReportReason.OFFENSIVE &&
                        it.sourceUrl == "" &&
                        it.license == "Generated wallpaper" &&
                        it.uploaderName == "Aura generated wallpaper" &&
                        it.uploaderUid == ""
                },
            )
        }
    }

    @Test
    fun `blockCommunityWallpaper writes block and removes matching uploader wallpapers`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val uploadRepo = mockk<WallpaperUploadRepository>(relaxed = true)
        val blockRepo = mockk<CommunityBlockRepository>()
        val blocked = wallpaper("cw_blocked", color = "#112233", source = ContentSource.COMMUNITY)
            .copy(communityUploaderId = "creator/1")
        val sameCreator = wallpaper("cw_same", color = "#223344", source = ContentSource.COMMUNITY)
            .copy(communityUploaderId = "creator.1")
        val keep = wallpaper("cw_keep", color = "#334455", source = ContentSource.COMMUNITY)
            .copy(communityUploaderId = "creator-2")

        stubCommonDependencies(wallpaperRepo, redditRepo)
        coEvery { uploadRepo.getCommunityWallpapers() } returns SearchResult(
            items = listOf(blocked, sameCreator, keep),
            totalCount = 3,
            currentPage = 1,
            hasMore = false,
        )
        coEvery { blockRepo.blockUser("creator/1", CommunityBlockReason.OTHER) } returns Result.success(Unit)

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallpaperUploadRepoOverride = uploadRepo,
            communityBlockRepoOverride = blockRepo,
        )
        advanceUntilIdle()

        viewModel.selectTab(WallpaperTab.COMMUNITY)
        advanceUntilIdle()
        assertEquals(listOf("cw_blocked", "cw_same", "cw_keep"), viewModel.state.value.wallpapers.map { it.id })

        assertTrue(viewModel.canBlockCommunityWallpaper(blocked))
        viewModel.blockCommunityWallpaper(blocked)
        advanceUntilIdle()

        assertEquals(listOf("cw_keep"), viewModel.state.value.wallpapers.map { it.id })
        assertEquals("Creator blocked", viewModel.state.value.applySuccess)
        coVerify(exactly = 1) { blockRepo.blockUser("creator/1", CommunityBlockReason.OTHER) }
    }

    @Test
    fun `canDeleteCommunityWallpaper delegates owner availability to upload repository`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val uploadRepo = mockk<WallpaperUploadRepository>(relaxed = true)

        stubCommonDependencies(wallpaperRepo, redditRepo)
        coEvery { uploadRepo.canDeleteWallpaperUpload("cw_owner_wallpaper") } returns true

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallpaperUploadRepoOverride = uploadRepo,
        )
        advanceUntilIdle()

        assertTrue(
            viewModel.canDeleteCommunityWallpaper(
                wallpaper("cw_owner_wallpaper", color = "#112233", source = ContentSource.COMMUNITY),
            ),
        )
        coVerify(exactly = 1) { uploadRepo.canDeleteWallpaperUpload("cw_owner_wallpaper") }
        assertTrue(
            !viewModel.canDeleteCommunityWallpaper(
                wallpaper("wh_owner_wallpaper", color = "#112233", source = ContentSource.WALLHAVEN),
            ),
        )
    }

    @Test
    fun `deleteCommunityWallpaper deletes through upload repository and reports success`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val uploadRepo = mockk<WallpaperUploadRepository>(relaxed = true)
        val ownerWallpaper = wallpaper("cw_owner_wallpaper", color = "#112233", source = ContentSource.COMMUNITY)

        stubCommonDependencies(wallpaperRepo, redditRepo)
        coEvery { uploadRepo.deleteWallpaperUpload(ownerWallpaper.id) } returns Result.success(Unit)

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            wallpaperUploadRepoOverride = uploadRepo,
        )
        advanceUntilIdle()

        viewModel.deleteCommunityWallpaper(ownerWallpaper)
        advanceUntilIdle()

        coVerify(exactly = 1) { uploadRepo.deleteWallpaperUpload(ownerWallpaper.id) }
        assertEquals("Upload deleted", viewModel.state.value.applySuccess)
    }

    @Test
    fun `downloadWallpaper scopes download identity by source`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val downloadManager = mockk<DownloadManager>()
        val wallpaper = wallpaper(
            id = "shared_42",
            color = "#101820",
            source = ContentSource.PEXELS,
            fullUrl = "https://example.com/pexels-shared_42.png",
        )

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        coEvery {
            downloadManager.downloadWallpaper(
                id = wallpaper.stableKey(),
                url = wallpaper.fullUrl,
                fileName = match { it == "Aura_pexels_shared_42.png" },
                source = ContentSource.PEXELS.name,
            )
        } returns Result.success(mockk(relaxed = true))

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            downloadManagerOverride = downloadManager,
        )

        viewModel.downloadWallpaper(wallpaper)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            downloadManager.downloadWallpaper(
                id = wallpaper.stableKey(),
                url = wallpaper.fullUrl,
                fileName = "Aura_pexels_shared_42.png",
                source = ContentSource.PEXELS.name,
            )
        }
    }

    @Test
    fun `toggleFavorite deletes generated wallpaper file when removing saved AI wallpaper`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val favoritesRepo = mockk<FavoritesRepository>()
        val aiWallpaperRepo = mockk<AiWallpaperRepository>()
        val wallpaper = wallpaper(
            id = "generated-1",
            color = "#101820",
            source = ContentSource.AI_GENERATED,
            fullUrl = "file:///data/user/0/com.freevibe/files/ai_wallpapers/generated-1.png",
        ).copy(
            thumbnailUrl = "file:///data/user/0/com.freevibe/files/ai_wallpapers/generated-1.png",
        )

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )
        every { favoritesRepo.allIdentities() } returns flowOf(emptySet<FavoriteIdentity>())
        every { favoritesRepo.isFavorite(any()) } returns flowOf(true)
        coEvery { favoritesRepo.toggle(any(), true) } just runs
        coEvery { aiWallpaperRepo.deleteGeneratedWallpaper(any()) } returns true

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            favoritesRepoOverride = favoritesRepo,
            aiWallpaperRepoOverride = aiWallpaperRepo,
        )
        every { favoritesRepo.isFavorite(any()) } returns flowOf(true)

        viewModel.toggleFavorite(wallpaper)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            aiWallpaperRepo.deleteGeneratedWallpaper(wallpaper.fullUrl)
        }
    }

    @Test
    fun `a download goes on after its screen is gone`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val downloadManager = mockk<DownloadManager>()
        stubCommonDependencies(wallpaperRepo = wallpaperRepo, redditRepo = redditRepo)
        val lastBytes = CompletableDeferred<Unit>()
        var saved = false
        coEvery { downloadManager.downloadWallpaper(any(), any(), any(), any(), any()) } coAnswers {
            lastBytes.await()
            saved = true
            Result.success(mockk(relaxed = true))
        }
        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            downloadManagerOverride = downloadManager,
        )
        viewModel.downloadWallpaper(wallpaper(id = "w1", color = "#101820", source = ContentSource.PEXELS))
        advanceUntilIdle()

        viewModel.viewModelScope.cancel()
        lastBytes.complete(Unit)
        advanceUntilIdle()

        assertTrue(saved)
    }

    @Test
    fun `downloadWallpaper marks saved favorite unavailable when provider returns removed status`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val downloadManager = mockk<DownloadManager>()
        val favoritesRepo = mockk<FavoritesRepository>()
        val wallpaper = wallpaper(
            id = "removed_42",
            color = "#101820",
            source = ContentSource.PEXELS,
            fullUrl = "https://images.pexels.com/photos/removed.jpg",
        )

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )
        coEvery { favoritesRepo.markSourceUnavailable(any(), any()) } returns Unit
        coEvery {
            downloadManager.downloadWallpaper(any(), any(), any(), any(), any())
        } returns Result.failure(IllegalStateException("Download failed: HTTP 404"))

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            downloadManagerOverride = downloadManager,
            favoritesRepoOverride = favoritesRepo,
        )

        viewModel.downloadWallpaper(wallpaper)
        advanceUntilIdle()

        coVerify(exactly = 1) {
            favoritesRepo.markSourceUnavailable(
                wallpaper.favoriteIdentity(),
                "Pexels media is unavailable or removed",
            )
        }
        assertEquals("Download failed: HTTP 404", viewModel.state.value.error)
    }

    @Test
    fun `fetchTopVoted ignores ambiguous legacy vote ids when stable vote ids exist`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val voteRepo = mockk<VoteRepository>()
        val cacheManager = mockk<WallpaperCacheManager>()
        val pexelsWallpaper = wallpaper(
            id = "shared_42",
            color = "#112233",
            source = ContentSource.PEXELS,
            fullUrl = "https://example.com/pexels-shared_42.jpg",
        )
        val pixabayWallpaper = wallpaper(
            id = "shared_42",
            color = "#445566",
            source = ContentSource.PIXABAY,
            fullUrl = "https://example.com/pixabay-shared_42.jpg",
        )

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        every { voteRepo.hiddenIds } returns flowOf(emptySet())
        every { voteRepo.sanitizeKey(any()) } answers {
            firstArg<String>().replace(Regex("[.#$\\[\\]/]"), "_")
        }
        coEvery { voteRepo.getTopVotedIds(any()) } returns listOf(
            pexelsWallpaper.stableKey() to 7,
            "shared_42" to 20,
        )
        coEvery { cacheManager.getByIds(any()) } returns listOf(pexelsWallpaper, pixabayWallpaper)

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            voteRepoOverride = voteRepo,
            cacheManagerOverride = cacheManager,
        )

        advanceUntilIdle()

        val topVoted = viewModel.topVoted.value
        assertEquals(1, topVoted.size)
        assertEquals(ContentSource.PEXELS, topVoted.first().first.source)
        assertEquals(7, topVoted.first().second)
    }

    @Test
    fun `resolveWallpaper uses type-scoped favorite lookup when raw ids collide across content types`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val favoritesRepo = mockk<FavoritesRepository>()

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )

        coEvery { favoritesRepo.getByIdentity(any()) } returns null
        coEvery { favoritesRepo.getLatestByIdAndType("shared_raw", "WALLPAPER") } returns com.freevibe.data.model.FavoriteEntity(
            id = "shared_raw",
            source = ContentSource.PIXABAY.name,
            type = "WALLPAPER",
            thumbnailUrl = "https://example.com/shared-thumb.jpg",
            fullUrl = "https://example.com/shared.jpg",
            width = 1080,
            height = 2400,
            colors = "#123456",
        )

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            favoritesRepoOverride = favoritesRepo,
        )

        advanceUntilIdle()

        val resolved = viewModel.resolveWallpaper("shared_raw")

        assertEquals(ContentSource.PIXABAY, resolved?.source)
        assertEquals("https://example.com/shared.jpg", resolved?.fullUrl)
        coVerify(exactly = 1) { favoritesRepo.getLatestByIdAndType("shared_raw", "WALLPAPER") }
    }

    @Test
    fun `resolveWallpaper uses cache identity when raw ids collide across providers`() = runTest(dispatcher) {
        val wallpaperRepo = mockk<WallpaperRepository>()
        val redditRepo = mockk<RedditRepository>()
        val cacheManager = mockk<WallpaperCacheManager>()
        val pexelsWallpaper = wallpaper(
            id = "shared_raw",
            color = "#112233",
            source = ContentSource.PEXELS,
            fullUrl = "https://example.com/pexels-shared.jpg",
        )
        val pixabayWallpaper = wallpaper(
            id = "shared_raw",
            color = "#445566",
            source = ContentSource.PIXABAY,
            fullUrl = "https://example.com/pixabay-shared.jpg",
        )

        stubCommonDependencies(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
        )
        coEvery { cacheManager.getByIds(listOf("shared_raw")) } returns listOf(pexelsWallpaper, pixabayWallpaper)

        val viewModel = createViewModel(
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            cacheManagerOverride = cacheManager,
        )

        advanceUntilIdle()

        val resolved = viewModel.resolveWallpaper(
            id = "shared_raw",
            source = ContentSource.PIXABAY,
            fullUrl = "https://example.com/pixabay-shared.jpg",
        )

        assertEquals(ContentSource.PIXABAY, resolved?.source)
        assertEquals("https://example.com/pixabay-shared.jpg", resolved?.fullUrl)
    }

    private fun createViewModel(
        wallpaperRepo: WallpaperRepository,
        redditRepo: RedditRepository,
        selectedContent: SelectedContentHolder = testSelectedContentHolder(),
        downloadManagerOverride: DownloadManager? = null,
        voteRepoOverride: VoteRepository? = null,
        cacheManagerOverride: WallpaperCacheManager? = null,
        favoritesRepoOverride: FavoritesRepository? = null,
        reportRepoOverride: CommunityReportRepository? = null,
        communityBlockRepoOverride: CommunityBlockRepository? = null,
        wallpaperUploadRepoOverride: WallpaperUploadRepository? = null,
        aiWallpaperRepoOverride: AiWallpaperRepository? = null,
        colorExtractorOverride: ColorExtractor? = null,
        wallhavenProviderEnabled: Boolean = true,
        wikimediaProviderEnabled: Boolean = false,
        bingProviderEnabled: Boolean = true,
        redditProviderEnabled: Boolean = true,
        pexelsProviderEnabled: Boolean = true,
        pixabayProviderEnabled: Boolean = true,
        communityProviderEnabled: Boolean = true,
        generatedContentProviderEnabled: Boolean = true,
        ownSourcesEnabled: Boolean = false,
        keyed: Set<ContentSource> = setOf(ContentSource.PEXELS, ContentSource.PIXABAY),
        onWallhavenSwitched: (Boolean) -> Unit = {},
    ): WallpapersViewModel {
        val favoritesRepo = favoritesRepoOverride ?: mockk<FavoritesRepository>()
        every { favoritesRepo.allIdentities() } returns flowOf(emptySet<FavoriteIdentity>())
        every { favoritesRepo.isFavorite(any()) } returns flowOf(false)
        if (favoritesRepoOverride == null) {
            coEvery { favoritesRepo.getByIdentity(any()) } returns null
            coEvery { favoritesRepo.getLatestByIdAndType(any(), any()) } returns null
        }

        val searchHistoryRepo = mockk<SearchHistoryRepository>()
        every { searchHistoryRepo.getRecentWallpaperSearches(any()) } returns flowOf(emptyList<SearchHistoryEntity>())
        coEvery { searchHistoryRepo.addWallpaperSearch(any()) } returns Unit
        coEvery { searchHistoryRepo.removeSearch(any(), any()) } returns Unit
        coEvery { searchHistoryRepo.clearWallpaperHistory() } returns Unit

        val prefs = mockk<PreferencesManager>()
        every { prefs.wallpaperGridColumns } returns flowOf(2)
        every { prefs.staticWallpaperPresentation } returns flowOf(WALLPAPER_PRESENTATION_FILL)
        every { prefs.staticFitCanvasMode } returns flowOf(FitCanvasMode.AMOLED_BLACK.preferenceValue)
        every { prefs.staticFitCanvasColor } returns flowOf(DEFAULT_FIT_CANVAS_COLOR)
        every { prefs.wallhavenProviderEnabled } returns flowOf(wallhavenProviderEnabled)
        coEvery { prefs.setWallhavenProviderEnabled(any()) } answers { onWallhavenSwitched(firstArg()) }
        every { prefs.bingProviderEnabled } returns flowOf(bingProviderEnabled)
        every { prefs.wikimediaProviderEnabled } returns flowOf(wikimediaProviderEnabled)
        every { prefs.redditProviderEnabled } returns flowOf(redditProviderEnabled)
        every { prefs.pexelsProviderEnabled } returns flowOf(pexelsProviderEnabled)
        every { prefs.pixabayProviderEnabled } returns flowOf(pixabayProviderEnabled)
        every { prefs.communityProviderEnabled } returns flowOf(communityProviderEnabled)
        every { prefs.generatedContentProviderEnabled } returns flowOf(generatedContentProviderEnabled)
        every { prefs.communityGuidelinesAccepted } returns flowOf(true)
        every { prefs.providerSetup } returns flowOf(
            com.freevibe.data.legal.ProviderSetup(
                enabled = mapOf(
                    ContentSource.SELF_HOSTED to ownSourcesEnabled,
                    com.freevibe.data.model.ContentSource.WALLHAVEN to wallhavenProviderEnabled,
                    com.freevibe.data.model.ContentSource.WIKIMEDIA to wikimediaProviderEnabled,
                    com.freevibe.data.model.ContentSource.REDDIT to redditProviderEnabled,
                    com.freevibe.data.model.ContentSource.PEXELS to pexelsProviderEnabled,
                    com.freevibe.data.model.ContentSource.PIXABAY to pixabayProviderEnabled,
                    com.freevibe.data.model.ContentSource.COMMUNITY to communityProviderEnabled,
                ),
                keyed = keyed,
            ),
        )
        every { prefs.preferredResolution } returns flowOf("1080x1920")
        every { prefs.userStyles } returns flowOf("minimal,nature")
        every { prefs.wallpaperStyleLearningJson } returns flowOf("")
        coEvery { prefs.setWallpaperStyleLearningJson(any()) } returns Unit
        coEvery { prefs.clearWallpaperStyleLearning() } returns Unit

        val collectionRepo = mockk<CollectionRepository>()
        every { collectionRepo.getAll() } returns flowOf(emptyList<WallpaperCollectionEntity>())

        val downloadManager = downloadManagerOverride ?: mockk<DownloadManager>()
        every { downloadManager.activeDownloads } returns MutableStateFlow(emptyMap())

        val voteRepo = voteRepoOverride ?: mockk<VoteRepository>().also {
            every { it.hiddenIds } returns flowOf(emptySet())
            every { it.sanitizeKey(any()) } answers {
                firstArg<String>().replace(Regex("[.#$\\[\\]/]"), "_")
            }
            coEvery { it.getTopVotedIds(any()) } returns emptyList()
        }

        val cacheManager = cacheManagerOverride ?: mockk<WallpaperCacheManager>().also {
            coEvery { it.getByIds(any()) } returns emptyList()
            // A home feed that loads saves itself for the next launch.
            coEvery { it.cache(any(), any()) } just runs
        }

        return WallpapersViewModel(
            context = localizedFeedbackContext(),
            wallpaperRepo = wallpaperRepo,
            redditRepo = redditRepo,
            favoritesRepo = favoritesRepo,
            wallpaperApplier = mockk<WallpaperApplier>(relaxed = true),
            downloadManager = downloadManager,
            dualWallpaperService = mockk<DualWallpaperService>(relaxed = true),
            collectionRepo = collectionRepo,
            selectedContent = selectedContent,
            historyManager = mockk<WallpaperHistoryManager>(relaxed = true),
            offlineFavorites = mockk<OfflineFavoritesManager>(relaxed = true),
            aiWallpaperRepository = aiWallpaperRepoOverride ?: mockk<AiWallpaperRepository>(relaxed = true),
            searchHistoryRepo = searchHistoryRepo,
            prefs = prefs,
            colorExtractor = colorExtractorOverride ?: mockk(relaxed = true),
            cacheManager = cacheManager,
            applyFeedbackBus = mockk(relaxed = true),
            applyCoordinator = mockk(relaxed = true),
            voteRepo = voteRepo,
            reportRepo = reportRepoOverride ?: mockk<CommunityReportRepository>(relaxed = true),
            communityBlockRepo = communityBlockRepoOverride ?: mockk<CommunityBlockRepository>(relaxed = true),
            seasonalContentManager = SeasonalContentManager(),
            wallpaperUploadRepo = wallpaperUploadRepoOverride ?: mockk(relaxed = true),
            sourceMetrics = com.freevibe.service.SourceMetrics(),
            contentFingerprints = com.freevibe.service.WallpaperContentFingerprints { null },
            ownSources = ownSources,
        )
    }

    private fun stubCommonDependencies(
        wallpaperRepo: WallpaperRepository,
        redditRepo: RedditRepository,
    ) {
        coEvery { wallpaperRepo.searchAll(any(), any()) } returns WallpaperSearch(emptyWallpaperResult(), asked = emptySet())
        coEvery { wallpaperRepo.searchByColor(any(), any()) } returns emptyWallpaperResult()
        coEvery { wallpaperRepo.getPexelsCurated(any()) } returns emptyWallpaperResult()
        coEvery { wallpaperRepo.getPixabay(any(), any()) } returns emptyWallpaperResult()
        coEvery { wallpaperRepo.getWallhaven(any(), any(), any()) } returns emptyWallpaperResult()
        coEvery { wallpaperRepo.getDiscover(any(), any()) } returns emptyWallpaperResult()
        coEvery { wallpaperRepo.getCachedDiscover(any()) } returns emptyList()
        coEvery { wallpaperRepo.getWallpaperOfTheDay() } returns null
        coEvery { wallpaperRepo.findSimilar(any(), any()) } returns emptyWallpaperResult()
        coEvery { redditRepo.getDailyTopWallpaper() } returns null
        every { redditRepo.resetPagination(any()) } just runs
        every { redditRepo.hasDeferredRequest() } returns false
        coEvery { redditRepo.retryDelayMs() } returns 0L
        coEvery {
            redditRepo.getMultiSubreddit(page = any(), preset = null)
        } returns emptyWallpaperResult()
        coEvery { redditRepo.searchWallpapers(any(), any()) } returns RedditSearchPage(emptyWallpaperResult(), waiting = false)
    }

    /**
     * Reddit's one-a-minute budget holds pages back for the first minute, then the request goes out and
     * Reddit refuses it as usual. A page held back for good would keep the retry going forever, and
     * runTest's cleanup advances through every pending retry until MockK's recorded calls fill the heap.
     */
    private fun holdRedditBackForAMinute(redditRepo: RedditRepository) {
        val heldBackUntilMs = 60_000L
        coEvery { redditRepo.getMultiSubreddit(page = any(), preset = null) } answers {
            if (dispatcher.scheduler.currentTime < heldBackUntilMs) {
                emptyWallpaperResult().copy(hasMore = true)
            } else {
                throw RedditHttpException(403)
            }
        }
        every { redditRepo.hasDeferredRequest() } answers { dispatcher.scheduler.currentTime < heldBackUntilMs }
        coEvery { redditRepo.retryDelayMs() } returns heldBackUntilMs
    }

    private fun emptyWallpaperResult() = SearchResult(
        items = emptyList<Wallpaper>(),
        totalCount = 0,
        currentPage = 1,
        hasMore = false,
    )

    private fun wallpaper(
        id: String,
        color: String,
        source: ContentSource = ContentSource.WALLHAVEN,
        fullUrl: String = "https://example.com/$id.jpg",
    ) = Wallpaper(
        id = id,
        source = source,
        thumbnailUrl = "https://example.com/$id-thumb.jpg",
        fullUrl = fullUrl,
        width = 1440,
        height = 3200,
        tags = listOf("minimal"),
        colors = listOf(color),
    )

    private fun localizedFeedbackContext(): Context = mockk<Context>(relaxed = true).also { context ->
        every { context.getString(com.freevibe.R.string.wallpaper_source_disabled, "Wallhaven") } returns
            "Wallhaven source is disabled in Settings"
        every { context.getString(com.freevibe.R.string.feedback_report_submitted) } returns "Report submitted"
        every { context.getString(com.freevibe.R.string.feedback_creator_blocked) } returns "Creator blocked"
        every { context.getString(com.freevibe.R.string.feedback_upload_deleted) } returns "Upload deleted"
        every { context.getString(com.freevibe.R.string.wallpaper_error_reddit_blocked) } returns REDDIT_BLOCKED
        every { context.getString(com.freevibe.R.string.wallpaper_error_no_internet) } returns NO_INTERNET
        every { context.getString(com.freevibe.R.string.wallpaper_search_needs_source) } returns NEEDS_SOURCE
        every { context.getString(com.freevibe.R.string.wallpaper_search_failed, any(), any()) } answers {
            val (names, reason) = secondArg<Array<Any>>()
            "No answer from $names. $reason"
        every { context.getString(com.freevibe.R.string.own_sources_problem_sign_in) } returns "refused"
        every { context.getString(com.freevibe.R.string.wallpaper_own_failed, *anyVararg()) } answers {
            secondArg<Array<Any>>().joinToString(": ")
        }
    }

    private companion object {
        const val REDDIT_BLOCKED = "Reddit turned this request away"
        const val NO_INTERNET = "No internet connection"
        const val NEEDS_SOURCE = "None of your sources can search for this"
    }
}
