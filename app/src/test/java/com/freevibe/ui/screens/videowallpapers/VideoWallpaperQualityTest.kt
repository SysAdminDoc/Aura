package com.freevibe.ui.screens.videowallpapers

import com.freevibe.data.legal.isProviderAvailableInCurrentArtifact
import com.freevibe.data.model.ContentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoWallpaperQualityTest {

    // YouTube is the only live video source left, and FOSS builds don't ship it.
    private val youtubeShips = isProviderAvailableInCurrentArtifact(ContentSource.YOUTUBE)

    @Test
    fun `quality floor drops weak off-fit videos when stronger set exists`() {
        val strongCandidates = listOf(
            video(
                id = "yt_one",
                source = "YouTube",
                title = "Abstract loop",
                duration = 12,
                popularity = 12_000,
                videoWidth = 1080,
                videoHeight = 1920,
            ),
            video(
                id = "yt_two",
                source = "YouTube",
                title = "Ambient particles",
                duration = 10,
                popularity = 8_500,
                videoWidth = 1080,
                videoHeight = 1920,
            ),
            video(
                id = "yt_three",
                source = "YouTube",
                title = "Rain loop",
                duration = 9,
                popularity = 7_000,
                videoWidth = 1080,
                videoHeight = 1920,
            ),
            video(
                id = "yt_four",
                source = "YouTube",
                title = "Galaxy ambient loop",
                duration = 15,
                popularity = 25_000,
                videoWidth = 1080,
                videoHeight = 1920,
            ),
        )
        val weakCandidate = video(
            id = "yt_weak",
            source = "YouTube",
            title = "Phone setup review",
            duration = 75,
            popularity = 40,
            videoWidth = 1920,
            videoHeight = 1080,
        )

        val ranked = rankVideoWallpapers(
            items = listOf(weakCandidate) + strongCandidates,
            filter = VideoFocusFilter.BEST,
            orientation = OrientationFilter.PORTRAIT,
        )

        assertEquals(if (youtubeShips) 4 else 0, ranked.size)
        assertTrue(ranked.none { it.id == "yt_weak" })
    }

    @Test
    fun `phone fit filter respects landscape orientation`() {
        val portrait = video(
            id = "portrait_one",
            source = "YouTube",
            title = "Portrait loop",
            duration = 12,
            popularity = 5_000,
            videoWidth = 1080,
            videoHeight = 1920,
        )
        val landscape = video(
            id = "landscape_one",
            source = "YouTube",
            title = "Landscape loop",
            duration = 12,
            popularity = 5_500,
            videoWidth = 1920,
            videoHeight = 1080,
        )

        val ranked = rankVideoWallpapers(
            items = listOf(portrait, landscape),
            filter = VideoFocusFilter.PHONE_FIT,
            orientation = OrientationFilter.LANDSCAPE,
        )

        assertEquals(if (youtubeShips) listOf("landscape_one") else emptyList<String>(), ranked.map { it.id })
        assertFalse(ranked.any { it.id == "portrait_one" })
    }

    @Test
    fun `quality stays ordered within a source`() {
        val ranked = rankVideoWallpapers(
            items = listOf(
                video("yt_2", "YouTube", "Neon loop", 11, 15_000, 1080, 1920),
                video("yt_1", "YouTube", "Galaxy loop", 12, 40_000, 1080, 1920),
            ),
            filter = VideoFocusFilter.BEST,
            orientation = OrientationFilter.PORTRAIT,
        )

        assertEquals(if (youtubeShips) listOf("yt_1", "yt_2") else emptyList<String>(), ranked.map { it.id })
    }

    @Test
    fun `live video ranking omits legacy providers`() {
        val ranked = rankVideoWallpapers(
            items = listOf(
                video("legacy", "Klipy", "Old loop", 12, 50_000, 1080, 1920),
                video("retired", "Reddit", "Cinemagraph loop", 12, 50_000, 1080, 1920),
                video("px_saved", "Pexels", "Saved loop", 12, 50_000, 1080, 1920),
                video("pbv_saved", "Pixabay", "Saved loop", 12, 50_000, 1080, 1920),
                video("current", "YouTube", "Current loop", 12, 5_000, 1080, 1920),
            ),
            filter = VideoFocusFilter.BEST,
            orientation = OrientationFilter.PORTRAIT,
        )

        assertEquals(if (youtubeShips) listOf("current") else emptyList<String>(), ranked.map { it.id })
    }
    private fun video(
        id: String,
        source: String,
        title: String,
        duration: Long,
        popularity: Long,
        videoWidth: Int,
        videoHeight: Int,
    ) = VideoWallpaperItem(
        id = id,
        title = title,
        thumbnailUrl = "https://example.com/$id.jpg",
        source = source,
        duration = duration,
        popularity = popularity,
        videoWidth = videoWidth,
        videoHeight = videoHeight,
    )
}
