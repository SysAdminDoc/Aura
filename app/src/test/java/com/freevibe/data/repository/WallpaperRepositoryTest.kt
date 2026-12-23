package com.freevibe.data.repository

import com.freevibe.data.legal.ProviderSetup
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.remote.bing.BingDailyApi
import com.freevibe.data.remote.lemmy.LemmyApi
import com.freevibe.data.remote.lemmy.LemmyPost
import com.freevibe.data.remote.lemmy.LemmyPostListResponse
import com.freevibe.data.remote.lemmy.LemmyPostView
import com.freevibe.data.remote.nasa.NasaApodApi
import com.freevibe.data.remote.nasa.NasaApodEntry
import com.freevibe.data.remote.wikimedia.WikimediaFeaturedResponse
import com.freevibe.data.remote.wikimedia.WikimediaPotdApi
import com.freevibe.data.remote.wikimedia.WikimediaPotdImage
import com.freevibe.data.remote.wikimedia.WikimediaThumbnail
import com.freevibe.data.remote.bing.BingImage
import com.freevibe.data.remote.bing.BingImageResponse
import com.freevibe.data.remote.pexels.PexelsApi
import com.freevibe.data.remote.pexels.PexelsPhoto
import com.freevibe.data.remote.pexels.PexelsPhotoResponse
import com.freevibe.data.remote.pexels.PexelsPhotoSrc
import com.freevibe.data.remote.pixabay.PixabayApi
import com.freevibe.data.remote.pixabay.PixabayPhoto
import com.freevibe.data.remote.pixabay.PixabayPhotoResponse
import com.freevibe.data.remote.wallhaven.WallhavenApi
import com.freevibe.data.remote.wallhaven.WallhavenMeta
import com.freevibe.data.remote.wallhaven.WallhavenSearchResponse
import com.freevibe.data.remote.wallhaven.WallhavenThumbs
import com.freevibe.data.remote.wallhaven.WallhavenWallpaper
import com.freevibe.service.ScriptedHttp
import com.freevibe.service.SourceMetrics
import com.freevibe.service.answer
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.Headers
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.net.ConnectException
import java.net.UnknownHostException
import java.time.Duration
import java.time.Instant
import kotlin.random.Random

class WallpaperRepositoryTest {

    @Test
    fun `Wikimedia is asked for nothing while its switch is off`() = runTest {
        val commons = mockk<CommonsRepository>()
        val potd = mockk<WikimediaPotdApi>()
        val metrics = SourceMetrics()
        val repository = wallpaperRepository(
            commons = commons,
            wikimediaPotdApi = potd,
            sourceMetrics = metrics,
            wikimediaProviderEnabled = false,
        )

        assertTrue(repository.getCommonsFeatured(page = 2).items.isEmpty())
        assertNull(repository.getWikipediaPotd())

        coVerify(exactly = 0) { commons.getPictures(any(), any()) }
        coVerify(exactly = 0) { potd.getFeatured(any(), any(), any()) }
    }

    // Real time: the scripted answers come from OkHttp's own threads, which a virtual clock runs past.
    @Test
    fun `NASA's picture of the day comes from its new feed without a key`() = runBlocking {
        val http = ScriptedHttp().apply { enqueue { it.answer(200, nasaRecording()) } }
        val cache = mockk<WallpaperCacheManager>(relaxed = true) {
            coEvery { getCached(any(), any()) } returns null
        }

        val picture = wallpaperRepository(nasaApodApi = nasaApi(http), cacheManager = cache).getNasaApod()

        assertEquals("nasa_apod_2026-12-23", picture?.id)
        val asked = http.requests.single().url
        assertEquals("science.nasa.gov", asked.host)
        assertEquals("1", asked.queryParameter("page"))
        assertNull(asked.queryParameter("api_key"))
    }

    // Real time: the scripted answers come from OkHttp's own threads, which a virtual clock runs past.
    @Test
    fun `NASA's videos are left out and the credit and page link are kept`() = runBlocking {
        val http = ScriptedHttp().apply { enqueue { it.answer(200, nasaRecording()) } }

        val pictures = wallpaperRepository(nasaApodApi = nasaApi(http)).getNasaApodRandom().items

        assertEquals(
            listOf("nasa_apod_2026-12-23", "nasa_apod_2026-12-21", "nasa_apod_2026-01-07", "nasa_apod_2026-01-06"),
            pictures.map { it.id },
        )
        assertEquals(
            listOf(
                "Beman Astrophotography",
                "Michele Hernandez Bayliss",
                "Saverio Ferretti",
                "NASA / JPL-Caltech / SwRI / MSSS; Processing & License: Thomas Thomopoulos",
            ),
            pictures.map { it.uploaderName },
        )
        assertEquals(
            "https://science.nasa.gov/image-article/apod-2026-december-21-ngc-1365-the-great-barred-spiral-galaxy/",
            pictures[1].sourcePageUrl,
        )
        val resized = "https://assets.science.nasa.gov/dynamicimage/assets/science/cds/apod/apod/2026/december"
        assertEquals("$resized/SNR_G1562_57.png?w=640", pictures[0].thumbnailUrl)
        assertEquals("$resized/NGC1365_Bayliss.jpg?w=960", pictures[1].thumbnailUrl)
        assertEquals(
            "https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/NGC1365_Bayliss.jpg",
            pictures[1].fullUrl,
        )
    }

    @Test
    fun `Lemmy reads both communities by date and takes their pictures in turn`() = runTest {
        val lemmy = mockk<LemmyApi> {
            coEvery { getPosts("wallpapers@lemmy.ca", 1, "New", any(), any()) } returns
                lemmyPosts(1L to daysAgo(13), 2L to daysAgo(19))
            coEvery { getPosts("photography@lemmy.world", 1, "New", any(), any()) } returns
                lemmyPosts(*(11L..20L).map { it to daysAgo(1) }.toTypedArray())
        }

        val result = wallpaperRepository(lemmyApi = lemmy).getLemmyWallpapers()

        assertEquals(listOf("lemmy_1", "lemmy_11", "lemmy_2", "lemmy_12"), result.items.take(4).map { it.id })
        assertEquals(12, result.items.size)
        assertTrue("photography filled its page", result.hasMore)
    }

    @Test
    fun `a Lemmy community with no post in 60 days drops out and shows in diagnostics`() = runTest {
        val lemmy = mockk<LemmyApi> {
            // Pinned posts come first whatever their age.
            coEvery { getPosts("wallpapers@lemmy.ca", 1, any(), any(), any()) } returns
                lemmyPosts(1L to daysAgo(400), 2L to daysAgo(61))
            coEvery { getPosts("photography@lemmy.world", any(), any(), any(), any()) } returns
                lemmyPosts(11L to daysAgo(400), 12L to daysAgo(59))
        }
        val metrics = SourceMetrics()
        val repository = wallpaperRepository(lemmyApi = lemmy, sourceMetrics = metrics)

        assertEquals(listOf("lemmy_11", "lemmy_12"), repository.getLemmyWallpapers().items.map { it.id })
        assertEquals(listOf("lemmy_11", "lemmy_12"), repository.getLemmyWallpapers(page = 2).items.map { it.id })

        val quiet = metrics.snapshot("wallpapers@lemmy.ca")!!
        assertEquals("No posts since ${daysAgo(61).toString().take(10)}", quiet.lastErrorMessage)
        assertEquals(SourceMetrics.SourceHealthState.NEEDS_ATTENTION, quiet.healthState)
        assertEquals(ContentSource.LEMMY, quiet.providerPolicy?.source)
        assertEquals(
            SourceMetrics.SourceHealthState.HEALTHY,
            metrics.snapshot("photography@lemmy.world")!!.healthState,
        )
        coVerify(exactly = 0) { lemmy.getPosts("wallpapers@lemmy.ca", 2, any(), any(), any()) }
    }

    @Test
    fun `a later Lemmy page still leaves a quiet community out`() = runTest {
        val lemmy = mockk<LemmyApi> {
            coEvery { getPosts("wallpapers@lemmy.ca", any(), any(), any(), any()) } returns lemmyPosts(1L to daysAgo(90))
            coEvery { getPosts("photography@lemmy.world", 1, any(), any(), any()) } returns lemmyPosts(11L to daysAgo(1))
            // A busy community's second page may well be older than the limit.
            coEvery { getPosts("photography@lemmy.world", 2, any(), any(), any()) } returns lemmyPosts(12L to daysAgo(70))
        }

        val second = wallpaperRepository(lemmyApi = lemmy).getLemmyWallpapers(page = 2)

        assertEquals(listOf("lemmy_12"), second.items.map { it.id })
    }

    @Test
    fun `one Lemmy community failing leaves the other's pictures`() = runTest {
        val lemmy = mockk<LemmyApi> {
            coEvery { getPosts("wallpapers@lemmy.ca", any(), any(), any(), any()) } throws ConnectException("refused")
            coEvery { getPosts("photography@lemmy.world", any(), any(), any(), any()) } returns lemmyPosts(11L to daysAgo(1))
        }
        val metrics = SourceMetrics()

        val result = wallpaperRepository(lemmyApi = lemmy, sourceMetrics = metrics).getLemmyWallpapers()

        assertEquals(listOf("lemmy_11"), result.items.map { it.id })
        assertEquals("refused", metrics.snapshot("wallpapers@lemmy.ca")?.lastErrorMessage)
        assertEquals(0L, metrics.snapshot("lemmy")?.failureCount)
    }

    private fun daysAgo(days: Long): Instant = Instant.now().minus(Duration.ofDays(days))

    private fun lemmyPosts(vararg posts: Pair<Long, Instant>) = LemmyPostListResponse(
        posts.map { (id, published) ->
            LemmyPostView(
                post = LemmyPost(
                    id = id,
                    url = "https://lemmy.world/pictrs/image/$id.jpeg",
                    urlContentType = "image/jpeg",
                    published = published.toString(),
                ),
            )
        },
    )

    @Test
    fun `NASA's past picks draw from well over a thousand entries`() = runTest {
        val pages = mutableListOf<Int>()
        val nasa = mockk<NasaApodApi> { coEvery { getEntries(capture(pages), any(), any()) } returns emptyList() }
        val repository = wallpaperRepository(nasaApodApi = nasa)
        val random = Random(7)

        repeat(500) { repository.getNasaApodRandom(random) }

        assertTrue(pages.distinct().size * NasaApodApi.PAGE_SIZE >= 1_000)
        assertTrue("page 1 is today's", pages.all { it in 2..NasaApodApi.HISTORY_PAGES })
    }

    @Test
    fun `NASA is asked for nothing while its switch is off`() = runTest {
        val nasa = mockk<NasaApodApi>()
        val metrics = SourceMetrics()
        val repository = wallpaperRepository(nasaApodApi = nasa, sourceMetrics = metrics, nasaProviderEnabled = false)

        assertNull(repository.getNasaApod())
        assertTrue(repository.getNasaApodRandom().items.isEmpty())

        coVerify(exactly = 0) { nasa.getEntries(any(), any(), any()) }
        assertEquals(2L, metrics.snapshot("nasa_apod")?.disabledCount)
    }

    @Test
    fun `a busy Commons leaves the page Aura already has`() = runTest {
        val saved = Wallpaper(
            id = "commons_1",
            source = ContentSource.WIKIMEDIA,
            thumbnailUrl = "https://thumb.wikimedia.org/1.jpg",
            fullUrl = "https://upload.wikimedia.org/1.jpg",
            width = 1440,
            height = 3200,
            license = "CC BY-SA 4.0",
        )
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        coEvery { cacheManager.getStaleCached("commons_featured_1") } returns listOf(saved)
        val commons = mockk<CommonsRepository>()
        coEvery { commons.getPictures(any(), any()) } throws java.io.IOException("Wikimedia Commons is busy")

        val page = wallpaperRepository(commons = commons, cacheManager = cacheManager).getCommonsFeatured()

        assertEquals(listOf(saved), page.items)
    }

    @Test
    fun `the first screen comes from the saved Popular page, not the old Reddit mix`() = runTest {
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        val saved = wallpaper("commons_1", ContentSource.WIKIMEDIA)
        coEvery { cacheManager.getStaleCached("discover_home_v2_1") } returns listOf(wallpaper("rd_1", ContentSource.REDDIT))
        coEvery { cacheManager.getStaleCached("discover_secondary_v2_1") } returns listOf(saved)

        assertEquals(listOf(saved), wallpaperRepository(cacheManager = cacheManager).getCachedDiscover(page = 1))
        coVerify(exactly = 0) { cacheManager.getStaleCached("discover_home_v2_1") }
    }

    @Test
    fun `Popular says why when no source gave it anything`() = runTest {
        val failure = runCatching { popularWith(wallhaven = { throw UnknownHostException("offline") }) }.exceptionOrNull()

        assertTrue("$failure", failure is UnknownHostException)
    }

    @Test
    fun `Popular keeps what one source found when the others fail`() = runTest {
        val page = popularWith(wallhaven = { wallhavenResponse("base_wh") })

        assertEquals(listOf(ContentSource.WALLHAVEN), page.items.map { it.source }.distinct())
    }

    /** A Popular page where Commons is unreachable, nothing is saved and Wallhaven does what's asked. */
    private suspend fun popularWith(wallhaven: () -> WallhavenSearchResponse): SearchResult<Wallpaper> {
        val wallhavenApi = mockk<WallhavenApi>()
        coEvery {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } answers { wallhaven() }
        val commons = mockk<CommonsRepository>()
        coEvery { commons.getPictures(any(), any()) } throws UnknownHostException("offline")
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        coEvery { cacheManager.getStaleCached(any()) } returns null
        coEvery { cacheManager.getCached(any(), any()) } returns null
        return wallpaperRepository(
            wallhavenApi = wallhavenApi,
            commons = commons,
            cacheManager = cacheManager,
            bingProviderEnabled = false,
        ).getDiscover(page = 1)
    }

    @Test
    fun `discover themes rotate indefinitely instead of exhausting a fixed catalog`() {
        assertEquals("minimal dark", discoverThemeForPage(1))
        assertEquals("desert dunes", discoverThemeForPage(12))
        assertEquals("minimal dark", discoverThemeForPage(13))
        assertEquals("cinematic nature", discoverThemeForPage(14))
    }

    @Test
    fun `discover provider pages advance only after every theme gets a fresh first page`() {
        assertEquals(1, discoverSourcePageForPage(1))
        assertEquals(1, discoverSourcePageForPage(12))
        assertEquals(2, discoverSourcePageForPage(13))
        assertEquals(2, discoverSourcePageForPage(24))
        assertEquals(3, discoverSourcePageForPage(25))
    }

    @Test
    fun `mergeDiscoverResults keeps provider pagination instead of inferring from visible items`() {
        val merged = mergeDiscoverResults(
            results = listOf(
                SearchResult(
                    items = listOf(wallpaper("wallhaven_1"), wallpaper("wallhaven_2")),
                    totalCount = 120,
                    currentPage = 2,
                    hasMore = false,
                ),
                SearchResult(
                    items = listOf(wallpaper("pexels_1", source = ContentSource.PEXELS)),
                    totalCount = 30,
                    currentPage = 2,
                    hasMore = true,
                ),
            ),
            page = 2,
        )

        assertEquals(listOf("wallhaven_1", "pexels_1", "wallhaven_2"), merged.items.map { it.id })
        assertEquals(150, merged.totalCount)
        assertTrue(merged.hasMore)
    }

    @Test
    fun `mergeDiscoverResults ignores unknown totals and falls back to visible item count`() {
        val merged = mergeDiscoverResults(
            results = listOf(
                SearchResult(
                    items = listOf(wallpaper("lemmy_1", source = ContentSource.LEMMY)),
                    totalCount = -1,
                    currentPage = 1,
                    hasMore = false,
                ),
                SearchResult(
                    items = listOf(wallpaper("lemmy_2", source = ContentSource.LEMMY)),
                    totalCount = -1,
                    currentPage = 1,
                    hasMore = false,
                ),
            ),
            page = 1,
        )

        assertEquals(2, merged.totalCount)
        assertFalse(merged.hasMore)
    }

    @Test
    fun `mergeDiscoverResults limits item count while preserving provider interleave`() {
        val merged = mergeDiscoverResults(
            results = listOf(
                SearchResult(
                    items = listOf(
                        wallpaper("wallhaven_1"),
                        wallpaper("wallhaven_2"),
                        wallpaper("wallhaven_3"),
                    ),
                    totalCount = 100,
                    currentPage = 1,
                    hasMore = true,
                ),
                SearchResult(
                    items = listOf(
                        wallpaper("pexels_1", source = ContentSource.PEXELS),
                        wallpaper("pexels_2", source = ContentSource.PEXELS),
                        wallpaper("pexels_3", source = ContentSource.PEXELS),
                    ),
                    totalCount = 100,
                    currentPage = 1,
                    hasMore = true,
                ),
            ),
            page = 1,
            maxItems = 4,
        )

        assertEquals(
            listOf("wallhaven_1", "pexels_1", "wallhaven_2", "pexels_2"),
            merged.items.map { it.id },
        )
        assertTrue(merged.hasMore)
    }

    @Test
    fun `mergeDiscoverResults never cuts a source whose next page follows on from this one`() {
        fun page(source: ContentSource, name: String) =
            SearchResult(List(5) { wallpaper("${name}_$it", source) }, 100, 1, true)

        val merged = mergeDiscoverResults(
            results = listOf(page(ContentSource.WIKIMEDIA, "commons"), page(ContentSource.WALLHAVEN, "wallhaven")),
            page = 1,
            maxItems = 4,
        )

        assertEquals(
            listOf("commons_0", "wallhaven_0", "commons_1", "wallhaven_1", "commons_2", "commons_3", "commons_4"),
            merged.items.map { it.id },
        )
    }

    @Test
    fun `keepPexelsAsDiscoverEnhancement drops pexels-only discover inventory`() {
        val guarded = keepPexelsAsDiscoverEnhancement(
            listOf(
                SearchResult(
                    items = listOf(wallpaper("px_1", source = ContentSource.PEXELS)),
                    totalCount = 50,
                    currentPage = 1,
                    hasMore = true,
                ),
            ),
        )

        assertTrue(guarded.single().items.isEmpty())
        assertEquals(0, guarded.single().totalCount)
        assertFalse(guarded.single().hasMore)
    }

    @Test
    fun `keepPexelsAsDiscoverEnhancement keeps pexels when base inventory is present`() {
        val guarded = keepPexelsAsDiscoverEnhancement(
            listOf(
                SearchResult(
                    items = listOf(wallpaper("wh_1", source = ContentSource.WALLHAVEN)),
                    totalCount = 1,
                    currentPage = 1,
                    hasMore = false,
                ),
                SearchResult(
                    items = listOf(wallpaper("px_1", source = ContentSource.PEXELS)),
                    totalCount = 1,
                    currentPage = 1,
                    hasMore = false,
                ),
            ),
        )

        assertEquals(listOf(ContentSource.WALLHAVEN, ContentSource.PEXELS), guarded.flatMap { it.items }.map { it.source })
    }

    @Test
    fun `shouldRetryBingHost only retries transient network failures`() {
        assertTrue(shouldRetryBingHost(UnknownHostException("dns")))
        assertTrue(shouldRetryBingHost(ConnectException("connect")))
        assertFalse(shouldRetryBingHost(IllegalArgumentException("bad request")))
    }

    @Test
    fun `getBingDaily disabled records disabled source and skips api`() = runTest {
        val bingApi = mockk<BingDailyApi>()
        val sourceMetrics = SourceMetrics()
        val repo = wallpaperRepository(
            bingApi = bingApi,
            sourceMetrics = sourceMetrics,
            bingProviderEnabled = false,
        )

        val result = repo.getBingDaily(page = 2)

        assertTrue(result.items.isEmpty())
        assertEquals(0, result.totalCount)
        assertEquals(2, result.currentPage)
        assertFalse(result.hasMore)
        assertEquals(1L, sourceMetrics.snapshot("bing")?.disabledCount)
        coVerify(exactly = 0) { bingApi.getImages(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the daily pick asks Wikimedia, then NASA, Bing and Wallhaven`() = runTest {
        val potd = pictureOfTheDay("https://upload.wikimedia.org/wikipedia/commons/a/ab/Today.jpg")
        val commons = mockk<CommonsRepository> {
            coEvery { getPictures(any(), any()) } returns featuredCommons("Featured.jpg")
        }
        val nasa = mockk<NasaApodApi> { coEvery { getEntries(any(), any(), any()) } returns listOf(apodEntry()) }
        val bing = mockk<BingDailyApi> {
            coEvery { getImages(any(), any(), any(), any(), any()) } returns bingResponse("daily_bing")
        }
        val wallhaven = mockk<WallhavenApi> {
            coEvery {
                search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            } returns wallhavenResponse("daily_wh")
        }
        val repo = wallpaperRepository(
            wikimediaPotdApi = potd,
            commons = commons,
            nasaApodApi = nasa,
            bingApi = bing,
            wallhavenApi = wallhaven,
        )

        assertTrue(repo.getWallpaperOfTheDay()?.id.orEmpty().startsWith("wiki_potd_"))

        coEvery { potd.getFeatured(any(), any(), any()) } throws UnknownHostException("dns")
        assertEquals("commons_Featured.jpg", repo.getWallpaperOfTheDay()?.id)

        coEvery { commons.getPictures(any(), any()) } throws UnknownHostException("dns")
        assertEquals("nasa_apod_2026-12-23", repo.getWallpaperOfTheDay()?.id)

        coEvery { nasa.getEntries(any(), any(), any()) } throws UnknownHostException("dns")
        assertEquals(ContentSource.BING, repo.getWallpaperOfTheDay()?.source)

        coEvery { bing.getImages(any(), any(), any(), any(), any()) } throws UnknownHostException("dns")
        assertEquals("wh_daily_wh", repo.getWallpaperOfTheDay()?.id)
    }

    @Test
    fun `the daily pick only asks sources that are on`() = runTest {
        val potd = mockk<WikimediaPotdApi>()
        val commons = mockk<CommonsRepository>()
        val nasa = mockk<NasaApodApi>()
        val bing = mockk<BingDailyApi> {
            coEvery { getImages(any(), any(), any(), any(), any()) } returns bingResponse("daily_bing")
        }

        val bingOnly = wallpaperRepository(
            wikimediaPotdApi = potd,
            commons = commons,
            nasaApodApi = nasa,
            bingApi = bing,
            wikimediaProviderEnabled = false,
            nasaProviderEnabled = false,
            wallhavenProviderEnabled = false,
        )
        assertEquals(ContentSource.BING, bingOnly.getWallpaperOfTheDay()?.source)

        val metrics = SourceMetrics()
        val allOff = wallpaperRepository(
            wikimediaPotdApi = potd,
            commons = commons,
            nasaApodApi = nasa,
            bingApi = bing,
            sourceMetrics = metrics,
            wikimediaProviderEnabled = false,
            nasaProviderEnabled = false,
            bingProviderEnabled = false,
            wallhavenProviderEnabled = false,
        )
        assertNull(allOff.getWallpaperOfTheDay())

        coVerify(exactly = 0) {
            potd.getFeatured(any(), any(), any())
            commons.getPictures(any(), any())
            nasa.getEntries(any(), any(), any())
        }
        coVerify(exactly = 1) { bing.getImages(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `yesterday's picture is passed over, under its Commons id and as a resized copy too`() = runTest {
        val folder = "https://upload.wikimedia.org/wikipedia/commons"
        val potd = pictureOfTheDay("$folder/a/ab/Lake.jpg")
        val commons = mockk<CommonsRepository> {
            coEvery { getPictures(any(), any()) } returns featuredCommons("Lake.jpg", "Hills.jpg")
        }
        val repo = wallpaperRepository(wikimediaPotdApi = potd, commons = commons)

        val yesterday = repo.getWallpaperOfTheDay()?.dailyPickKey()

        assertEquals("commons_Hills.jpg", repo.getWallpaperOfTheDay(notAgain = yesterday)?.id)

        coEvery { potd.getFeatured(any(), any(), any()) } returns
            featuredFeed("$folder/thumb/a/ab/Lake.jpg/3840px-Lake.jpg")
        assertEquals("commons_Hills.jpg", repo.getWallpaperOfTheDay(notAgain = yesterday)?.id)
    }

    @Test
    fun `a daily source that keeps failing is asked last`() = runTest {
        val metrics = SourceMetrics()
        repeat(10) {
            metrics.recordFailure("wiki_potd", UnknownHostException("dns"))
            metrics.recordFailure("commons", UnknownHostException("dns"))
        }
        val potd = pictureOfTheDay("https://upload.wikimedia.org/wikipedia/commons/a/ab/Today.jpg")
        val nasa = mockk<NasaApodApi> { coEvery { getEntries(any(), any(), any()) } returns listOf(apodEntry()) }
        val repo = wallpaperRepository(
            wikimediaPotdApi = potd,
            nasaApodApi = nasa,
            sourceMetrics = metrics,
            bingProviderEnabled = false,
            wallhavenProviderEnabled = false,
        )

        assertEquals(ContentSource.NASA, repo.getWallpaperOfTheDay()?.source)

        coEvery { nasa.getEntries(any(), any(), any()) } throws UnknownHostException("dns")
        assertEquals(ContentSource.WIKIMEDIA, repo.getWallpaperOfTheDay()?.source)
    }

    @Test
    fun `Wikipedia's picture is saved under its own day`() = runTest {
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        val repo = wallpaperRepository(
            wikimediaPotdApi = pictureOfTheDay("https://upload.wikimedia.org/wikipedia/commons/a/ab/Today.jpg"),
            cacheManager = cacheManager,
        )

        val picture = checkNotNull(repo.getWikipediaPotd())

        // The id ends with the day the picture was asked for.
        assertTrue(picture.id, picture.id.matches(Regex("""wiki_potd_\d{4}-\d{2}-\d{2}""")))
        coVerify { cacheManager.getCached(picture.id, ContentSource.WIKIMEDIA) }
        coVerify { cacheManager.cache(picture.id, listOf(picture)) }
    }

    @Test
    fun `getWallhaven disabled records disabled source and skips api`() = runTest {
        val wallhavenApi = mockk<WallhavenApi>()
        val sourceMetrics = SourceMetrics()
        val repo = wallpaperRepository(
            wallhavenApi = wallhavenApi,
            sourceMetrics = sourceMetrics,
            wallhavenProviderEnabled = false,
        )

        val result = repo.getWallhaven(page = 3)

        assertTrue(result.items.isEmpty())
        assertEquals(0, result.totalCount)
        assertEquals(3, result.currentPage)
        assertFalse(result.hasMore)
        assertEquals(1L, sourceMetrics.snapshot("wallhaven")?.disabledCount)
        coVerify(exactly = 0) {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `getDiscover with pexels disabled still returns base wallpaper sources`() = runTest {
        val wallhavenApi = mockk<WallhavenApi>()
        val pixabayApi = mockk<PixabayApi>()
        val pexelsApi = mockk<PexelsApi>()
        val sourceMetrics = SourceMetrics()
        coEvery {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns wallhavenResponse("base_wh")
        coEvery {
            pixabayApi.searchPhotos(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns pixabayPhotoResponse("base_pb")
        val repo = wallpaperRepository(
            wallhavenApi = wallhavenApi,
            pixabayApi = pixabayApi,
            pexelsApi = pexelsApi,
            sourceMetrics = sourceMetrics,
            pexelsProviderEnabled = false,
            pixabayApiKey = "pixabay-key",
        )

        val result = repo.getDiscover(page = 1)

        assertTrue(result.items.any { it.source == ContentSource.WALLHAVEN })
        assertTrue(result.items.any { it.source == ContentSource.PIXABAY })
        assertTrue(result.items.none { it.source == ContentSource.PEXELS })
        assertEquals(1L, sourceMetrics.snapshot("pexels")?.disabledCount)
        coVerify(exactly = 0) { pexelsApi.curatedPhotos(any(), any(), any()) }
        coVerify(exactly = 0) { pexelsApi.searchPhotos(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `getPexelsCurated keeps photographer and source page context`() = runTest {
        val pexelsApi = mockk<PexelsApi>()
        coEvery { pexelsApi.curatedPhotos(any(), any(), any()) } returns PexelsPhotoResponse(
            totalResults = 1,
            page = 1,
            photos = listOf(
                PexelsPhoto(
                    id = 42,
                    width = 1440,
                    height = 3200,
                    url = "https://www.pexels.com/photo/aurora-42/",
                    photographer = "Mira Lane",
                    src = PexelsPhotoSrc(
                        original = "https://images.pexels.com/photos/42/original.jpg",
                        medium = "https://images.pexels.com/photos/42/medium.jpg",
                    ),
                ),
            ),
        )
        val repo = wallpaperRepository(
            pexelsApi = pexelsApi,
            pexelsApiKey = "pexels-key",
        )

        val wallpaper = repo.getPexelsCurated(page = 1).items.single()

        assertEquals(ContentSource.PEXELS, wallpaper.source)
        assertEquals("Mira Lane", wallpaper.uploaderName)
        assertEquals("https://www.pexels.com/photo/aurora-42/", wallpaper.sourcePageUrl)
    }

    @Test
    fun `getPixabay uses fresh cache before api call`() = runTest {
        val pixabayApi = mockk<PixabayApi>()
        val cacheManager = mockk<WallpaperCacheManager>()
        val cached = listOf(wallpaper("pb_cached", source = ContentSource.PIXABAY))
        coEvery { cacheManager.getCached("pixabay_0_1", ContentSource.PIXABAY) } returns cached

        val repo = wallpaperRepository(
            pixabayApi = pixabayApi,
            cacheManager = cacheManager,
            pixabayApiKey = "pixabay-key",
        )

        val result = repo.getPixabay(page = 1)

        assertEquals(cached, result.items)
        assertEquals(1, result.totalCount)
        assertFalse(result.hasMore)
        coVerify(exactly = 0) {
            pixabayApi.searchPhotos(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `pixabay rate-limit backoff reads retry headers`() {
        assertEquals(42_000L, pixabayRateLimitBackoffMillis(http429("Retry-After" to "42")))
        assertEquals(7_000L, pixabayRateLimitBackoffMillis(http429("X-RateLimit-Reset" to "7")))
        assertNull(pixabayRateLimitBackoffMillis(IllegalStateException("not rate limited")))
    }

    @Test
    fun `a search keeps what one source found when the others fail`() = runTest {
        val wallhavenApi = mockk<WallhavenApi>()
        coEvery {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns wallhavenResponse("forest")
        val commons = mockk<CommonsRepository>()
        coEvery { commons.getPictures(any(), any()) } throws java.io.IOException("Wikimedia Commons is busy")
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        coEvery { cacheManager.getStaleCached(any()) } returns null

        val search = wallpaperRepository(wallhavenApi = wallhavenApi, commons = commons, cacheManager = cacheManager)
            .searchAll("forest")

        assertEquals(listOf("wh_forest"), search.result.items.map { it.id })
        assertEquals(setOf(ContentSource.WIKIMEDIA, ContentSource.WALLHAVEN), search.asked)
        assertEquals(setOf(ContentSource.WIKIMEDIA), search.failures.keys)
    }

    @Test
    fun `a source that never answers fails the search's own time limit instead of holding it up`() = runTest {
        val wallhavenApi = mockk<WallhavenApi>()
        coEvery {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } coAnswers { kotlinx.coroutines.awaitCancellation() }
        val commons = mockk<CommonsRepository>()
        coEvery { commons.getPictures(any(), any()) } returns SearchResult(listOf(wallpaper("commons_1", ContentSource.WIKIMEDIA)), 1, 1, false)

        val search = wallpaperRepository(wallhavenApi = wallhavenApi, commons = commons).searchAll("forest")

        assertEquals(listOf("commons_1"), search.result.items.map { it.id })
        assertTrue(search.failures.getValue(ContentSource.WALLHAVEN) is java.net.SocketTimeoutException)
    }

    @Test
    fun `a source too slow for Popular or a search gives the page it has saved`() = runTest {
        val commons = mockk<CommonsRepository>()
        coEvery { commons.getPictures(any(), any()) } coAnswers { kotlinx.coroutines.awaitCancellation() }
        val saved = wallpaper("commons_1", ContentSource.WIKIMEDIA)
        val cacheManager = mockk<WallpaperCacheManager>(relaxed = true)
        coEvery { cacheManager.getStaleCached(any()) } returns null
        coEvery { cacheManager.getCached(any(), any()) } returns null
        coEvery { cacheManager.getStaleCached(match { it.startsWith("commons_") }) } returns listOf(saved)
        val repository = wallpaperRepository(
            commons = commons,
            cacheManager = cacheManager,
            wallhavenProviderEnabled = false,
            bingProviderEnabled = false,
        )

        assertEquals(listOf(saved), repository.getDiscover(page = 1).items)
        val search = repository.searchAll("forest")
        assertEquals(listOf(saved), search.result.items)
        assertTrue(search.failures.isEmpty())
    }

    @Test
    fun `words Commons has no category for leave a search with nobody to ask once Wallhaven is off`() = runTest {
        val commons = mockk<CommonsRepository>()

        val search = wallpaperRepository(commons = commons, wallhavenProviderEnabled = false).searchAll("neon glow cyberpunk")

        assertTrue(search.asked.isEmpty())
        assertTrue(search.failures.isEmpty())
        coVerify(exactly = 0) { commons.getPictures(any(), any()) }
    }

    @Test
    fun `the feed takes the user's styles in turn, each with its own pages`() {
        val styles = listOf("minimal", "amoled", "unknown", "dark")

        assertEquals(
            listOf("minimal clean" to 1, "dark background" to 1, "dark night" to 1, "minimal clean" to 2),
            (1..4).map { styleQueryForPage(styles, it) },
        )
        assertNull(styleQueryForPage(listOf("unknown"), 1))
        assertNull(styleQueryForPage(emptyList(), 1))
    }

    @Test
    fun `amoled is put into words Wallhaven has`() {
        assertEquals("dark background anime", wallhavenWords("AMOLED anime"))
        assertEquals("black dark background", wallhavenWords("black oled"))
        assertEquals("like:abc123", wallhavenWords("like:abc123"))
        assertEquals("cooled lava", wallhavenWords("cooled lava"))
    }

    /** Five entries saved from science.nasa.gov on 2026-12-23: a video among pictures, old credit labels included. */
    private fun nasaRecording(): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/nasa/apod-basic.json")).use { it.readBytes() }

    private fun nasaApi(http: ScriptedHttp): NasaApodApi = Retrofit.Builder()
        .baseUrl(NasaApodApi.BASE_URL)
        .client(http.client())
        .addConverterFactory(MoshiConverterFactory.create())
        .build()
        .create(NasaApodApi::class.java)

    @Test
    fun `Newest puts what Commons and Wallhaven added in one order by date`() = runTest {
        val commons = mockk<CommonsRepository> {
            coEvery { getDatedPictures(listOf("Category:Quality images"), 1) } returns datedCommons(
                hasMore = true,
                "commons_1" to Instant.parse("2026-12-22T05:33:00Z"),
                "commons_2" to Instant.parse("2026-12-21T05:30:00Z"),
            )
            coEvery { getDatedPictures(listOf("Category:Quality images"), 2) } returns datedCommons(hasMore = false)
        }
        val wallhaven = mockk<WallhavenApi> {
            coEvery {
                search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
            } returns WallhavenSearchResponse(
                data = listOf(
                    WallhavenWallpaper(id = "new", path = "https://w.wallhaven.cc/new.jpg", createdAt = "2026-12-22 20:01:11"),
                    WallhavenWallpaper(id = "old", path = "https://w.wallhaven.cc/old.jpg", createdAt = "2026-12-21 23:59:59"),
                ),
                meta = WallhavenMeta(currentPage = 1, lastPage = 1, total = 2),
            )
        }

        val result = wallpaperRepository(wallhavenApi = wallhaven, commons = commons).getNewest()

        assertEquals(listOf("wh_new", "commons_1", "wh_old", "commons_2"), result.items.map { it.id })
        assertFalse(result.hasMore)
        coVerify(exactly = 1) {
            wallhaven.search(any(), any(), any(), "date_added", any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `Newest never asks a source that's off, not even for a later page`() = runTest {
        val wallhaven = mockk<WallhavenApi>()
        val commons = mockk<CommonsRepository> {
            coEvery { getDatedPictures(any(), 1) } returns
                datedCommons(hasMore = false, "commons_1" to Instant.parse("2026-12-22T05:33:00Z"))
        }
        val metrics = SourceMetrics()

        val result = wallpaperRepository(
            wallhavenApi = wallhaven,
            commons = commons,
            sourceMetrics = metrics,
            wallhavenProviderEnabled = false,
        ).getNewest()

        assertEquals(listOf("commons_1"), result.items.map { it.id })
        assertFalse(result.hasMore)
        coVerify(exactly = 0) {
            wallhaven.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `Newest with no connection shows the last first page, without a source that's off now`() = runTest {
        val commons = mockk<CommonsRepository> {
            coEvery { getDatedPictures(any(), any()) } throws UnknownHostException("offline")
        }
        val saved = listOf("commons_1" to ContentSource.WIKIMEDIA, "wh_1" to ContentSource.WALLHAVEN).map { (id, source) ->
            Wallpaper(
                id = id,
                source = source,
                thumbnailUrl = "https://example.com/$id.jpg",
                fullUrl = "https://example.com/$id.jpg",
                width = 1440,
                height = 3200,
            )
        }
        val cache = mockk<WallpaperCacheManager>(relaxed = true) {
            coEvery { getStaleCached("newest_1") } returns saved
        }
        val repository = wallpaperRepository(commons = commons, cacheManager = cache, wallhavenProviderEnabled = false)

        val first = repository.getNewest()

        assertEquals(listOf("commons_1"), first.items.map { it.id })
        assertFalse(first.hasMore)
        assertThrows(UnknownHostException::class.java) { runBlocking { repository.getNewest(page = 2) } }
    }

    private fun datedCommons(hasMore: Boolean, vararg pictures: Pair<String, Instant>) = SearchResult(
        items = pictures.map { (id, addedAt) ->
            DatedWallpaper(
                Wallpaper(
                    id = id,
                    source = ContentSource.WIKIMEDIA,
                    thumbnailUrl = "https://upload.wikimedia.org/$id.jpg",
                    fullUrl = "https://upload.wikimedia.org/$id.jpg",
                    width = 3000,
                    height = 4000,
                ),
                addedAt,
            )
        },
        totalCount = pictures.size,
        currentPage = 1,
        hasMore = hasMore,
    )

    private fun featuredFeed(address: String) = WikimediaFeaturedResponse(
        image = WikimediaPotdImage(
            title = "File:Today.jpg",
            image = WikimediaThumbnail(source = address, width = 4000, height = 3000),
        ),
    )

    private fun pictureOfTheDay(address: String): WikimediaPotdApi = mockk {
        coEvery { getFeatured(any(), any(), any()) } returns featuredFeed(address)
    }

    private fun featuredCommons(vararg files: String) = SearchResult(
        items = files.map { file ->
            Wallpaper(
                id = "commons_$file",
                source = ContentSource.WIKIMEDIA,
                thumbnailUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/$file/640px-$file",
                fullUrl = "https://upload.wikimedia.org/wikipedia/commons/a/ab/$file",
                width = 3000,
                height = 4000,
            )
        },
        totalCount = files.size,
        currentPage = 1,
        hasMore = false,
    )

    private fun apodEntry() = NasaApodEntry(
        date = "2026-12-23",
        mediaType = "image",
        hdUrl = "https://example.com/galaxy.jpg",
    )

    private fun quietCommons(): CommonsRepository = mockk {
        coEvery { getPictures(any(), any()) } returns SearchResult(emptyList(), 0, 1, false)
    }

    private fun wallpaperRepository(
        wallhavenApi: WallhavenApi = mockk(),
        bingApi: BingDailyApi = mockk(),
        nasaApodApi: NasaApodApi = mockk(relaxed = true),
        wikimediaPotdApi: WikimediaPotdApi = mockk(relaxed = true),
        commons: CommonsRepository = quietCommons(),
        lemmyApi: LemmyApi = mockk(relaxed = true),
        pixabayApi: PixabayApi = mockk(),
        pexelsApi: PexelsApi = mockk(),
        cacheManager: WallpaperCacheManager = mockk(relaxed = true),
        sourceMetrics: SourceMetrics = SourceMetrics(),
        wallhavenProviderEnabled: Boolean = true,
        bingProviderEnabled: Boolean = true,
        wikimediaProviderEnabled: Boolean = true,
        nasaProviderEnabled: Boolean = true,
        pexelsProviderEnabled: Boolean = true,
        pixabayProviderEnabled: Boolean = true,
        pexelsApiKey: String = "",
        pixabayApiKey: String = "",
    ): WallpaperRepository {
        val prefs = mockk<PreferencesManager>()
        every { prefs.wallhavenProviderEnabled } returns flowOf(wallhavenProviderEnabled)
        every { prefs.bingProviderEnabled } returns flowOf(bingProviderEnabled)
        every { prefs.wikimediaProviderEnabled } returns flowOf(wikimediaProviderEnabled)
        every { prefs.nasaProviderEnabled } returns flowOf(nasaProviderEnabled)
        every { prefs.pexelsProviderEnabled } returns flowOf(pexelsProviderEnabled)
        every { prefs.pixabayProviderEnabled } returns flowOf(pixabayProviderEnabled)
        every { prefs.providerSetup } returns flowOf(
            ProviderSetup(
                enabled = mapOf(
                    ContentSource.WALLHAVEN to wallhavenProviderEnabled,
                    ContentSource.WIKIMEDIA to wikimediaProviderEnabled,
                    ContentSource.NASA to nasaProviderEnabled,
                    ContentSource.BING to bingProviderEnabled,
                    ContentSource.PEXELS to pexelsProviderEnabled,
                    ContentSource.PIXABAY to pixabayProviderEnabled,
                ),
                keyed = buildSet {
                    if (pexelsApiKey.isNotEmpty()) add(ContentSource.PEXELS)
                    if (pixabayApiKey.isNotEmpty()) add(ContentSource.PIXABAY)
                },
            ),
        )
        every { prefs.wallhavenApiKey } returns flowOf("")
        every { prefs.pexelsApiKey } returns flowOf(pexelsApiKey)
        every { prefs.pixabayApiKey } returns flowOf(pixabayApiKey)
        every { prefs.showSketchyContent } returns flowOf(false)
        every { prefs.showNsfwContent } returns flowOf(false)
        every { prefs.preferredResolution } returns flowOf("1080x1920")
        return WallpaperRepository(
            wallhavenApi = wallhavenApi,
            bingApi = bingApi,
            nasaApodApi = nasaApodApi,
            wikimediaPotdApi = wikimediaPotdApi,
            commons = commons,
            lemmyApi = lemmyApi,
            pixabayApi = pixabayApi,
            pexelsApi = pexelsApi,
            cacheManager = cacheManager,
            prefs = prefs,
            sourceMetrics = sourceMetrics,
        )
    }

    private fun http429(vararg headers: Pair<String, String>): HttpException {
        val headerPairs = headers.flatMap { listOf(it.first, it.second) }.toTypedArray()
        val rawResponse = okhttp3.Response.Builder()
            .request(Request.Builder().url("https://pixabay.com/api/").build())
            .protocol(Protocol.HTTP_1_1)
            .code(429)
            .message("Too Many Requests")
            .headers(Headers.headersOf(*headerPairs))
            .build()
        return HttpException(Response.error<Any>("".toResponseBody(null), rawResponse))
    }

    private fun wallhavenResponse(id: String) = WallhavenSearchResponse(
        data = listOf(
            WallhavenWallpaper(
                id = id,
                url = "https://wallhaven.cc/w/$id",
                dimensionX = 1440,
                dimensionY = 3200,
                path = "https://w.wallhaven.cc/full/$id.jpg",
                thumbs = WallhavenThumbs(
                    large = "https://th.wallhaven.cc/lg/$id.jpg",
                ),
            ),
        ),
        meta = WallhavenMeta(currentPage = 1, lastPage = 1, total = 1),
    )

    private fun pixabayPhotoResponse(id: String) = PixabayPhotoResponse(
        total = 1,
        totalHits = 1,
        hits = listOf(
            PixabayPhoto(
                id = id.hashCode().toLong(),
                pageUrl = "https://pixabay.com/photos/$id/",
                tags = "abstract, phone",
                webformatUrl = "https://cdn.pixabay.com/photo/$id-web.jpg",
                largeImageUrl = "https://cdn.pixabay.com/photo/$id-large.jpg",
                imageWidth = 1440,
                imageHeight = 3200,
                user = "Pixabay Maker",
            ),
        ),
    )

    private fun bingResponse(id: String) = BingImageResponse(
        images = listOf(
            BingImage(
                startDate = "20260611",
        urlbase = "/th?id=OHR.$id",
                copyright = "Daily image",
                title = "Daily image",
            ),
        ),
    )

    private fun wallpaper(
        id: String,
        source: ContentSource = ContentSource.WALLHAVEN,
    ) = Wallpaper(
        id = id,
        source = source,
        thumbnailUrl = "https://example.com/$id-thumb.jpg",
        fullUrl = "https://example.com/$id.jpg",
        width = 1440,
        height = 3200,
    )
}
