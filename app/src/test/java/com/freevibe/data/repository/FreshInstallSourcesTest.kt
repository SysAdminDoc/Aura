package com.freevibe.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.legal.ProviderBuild
import com.freevibe.data.legal.ProviderChannel
import com.freevibe.data.legal.ProviderMediaType
import com.freevibe.data.legal.dailyPickSources
import com.freevibe.data.legal.searchReach
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.remote.wallhaven.WallhavenApi
import com.freevibe.data.remote.wallhaven.WallhavenMeta
import com.freevibe.data.remote.wallhaven.WallhavenSearchResponse
import com.freevibe.data.remote.wallhaven.WallhavenThumbs
import com.freevibe.data.remote.wallhaven.WallhavenWallpaper
import com.freevibe.service.SourceMetrics
import com.freevibe.ui.screens.categories.wallpaperCategories
import com.freevibe.ui.screens.wallpapers.newestReachable
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/**
 * Starts from the preferences a new install has. A default that leaves a tab, search or the daily pick with nobody to
 * ask shows people an empty app, and no test that switches its own sources on can notice.
 */
@RunWith(RobolectricTestRunner::class)
class FreshInstallSourcesTest {

    private val prefs = PreferencesManager(ApplicationProvider.getApplicationContext<Context>())
    private val wallhavenApi = mockk<WallhavenApi>()
    private val commons = mockk<CommonsRepository>()
    private val cacheManager = mockk<WallpaperCacheManager>(relaxed = true).also {
        coEvery { it.getStaleCached(any()) } returns null
    }
    private val repository = WallpaperRepository(
        wallhavenApi = wallhavenApi,
        bingApi = mockk(),
        nasaApodApi = mockk(),
        wikimediaPotdApi = mockk(),
        commons = commons,
        lemmyApi = mockk(),
        pixabayApi = mockk(),
        pexelsApi = mockk(),
        cacheManager = cacheManager,
        prefs = prefs,
        sourceMetrics = SourceMetrics(),
    )

    /** A page of 24, or nothing at all for the word its tags don't have. */
    private fun wallhavenAnswers() {
        coEvery {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } answers {
            val hits = if ("amoled" in firstArg<String>()) 0 else 24
            WallhavenSearchResponse(
                data = List(hits) { n ->
                    WallhavenWallpaper(
                        id = "w$n",
                        url = "https://wallhaven.cc/w/w$n",
                        dimensionX = 1440,
                        dimensionY = 3200,
                        path = "https://w.wallhaven.cc/full/w$n.jpg",
                        thumbs = WallhavenThumbs(large = "https://th.wallhaven.cc/lg/w$n.jpg"),
                    )
                },
                meta = WallhavenMeta(currentPage = 1, lastPage = 1, total = hits),
            )
        }
    }

    private fun commonsAnswers() {
        coEvery { commons.getPictures(any(), any()) } returns SearchResult(
            items = List(30) { n ->
                Wallpaper(
                    id = "commons_$n",
                    source = ContentSource.WIKIMEDIA,
                    thumbnailUrl = "https://thumb.wikimedia.org/$n.jpg",
                    fullUrl = "https://upload.wikimedia.org/$n.jpg",
                    width = 1440,
                    height = 3200,
                )
            },
            totalCount = 30,
            currentPage = 1,
            hasMore = false,
        )
    }

    @Test
    fun `every tab and every kind of search has a source`() = runBlocking {
        val setup = prefs.providerSetup.first()

        for (build in ProviderBuild.entries) {
            assertTrue("$build: Newest", newestReachable(setup, build, ProviderChannel.GITHUB))
            for (type in ProviderMediaType.entries) {
                assertNull("$build: $type", setup.searchReach(type, build = build, channel = ProviderChannel.GITHUB).block)
            }
        }
    }

    @Test
    fun `a typed search and all sixteen categories fill a page`() = runBlocking {
        wallhavenAnswers()
        commonsAnswers()

        assertEquals(16, wallpaperCategories.size)
        for (query in listOf("forest") + wallpaperCategories.map { it.query }) {
            val found = repository.searchAll(query)
            assertTrue("$query found ${found.result.items.size}", found.result.items.size >= 20)
            assertEquals(query, emptyMap<ContentSource, Exception>(), found.failures)
        }
    }

    @Test
    fun `they still do with Commons down, and nine categories do with Wallhaven down`() = runBlocking {
        wallhavenAnswers()
        coEvery { commons.getPictures(any(), any()) } throws IOException("Wikimedia Commons is busy")
        for (query in listOf("forest") + wallpaperCategories.map { it.query }) {
            assertTrue(query, repository.searchAll(query).result.items.size >= 20)
        }

        commonsAnswers()
        coEvery {
            wallhavenApi.search(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } throws IOException("offline")
        assertTrue(repository.searchAll("forest").result.items.size >= 20)
        assertEquals(9, wallpaperCategories.count { repository.searchAll(it.query).result.items.size >= 20 })
    }

    @Test
    fun `the daily pick has a source, and it's Commons when Wikipedia has nothing`() = runBlocking {
        val setup = prefs.providerSetup.first()
        for (build in ProviderBuild.entries) {
            val sources = setup.dailyPickSources(build, ProviderChannel.GITHUB)
            assertEquals("$build", listOf(ContentSource.WIKIMEDIA, ContentSource.NASA), sources.take(2))
        }

        commonsAnswers()
        assertEquals("commons_0", repository.getWallpaperOfTheDay()?.id)
    }
}
