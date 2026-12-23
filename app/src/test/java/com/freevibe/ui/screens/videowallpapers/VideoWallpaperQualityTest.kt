package com.freevibe.ui.screens.videowallpapers

import com.freevibe.data.legal.isProviderAvailableInCurrentArtifact
import com.freevibe.data.model.ContentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoWallpaperQualityTest {

    @Test
    fun `quality floor drops weak off-fit videos when stronger set exists`() {
        val strongCandidates = listOf(
            video(
                id = "px_one",
                source = "Pexels",
                title = "Abstract loop",
                duration = 12,
                popularity = 12_000,
                videoWidth = 1080,
                videoHeight = 1920,
            ),
            video(
                id = "pb_two",
                source = "Pixabay",
                title = "Ambient particles",
                duration = 10,
                popularity = 8_500,
                videoWidth = 1080,
                videoHeight = 1920,
            ),
            video(
                id = "pb_three",
                source = "Pixabay",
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

        val expectedSize = if (isProviderAvailableInCurrentArtifact(ContentSource.YOUTUBE)) 4 else 3
        assertEquals(expectedSize, ranked.size)
        assertTrue(ranked.none { it.id == "yt_weak" })
    }

    @Test
    fun `phone fit filter respects landscape orientation`() {
        val portrait = video(
            id = "portrait_one",
            source = "Pexels",
            title = "Portrait loop",
            duration = 12,
            popularity = 5_000,
            videoWidth = 1080,
            videoHeight = 1920,
        )
        val landscape = video(
            id = "landscape_one",
            source = "Pixabay",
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

        assertEquals(listOf("landscape_one"), ranked.map { it.id })
        assertFalse(ranked.any { it.id == "portrait_one" })
    }

    @Test
    fun `sources take turns while quality stays ordered within each`() {
        val ranked = rankVideoWallpapers(
            items = listOf(
                video("px_2", "Pexels", "Neon loop", 11, 15_000, 1080, 1920),
                video("px_1", "Pexels", "Abstract loop", 12, 40_000, 1080, 1920),
                video("pb_2", "Pixabay", "Rain loop", 10, 15_000, 1080, 1920),
                video("pb_1", "Pixabay", "Ambient loop", 12, 40_000, 1080, 1920),
                video("yt_1", "YouTube", "Galaxy loop", 12, 40_000, 1080, 1920),
            ),
            filter = VideoFocusFilter.BEST,
            orientation = OrientationFilter.PORTRAIT,
        )

        val keyed = listOf("px_1", "pb_1", "px_2", "pb_2")
        val expected = if (isProviderAvailableInCurrentArtifact(ContentSource.YOUTUBE)) listOf("yt_1") + keyed else keyed
        assertEquals(expected, ranked.map { it.id })
    }

    @Test
    fun `live video ranking omits legacy providers`() {
        val ranked = rankVideoWallpapers(
            items = listOf(
                video("legacy", "Klipy", "Old loop", 12, 50_000, 1080, 1920),
                video("retired", "Reddit", "Cinemagraph loop", 12, 50_000, 1080, 1920),
                video("current", "Pexels", "Current loop", 12, 5_000, 1080, 1920),
            ),
            filter = VideoFocusFilter.BEST,
            orientation = OrientationFilter.PORTRAIT,
        )

        assertEquals(listOf("current"), ranked.map { it.id })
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
