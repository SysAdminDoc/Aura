package com.freevibe.data.repository

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.RedditFeedMediaType
import com.freevibe.data.model.RedditFeedPreset
import com.freevibe.data.model.RedditFeedPresetStore
import com.freevibe.data.model.Wallpaper
import com.freevibe.service.SourceMetrics
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedditRepositoryTest {

    @Test
    fun `older cached request cannot rewind active cursor`() {
        assertEquals("t3_page2", advanceRedditCursor(null, null, "t3_page2"))
        assertEquals("t3_page3", advanceRedditCursor("t3_page2", "t3_page2", "t3_page3"))
        assertEquals("t3_page3", advanceRedditCursor("t3_page3", null, "t3_page2"))
        assertEquals("t3_page3", advanceRedditCursor("t3_page3", "t3_page2", "t3_page3"))
    }

    @Test
    fun `cooldown skips do not consume or renumber the raw cursor`() = runTest {
        val harness = Harness(listingPage(directImages = 99, rawTailId = "gallerytail"))
        val repository = harness.repository()

        val first = repository.getMultiSubreddit(page = 1)
        val skippedSecond = repository.getMultiSubreddit(page = 2)
        val skippedMuchLater = repository.getMultiSubreddit(page = 9)

        assertEquals(99, first.items.size)
        assertTrue(first.hasMore)
        assertTrue(skippedSecond.items.isEmpty())
        assertTrue(skippedSecond.hasMore)
        assertTrue(skippedMuchLater.items.isEmpty())
        assertTrue(skippedMuchLater.hasMore)
        assertEquals("t3_gallerytail", harness.pageMetadata.values.single())
        assertEquals(1, harness.requests.size)
    }

    @Test
    fun `terminal metadata survives repository recreation without fabricated cursor`() = runTest {
        val harness = Harness(listingPage(directImages = 1))

        val first = harness.repository().getMultiSubreddit(page = 1)
        val relaunched = harness.repository().getMultiSubreddit(page = 1)

        assertEquals(1, first.items.size)
        assertFalse(first.hasMore)
        assertEquals(first.items.map { it.id }, relaunched.items.map { it.id })
        assertFalse(relaunched.hasMore)
        assertEquals("__END__", harness.pageMetadata.values.single())
        assertEquals(1, harness.requests.size)
    }

    @Test
    fun `persisted cooldown prevents process relaunch request burst`() = runTest {
        val harness = Harness(listingPage(directImages = 100))
        harness.repository().getMultiSubreddit(page = 1)
        harness.cacheRows.clear()

        val relaunched = harness.repository().getMultiSubreddit(page = 1)

        assertTrue(relaunched.items.isEmpty())
        assertTrue(relaunched.hasMore)
        assertEquals(1, harness.requests.size)
        assertTrue(harness.nextAllowedAtMs > System.currentTimeMillis())
    }

    @Test
    fun `wallpaper feed reads the active preset`() = runTest {
        val harness = Harness(
            body = listingPage(directImages = 1),
            active = wallpaperPreset("CustomWalls,OLED_Portraits"),
        )

        harness.repository().getMultiSubreddit(page = 1)

        assertTrue(harness.requests.single().contains("/r/CustomWalls+OLED_Portraits/new.json"))
    }

    @Test
    fun `a top preset asks for its time window and rotation can name its own preset`() = runTest {
        val harness = Harness(body = listingPage(directImages = 1))

        harness.repository().getMultiSubreddit(page = 1, preset = wallpaperPreset("Amoledbackgrounds", sort = "top", timeWindow = "year"))

        assertTrue(harness.requests.single().contains("/r/Amoledbackgrounds/top.json?limit=100&t=year"))
    }

    @Test
    fun `adult posts stay out unless the preset and Show NSFW both allow them`() = runTest {
        val body = listingPage(titles = listOf("Calm lake [1440x3200]", "[NSFW] Night shot [1440x3200]", "Beach 18+ [1440x3200]"))
        val adultPreset = wallpaperPreset("iWallpaper").copy(includeAdult = true)

        val safe = Harness(body, active = adultPreset, showNsfw = false).repository().getMultiSubreddit(page = 1)
        val allowed = Harness(body, active = adultPreset, showNsfw = true).repository().getMultiSubreddit(page = 1)
        val presetOff = Harness(body, active = wallpaperPreset("iWallpaper"), showNsfw = true).repository().getMultiSubreddit(page = 1)

        assertEquals(listOf("Calm lake [1440x3200]"), safe.items.map { it.category })
        assertEquals(3, allowed.items.size)
        assertEquals(1, presetOff.items.size)
    }

    @Test
    fun `minimum size skips posts that list a smaller one and keeps posts that list none`() = runTest {
        val body = listingPage(titles = listOf("Tall [1440x3200]", "Short [1080x1920]", "No size given"))
        val harness = Harness(body, active = wallpaperPreset("iWallpaper").copy(minHeight = 2400))

        val page = harness.repository().getMultiSubreddit(page = 1)

        assertEquals(listOf("Tall [1440x3200]", "No size given"), page.items.map { it.category })
    }

    @Test
    fun `a stricter preset never reads the pages cached for a looser one`() = runTest {
        val body = listingPage(titles = listOf("Tall [1440x3200]", "Short [1080x1920]"))
        val loose = wallpaperPreset("iWallpaper")
        val harness = Harness(body, active = loose)
        val repository = harness.repository()

        val first = repository.getMultiSubreddit(page = 1)
        // The cooldown holds the second request back, so anything it shows would have to come from a cache.
        val strict = repository.getMultiSubreddit(page = 1, preset = loose.copy(minHeight = 2400))

        assertEquals(2, first.items.size)
        assertTrue(strict.items.isEmpty())
        assertEquals(1, harness.requests.size)
        assertEquals(1, harness.cacheRows.size)
    }

    @Test
    fun `a claim from another feed holds the wallpaper feed back`() = runTest {
        val harness = Harness(listingPage(directImages = 1))
        val repository = harness.repository()

        assertTrue(repository.tryClaimRssRequest())
        val page = repository.getMultiSubreddit(page = 1)

        assertTrue(page.items.isEmpty())
        assertTrue(page.hasMore)
        assertTrue(repository.hasDeferredRequest())
        assertTrue(harness.requests.isEmpty())
    }

    @Test
    fun `only one feed gets the minute's request`() = runTest {
        val repository = Harness(listingPage(directImages = 1)).repository()

        assertTrue(repository.tryClaimRssRequest())
        assertFalse(repository.tryClaimRssRequest())
    }

    @Test
    fun `a wallpaper fetch spends the budget for every other feed`() = runTest {
        val repository = Harness(listingPage(directImages = 1)).repository()

        repository.getMultiSubreddit(page = 1)

        assertFalse(repository.tryClaimRssRequest())
        assertTrue(repository.retryDelayMs() > 0)
    }

    @Test
    fun `a claim made by an earlier process still counts`() = runTest {
        val harness = Harness(listingPage(directImages = 1))

        assertTrue(harness.repository().tryClaimRssRequest())

        assertFalse(harness.repository().tryClaimRssRequest())
    }

    @Test
    fun `a 429 holds every feed back for as long as Reddit asks`() = runTest {
        val repository = Harness(listingPage(directImages = 1)).repository()

        repository.recordRssRateLimit(okhttp3.Headers.headersOf("Retry-After", "300"))

        assertFalse(repository.tryClaimRssRequest())
        assertTrue(repository.retryDelayMs() > 60_000)
    }

    @Test
    fun `a search goes to Reddit's JSON search with the words encoded and pages on`() = runTest {
        val harness = Harness(listingPage(directImages = 99, rawTailId = "tail"), active = wallpaperPreset("iWallpaper,wallpapers"))

        harness.repository().searchWallpapers("inca temple&sun")
        // A later launch, once the minute has passed, continues from the cursor the first page left.
        harness.nextAllowedAtMs = 0L
        harness.repository().searchWallpapers("inca temple&sun", page = 2)

        assertEquals(
            listOf(
                "https://www.reddit.com/r/iWallpaper+wallpapers/search.json?q=inca+temple%26sun&restrict_sr=on&sort=relevance&t=all&limit=100&raw_json=1",
                "https://www.reddit.com/r/iWallpaper+wallpapers/search.json?q=inca+temple%26sun&restrict_sr=on&sort=relevance&t=all&limit=100&count=100&after=t3_tail&raw_json=1",
            ),
            harness.requests,
        )
    }

    @Test
    fun `the wallpaper feed reads Reddit's JSON listing with a descriptive user agent`() = runTest {
        val harness = Harness(listingPage(directImages = 3))

        val page = harness.repository().getMultiSubreddit(page = 1)

        assertEquals(listOf("rd_image1", "rd_image2", "rd_image3"), page.items.map { it.id })
        assertEquals(
            "https://www.reddit.com/r/iWallpaper/new.json?limit=100&raw_json=1",
            harness.requests.single(),
        )
        assertTrue(harness.headers.contains("Accept" to "application/json"))
        assertTrue(harness.headers.single { it.first == "User-Agent" }.second.startsWith("android:com.freevibe:v"))
    }

    @Test
    fun `a post Reddit marks 18+ stays out without Show NSFW even when its title doesn't say so`() = runTest {
        val body = listingPage(titles = listOf("Calm lake [1440x3200]", "Quiet night [1440x3200]"), adultIds = setOf("image2"))
        val adultPreset = wallpaperPreset("iWallpaper").copy(includeAdult = true)

        val safe = Harness(body, active = wallpaperPreset("iWallpaper"), showNsfw = false).repository().getMultiSubreddit(page = 1)
        val allowed = Harness(body, active = adultPreset, showNsfw = true).repository().getMultiSubreddit(page = 1)

        assertEquals(listOf("Calm lake [1440x3200]"), safe.items.map { it.category })
        assertEquals(2, allowed.items.size)
    }

    @Test
    fun `posts asking for a wallpaper stay out of the feed and search`() = runTest {
        val titles = listOf(
            "Neon city [1440x3200]",
            "[Request] the one from my friend's phone",
            "Does anyone have this wallpaper in 4K?",
            "What wallpaper is this?",
            "Looking for the original of this",
            "Where can I find this one",
            "Help me find this artist",
            "Sauce? Saw it on a Pixel",
            "Moon over water [1440x3200]",
            "Sauce pan still life [1440x3200]",
            "Lighthouse [1440x3200]",
            "Looking Glass lake [1440x3200]",
        )
        val body = listingPage(titles = titles, flairs = mapOf("image9" to "Request", "image11" to "Help/Question"))
        val expected = listOf("Neon city [1440x3200]", "Sauce pan still life [1440x3200]", "Looking Glass lake [1440x3200]")

        val feed = Harness(body).repository().getMultiSubreddit(page = 1)
        val search = Harness(body).repository().searchWallpapers("city")

        assertEquals(expected, feed.items.map { it.category })
        assertEquals(expected, search.result.items.map { it.category })
    }

    @Test
    fun `a block page from Reddit is an error, never an empty feed`() = runTest {
        val harness = Harness("<!DOCTYPE html><html><body>Prove your humanity</body></html>")
        harness.responseType = "text/html"

        val error = runCatching { harness.repository().getMultiSubreddit(page = 1) }.exceptionOrNull()

        assertTrue("expected a failure, got $error", error is java.io.IOException)
    }

    @Test
    fun `a search returns what Reddit found`() = runTest {
        val harness = Harness(listingPage(directImages = 2))

        val page = harness.repository().searchWallpapers("temple")

        assertFalse(page.waiting)
        assertEquals(2, page.result.items.size)
        assertTrue(harness.requests.single().contains("/search.json?q=temple"))
    }

    @Test
    fun `a search with the budget spent waits and sends nothing`() = runTest {
        val harness = Harness(listingPage(directImages = 2))
        val repository = harness.repository()

        assertTrue(repository.tryClaimRssRequest())
        val page = repository.searchWallpapers("temple")

        assertTrue(page.waiting)
        assertTrue(page.result.items.isEmpty())
        assertTrue(harness.requests.isEmpty())
    }

    @Test
    fun `a cached search page doesn't wait because another feed is held back`() = runTest {
        val harness = Harness(listingPage(directImages = 2))
        val repository = harness.repository()

        assertEquals(2, repository.searchWallpapers("temple").result.items.size)
        // The first search spent the minute's budget, so the wallpaper feed is the one held back now.
        assertTrue(repository.getMultiSubreddit(page = 1).items.isEmpty())
        assertTrue(repository.hasDeferredRequest())

        val again = repository.searchWallpapers("temple")

        assertFalse(again.waiting)
        assertEquals(2, again.result.items.size)
        assertEquals(1, harness.requests.size)
    }

    @Test
    fun `a blank search asks Reddit for nothing`() = runTest {
        val harness = Harness(listingPage(directImages = 2))

        val page = harness.repository().searchWallpapers("   ")

        assertFalse(page.waiting)
        assertTrue(page.result.items.isEmpty())
        assertTrue(harness.requests.isEmpty())
    }

    private class Harness(
        private val body: String,
        active: RedditFeedPreset = wallpaperPreset("iWallpaper"),
        showNsfw: Boolean = false,
    ) {
        val requests = mutableListOf<String>()
        val cacheRows = mutableMapOf<String, List<Wallpaper>>()
        val pageMetadata = mutableMapOf<Pair<Int, String?>, String>()
        var nextAllowedAtMs: Long = 0L

        private val preferences = mockk<PreferencesManager>().also { prefs ->
            every { prefs.redditProviderEnabled } returns flowOf(true)
            every { prefs.redditFeedPresets } returns flowOf(
                RedditFeedPresetStore(
                    presets = listOf(active, videoPreset),
                    activeWallpaperPresetId = active.id,
                    activeVideoPresetId = videoPreset.id,
                ),
            )
            every { prefs.showNsfwContent } returns flowOf(showNsfw)
            coEvery { prefs.getRedditRssNextCursor(any(), any()) } answers {
                pageMetadata[firstArg<Int>() to secondArg<String?>()].orEmpty()
            }
            coEvery { prefs.setRedditRssNextCursor(any(), any(), any()) } answers {
                pageMetadata[firstArg<Int>() to secondArg<String?>()] = thirdArg()
            }
            coEvery { prefs.getRedditRssNextAllowedAtMs() } answers { nextAllowedAtMs }
            coEvery { prefs.setRedditRssNextAllowedAtMs(any()) } answers {
                nextAllowedAtMs = firstArg()
            }
        }
        private val cacheManager = mockk<WallpaperCacheManager>().also { cache ->
            coEvery { cache.getStaleCached(any()) } answers { cacheRows[firstArg()] }
            coEvery { cache.getCached(any(), any()) } answers { cacheRows[firstArg()] }
            coEvery { cache.cache(any(), any()) } answers {
                cacheRows[firstArg()] = secondArg()
            }
        }
        var responseCode = 200
        var responseType = "application/json"
        val headers = mutableListOf<Pair<String, String>>()
        private val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requests += chain.request().url.toString()
                headers += chain.request().headers.map { it.first to it.second }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(responseCode)
                    .message("HTTP $responseCode")
                    .body(body.toResponseBody(responseType.toMediaType()))
                    .build()
            }
            .build()

        fun repository() = RedditRepository(
            okHttpClient = client,
            cacheManager = cacheManager,
            sourceMetrics = SourceMetrics(),
            prefs = preferences,
        )
    }

    private companion object {
        val videoPreset = RedditFeedPreset(
            id = "video",
            name = "Video",
            mediaType = RedditFeedMediaType.VIDEO,
            subreddits = listOf("Cinemagraphs"),
        )

        fun wallpaperPreset(subreddits: String, sort: String = "new", timeWindow: String = "week") = RedditFeedPreset(
            id = "wall_${subreddits.hashCode()}",
            name = "Walls",
            mediaType = RedditFeedMediaType.WALLPAPER,
            subreddits = subreddits.split(','),
            sort = sort,
            timeWindow = timeWindow,
        )

        /** A JSON listing page the way Reddit sends it: `after` names the last post whenever the page has any. */
        fun listingPage(
            directImages: Int = 0,
            rawTailId: String? = null,
            titles: List<String>? = null,
            adultIds: Set<String> = emptySet(),
            flairs: Map<String, String> = emptyMap(),
        ): String {
            val entryTitles = titles ?: List(directImages) { index -> "Wallpaper image${index + 1} [1440x3200]" }
            val children = entryTitles.mapIndexed { index, title ->
                val id = "image${index + 1}"
                val flair = flairs[id]?.let { "\"$it\"" } ?: "null"
                """{"kind":"t3","data":{"id":"$id","name":"t3_$id","title":"$title","url":"https://i.redd.it/$id.jpg","over_18":${id in adultIds},"link_flair_text":$flair}}"""
            } + listOfNotNull(
                rawTailId?.let { id ->
                    """{"kind":"t3","data":{"id":"$id","name":"t3_$id","title":"Gallery tail","url":"https://www.reddit.com/gallery/$id"}}"""
                },
            )
            val lastId = rawTailId ?: entryTitles.indices.lastOrNull()?.let { "image${it + 1}" }
            val after = lastId?.let { "\"t3_$it\"" } ?: "null"
            return """{"kind":"Listing","data":{"after":$after,"children":[${children.joinToString(",")}]}}"""
        }
    }
}
