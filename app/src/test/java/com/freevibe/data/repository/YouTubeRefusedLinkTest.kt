package com.freevibe.data.repository

import android.app.Application
import com.freevibe.data.legal.isProviderAvailableInCurrentArtifact
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.service.SourceMetrics
import com.freevibe.service.YouTubeYtDlpRequestFactory
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.YoutubeDLResponse
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which extractor finds the next link once YouTube has refused one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class YouTubeRefusedLinkTest {

    private val request = YoutubeDLRequest("https://www.youtube.com/watch?v=$VIDEO")
    private val repository = YouTubeRepository(
        sourceMetrics = SourceMetrics(),
        prefs = mockk<PreferencesManager> { every { youtubeProviderEnabled } returns flowOf(true) },
        ytDlpUpdateManager = mockk(relaxed = true),
        ytDlpRequestFactory = mockk<YouTubeYtDlpRequestFactory> { coEvery { create(any()) } returns request },
    )

    @Before
    fun setUp() {
        assumeTrue(isProviderAvailableInCurrentArtifact(ContentSource.YOUTUBE))
        val found = YoutubeDLResponse(emptyList(), 0, 0L, "$YT_DLP_LINK\n", "")
        mockkObject(YoutubeDL)
        every { YoutubeDL.execute(any(), any(), any<(Float, Long, String) -> Unit>()) } returns found
        every { YoutubeDL.execute(any(), any(), any<Boolean>(), any()) } returns found
    }

    @After
    fun tearDown() = unmockkObject(YoutubeDL)

    @Test
    fun `a refused preview link is forgotten and yt-dlp finds the next one`() = runTest {
        repository.rememberAudioPreviewUrl(VIDEO, REFUSED, System.currentTimeMillis())
        assertEquals("a link that still works is kept", REFUSED, repository.getAudioPreviewUrl(VIDEO))

        assertEquals(YT_DLP_LINK, repository.getAudioPreviewUrl(VIDEO, linkRefused = true))

        assertEquals("worstaudio", request.getOption("-f"))
        assertEquals(YouTubeExtractionEngine.YT_DLP, repository.extractionStatus.value.activeEngine)
        assertEquals(YouTubeExtractionMode.HEALTHY, repository.extractionStatus.value.mode)
        assertEquals("the new link is the one kept", YT_DLP_LINK, repository.getAudioPreviewUrl(VIDEO))
    }

    @Test
    fun `a refused download link is replaced through yt-dlp at full quality`() = runTest {
        assertEquals(YT_DLP_LINK, repository.getAudioStreamUrl(VIDEO, linkRefused = true))

        assertEquals("bestaudio", request.getOption("-f"))
        assertEquals(YouTubeExtractionEngine.YT_DLP, repository.extractionStatus.value.activeEngine)
        assertFalse("a full-quality link never becomes the preview's", repository.isCached(VIDEO))
    }

    private companion object {
        const val VIDEO = "dQw4w9WgXcQ"
        const val REFUSED = "https://rr1.example.test/videoplayback?itag=139"
        const val YT_DLP_LINK = "https://rr2.example.test/videoplayback?itag=249"
    }
}
