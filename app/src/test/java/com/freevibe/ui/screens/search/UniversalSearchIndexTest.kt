package com.freevibe.ui.screens.search

import com.freevibe.data.legal.ProviderBuild
import com.freevibe.data.legal.ProviderChannel
import com.freevibe.data.legal.ProviderSetup
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.DownloadEntity
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.WallpaperCollectionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalSearchIndexTest {
    @Test
    fun `provider cards list what each search queries and why one can't run`() {
        val setup = ProviderSetup(
            enabled = mapOf(
                ContentSource.WALLHAVEN to false,
                ContentSource.PEXELS to true,
                ContentSource.PIXABAY to true,
                ContentSource.WIKIMEDIA to false,
                ContentSource.REDDIT to true,
                ContentSource.YOUTUBE to false,
                ContentSource.COMMUNITY to true,
            ),
            keyed = emptySet(),
        )
        fun cards(online: Boolean) =
            buildProviderActions("neon", online, setup, ProviderBuild.FULL, ProviderChannel.GITHUB).associateBy { it.section }

        val online = cards(online = true)
        assertEquals("Reddit answers without a key", listOf(ContentSource.REDDIT), online.getValue(UniversalProviderSection.WALLPAPERS).sources)
        assertEquals(null, online.getValue(UniversalProviderSection.WALLPAPERS).disabledReason)
        assertEquals(
            UniversalProviderDisabledReason.NEEDS_KEY,
            buildProviderActions(
                "neon",
                true,
                setup.copy(enabled = setup.enabled + (ContentSource.REDDIT to false)),
                ProviderBuild.FULL,
                ProviderChannel.GITHUB,
            ).first { it.section == UniversalProviderSection.WALLPAPERS }.disabledReason,
        )
        assertEquals(listOf(ContentSource.REDDIT), online.getValue(UniversalProviderSection.VIDEOS).sources)
        assertEquals(listOf(ContentSource.BUNDLED), online.getValue(UniversalProviderSection.SOUNDS).sources)

        val offline = cards(online = false)
        assertEquals(UniversalProviderDisabledReason.OFFLINE, offline.getValue(UniversalProviderSection.VIDEOS).disabledReason)
        assertTrue("Aura Originals search without a connection", offline.getValue(UniversalProviderSection.SOUNDS).enabled)
        assertTrue(offline.getValue(UniversalProviderSection.SOUNDS).worksOffline)
        assertEquals(
            UniversalProviderDisabledReason.NEED_QUERY,
            buildProviderActions(" ", true, setup, ProviderBuild.FULL, ProviderChannel.GITHUB).first().disabledReason,
        )
    }

    @Test
    fun `blank query returns no local results`() {
        assertTrue(
            buildUniversalSearchResults(
                query = " ",
                favorites = emptyList(),
                downloads = emptyList(),
                collections = emptyList(),
            ).isEmpty(),
        )
    }

    @Test
    fun `query returns segmented offline library results`() {
        val results = buildUniversalSearchResults(
            query = "neon",
            favorites = listOf(
                FavoriteEntity(
                    id = "wall-1",
                    source = "WALLHAVEN",
                    type = "WALLPAPER",
                    thumbnailUrl = "",
                    fullUrl = "https://example.test/neon-wall.jpg",
                    name = "Neon city",
                    category = "AMOLED",
                    offlinePath = "/storage/emulated/0/Pictures/neon-wall.jpg",
                ),
                FavoriteEntity(
                    id = "sound-1",
                    source = "YOUTUBE",
                    type = "SOUND",
                    thumbnailUrl = "",
                    fullUrl = "https://example.test/neon-chime.mp3",
                    name = "Neon chime",
                    fileType = "mp3",
                ),
            ),
            downloads = listOf(
                DownloadEntity(
                    id = "video-1",
                    source = "YOUTUBE",
                    type = "VIDEO",
                    localPath = "/storage/emulated/0/Movies/neon-loop.mp4",
                    name = "Neon loop",
                ),
                DownloadEntity(
                    id = "download-1",
                    source = "WALLHAVEN",
                    type = "WALLPAPER",
                    localPath = "/storage/emulated/0/Pictures/neon-local.jpg",
                    name = "Neon local",
                ),
            ),
            collections = listOf(
                WallpaperCollectionEntity(
                    collectionId = 7,
                    name = "Neon pack",
                ),
            ),
        )

        val sections = results.map { it.section }.toSet()
        listOf(
            UniversalSearchSection.WALLPAPERS,
            UniversalSearchSection.VIDEOS,
            UniversalSearchSection.SOUNDS,
            UniversalSearchSection.COLLECTIONS,
            UniversalSearchSection.DOWNLOADS,
            UniversalSearchSection.LOCAL_FILES,
        ).forEach { section ->
            assertTrue("Missing section $section in $sections", section in sections)
        }
        // FAVORITES is an overflow section: both favorites already appear in their
        // typed sections, so listing them again would duplicate results.
        assertTrue(results.none { it.section == UniversalSearchSection.FAVORITES })
        assertEquals(
            UniversalSearchBadge.LOCAL,
            results.first { it.section == UniversalSearchSection.DOWNLOADS }.badge,
        )
    }

    @Test
    fun `download results carry the download itself so Open can land on its row`() {
        val video = DownloadEntity(
            id = "pexels_video_9",
            source = "PEXELS",
            type = "VIDEO",
            localPath = "/storage/emulated/0/Movies/tide-loop.mp4",
            name = "Tide loop",
        )
        val results = buildUniversalSearchResults(
            query = "tide",
            favorites = emptyList(),
            downloads = listOf(video),
            collections = emptyList(),
        )

        listOf(
            UniversalSearchSection.VIDEOS,
            UniversalSearchSection.DOWNLOADS,
            UniversalSearchSection.LOCAL_FILES,
        ).forEach { section ->
            assertEquals(
                "$section result must target the exact download",
                UniversalSearchTarget.Download(video),
                results.single { it.section == section }.target,
            )
        }
    }

    @Test
    fun `a saved video leads to Favorites and never to the wallpaper screen`() {
        val video = FavoriteEntity(
            id = "yt_dQw4w9WgXcQ",
            source = "YOUTUBE",
            type = "VIDEO",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            fullUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            name = "Neon rain loop",
        )
        fun search(favorite: FavoriteEntity) = buildUniversalSearchResults(
            query = "neon",
            favorites = listOf(favorite),
            downloads = emptyList(),
            collections = emptyList(),
        )

        val saved = search(video).single()
        assertEquals(UniversalSearchSection.FAVORITES, saved.section)
        assertEquals(UniversalSearchTarget.FavoriteBucket("VIDEO"), saved.target)

        // A row with a file on the phone is listed twice. Neither result may open it as a picture.
        val withFile = search(video.copy(type = "video", offlinePath = "/storage/emulated/0/Movies/neon-rain.mp4"))
        assertEquals(
            setOf(UniversalSearchSection.FAVORITES, UniversalSearchSection.LOCAL_FILES),
            withFile.map { it.section }.toSet(),
        )
        withFile.forEach { result ->
            assertEquals("${result.section}", UniversalSearchTarget.FavoriteBucket("VIDEO"), result.target)
        }
    }

    @Test
    fun `url and raw path fields do not match queries`() {
        val results = buildUniversalSearchResults(
            query = "https",
            favorites = listOf(
                FavoriteEntity(
                    id = "wall-1",
                    source = "WALLHAVEN",
                    type = "WALLPAPER",
                    thumbnailUrl = "https://example.test/thumb.jpg",
                    fullUrl = "https://example.test/full.jpg",
                    name = "Sunset ridge",
                ),
            ),
            downloads = listOf(
                DownloadEntity(
                    id = "download-1",
                    source = "WALLHAVEN",
                    type = "WALLPAPER",
                    localPath = "/storage/emulated/0/Pictures/sunset.jpg",
                    name = "Sunset local",
                ),
            ),
            collections = emptyList(),
        )

        assertTrue("Generic URL tokens must not match every item: $results", results.isEmpty())
    }
}
