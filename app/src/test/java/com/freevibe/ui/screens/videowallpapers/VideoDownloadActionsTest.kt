package com.freevibe.ui.screens.videowallpapers

import android.app.Application
import android.content.Context
import com.freevibe.R
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.FitCanvasStyle
import com.freevibe.data.model.MediaTechnicalMetadata
import com.freevibe.data.repository.VideoRemoteRepository
import com.freevibe.data.repository.YouTubeRepository
import com.freevibe.service.Av1CodecSupport
import com.freevibe.service.ScriptedHttp
import com.freevibe.service.SourceMetrics
import com.freevibe.service.VIDEO_WALLPAPER_SCALE_MODE_ZOOM
import com.freevibe.service.VideoWallpaperStorage
import com.freevibe.service.YouTubeYtDlpRequestFactory
import com.freevibe.service.answer
import com.freevibe.service.readMediaTechnicalMetadata
import com.yausername.youtubedl_android.YoutubeDLRequest
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** What Apply fetches and accepts on a device that plays AV1 in hardware and on one that can't. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VideoDownloadActionsTest {

    private val dispatcher = StandardTestDispatcher()
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val state = MutableStateFlow(VideoWallpapersState())
    private val request = YoutubeDLRequest("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
    private val storage = mockk<VideoWallpaperStorage>()
    private val remembered = mutableListOf<Pair<String, String>>()
    private val youtube = VideoWallpaperItem(
        id = "yt_dQw4w9WgXcQ",
        title = "Neon rain loop",
        thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
        source = "YouTube",
        videoId = "dQw4w9WgXcQ",
        contentSource = ContentSource.YOUTUBE,
        sourcePageUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        ShadowToast.reset()
    }

    @After
    fun tearDown() {
        unmockkStatic(READ_METADATA)
        Dispatchers.resetMain()
    }

    private fun actions(
        hardwareAv1: Boolean,
        youtubeRepo: YouTubeRepository = mockk(),
        client: OkHttpClient = mockk { every { newCall(any()) } answers { throw IOException("offline") } },
    ) = VideoDownloadActions(
        context = context,
        youtubeRepo = youtubeRepo,
        prefs = mockk<PreferencesManager> { every { youtubeProviderEnabled } returns flowOf(true) },
        videoRemote = VideoRemoteRepository(context, client),
        videoWallpaperStorage = storage,
        sourceMetrics = SourceMetrics(),
        ytDlpUpdateManager = mockk(relaxed = true),
        ytDlpRequestFactory = mockk<YouTubeYtDlpRequestFactory> { coEvery { create(any()) } returns request },
        av1CodecSupport = mockk<Av1CodecSupport> { every { hasHardwareAv1Decode } returns hardwareAv1 },
        state = state,
        streamUrls = mutableMapOf(youtube.id to FIRST_LINK),
        scope = CoroutineScope(dispatcher),
        rememberStreamUrl = { item, url -> remembered += item.id to url },
    )

    /** Runs the fetch the way storage does, into a file of its own. */
    private fun storageRunsTheFetch() {
        coEvery { storage.findSavedDownloadedVideo(any(), any()) } returns null
        coEvery { storage.prepareDownloadedVideo(any(), any(), any(), any(), any(), any()) } coAnswers {
            val target = File(context.cacheDir, "fetch.mp4")
            runCatching {
                arg<suspend (File) -> Unit>(5).invoke(target)
                target
            }
        }
    }

    private fun savedOriginalWithCodec(codec: String) {
        coEvery { storage.findSavedDownloadedVideo(any(), any()) } returns File(context.cacheDir, "original.mp4")
        coEvery { storage.preparePresentation(any(), any(), any()) } returns Result.failure(IOException("got this far"))
        mockkStatic(READ_METADATA)
        every { readMediaTechnicalMetadata(any(), any()) } returns
            MediaTechnicalMetadata(mimeType = "video/mp4", codec = codec)
    }

    @Test
    fun `a device with AV1 hardware takes the best MP4 whatever its codec`() = runTest(dispatcher) {
        storageRunsTheFetch()

        actions(hardwareAv1 = true).applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())

        assertEquals("bestvideo[ext=mp4][height<=1080]/best[ext=mp4]/best", request.getOption("-f"))
    }

    @Test
    fun `a device without AV1 hardware asks for a rendition that isn't AV1`() = runTest(dispatcher) {
        storageRunsTheFetch()

        actions(hardwareAv1 = false).applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())

        assertEquals(
            "bestvideo[ext=mp4][height<=1080][vcodec!~='av0?1']/best[ext=mp4][vcodec!~='av0?1']/best",
            request.getOption("-f"),
        )
    }

    @Test
    fun `an AV1 file is only refused where it can't play`() = runTest(dispatcher) {
        // The track MIME is video/av01, so this is the name a real file reports.
        savedOriginalWithCodec("AV01")

        actions(hardwareAv1 = false).applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())
        assertEquals(
            context.getString(R.string.video_wp_apply_failed, context.getString(R.string.video_wp_err_av1)),
            ShadowToast.getTextOfLatestToast(),
        )
        coVerify(exactly = 0) { storage.preparePresentation(any(), any(), any()) }

        actions(hardwareAv1 = true).applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())
        coVerify(exactly = 1) { storage.preparePresentation(any(), any(), any()) }
        assertNull(state.value.isApplying)
    }

    @Test
    fun `an H264 file is prepared on a device without AV1 hardware`() = runTest(dispatcher) {
        savedOriginalWithCodec("AVC")

        actions(hardwareAv1 = false).applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())

        coVerify(exactly = 1) { storage.preparePresentation(any(), any(), any()) }
    }

    @Test
    fun `a stream YouTube refuses is fetched again from a new link`() = runTest(dispatcher) {
        storageRunsTheFetch()
        coEvery { storage.preparePresentation(any(), any(), any()) } returns Result.failure(IOException("got this far"))
        val youtubeRepo = mockk<YouTubeRepository> { coEvery { getVideoStreamUrl("dQw4w9WgXcQ") } returns SECOND_LINK }
        val http = ScriptedHttp()
        http.enqueue { it.answer(403) }
        http.enqueue { it.answer(200, "video".toByteArray()) }

        // yt-dlp has no Python here, so this is the fallback that saves the preview's stream.
        actions(hardwareAv1 = true, youtubeRepo, http.client())
            .applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())

        assertEquals(listOf(FIRST_LINK, SECOND_LINK), http.requests.map { it.url.toString() })
        assertEquals("video", File(context.cacheDir, "fetch.mp4").readText())
        assertEquals("the preview uses the new link too", listOf(youtube.id to SECOND_LINK), remembered)
        coVerify(exactly = 1) { storage.preparePresentation(any(), any(), any()) }
    }

    @Test
    fun `a stream YouTube refuses twice says to update the extractor`() = runTest(dispatcher) {
        storageRunsTheFetch()
        val youtubeRepo = mockk<YouTubeRepository> { coEvery { getVideoStreamUrl(any()) } returns SECOND_LINK }
        val http = ScriptedHttp()
        repeat(2) { http.enqueue { it.answer(403) } }

        actions(hardwareAv1 = true, youtubeRepo, http.client())
            .applyOriginal(youtube, VIDEO_WALLPAPER_SCALE_MODE_ZOOM, FitCanvasStyle())

        assertTrue(
            ShadowToast.getTextOfLatestToast(),
            ShadowToast.getTextOfLatestToast().contains(context.getString(R.string.youtube_stream_refused)),
        )
        assertEquals(2, http.requests.size)
        assertNull(state.value.isApplying)
    }

    private companion object {
        const val FIRST_LINK = "https://rr1---sn-abc.googlevideo.com/videoplayback"
        const val SECOND_LINK = "https://rr2---sn-abc.googlevideo.com/videoplayback"
        const val READ_METADATA = "com.freevibe.service.MediaCopyStoreKt"
    }
}
