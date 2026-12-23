package com.freevibe.ui.screens.videowallpapers

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.compose.material3.R as PlayerR
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.DEFAULT_FIT_CANVAS_COLOR
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.FitCanvasMode
import com.freevibe.data.model.WALLPAPER_PRESENTATION_FILL
import com.freevibe.data.model.toVideoFavoriteEntity
import com.freevibe.ui.theme.FreeVibeTheme
import io.mockk.every
import io.mockk.mockk
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/**
 * The JVM has no decoder and no network, so every video here ends in a playback error. What's
 * checked is which players are built, what they open and when they're let go.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(UnstableApi::class)
class VideoPreviewPlayersTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val opened = CopyOnWriteArrayList<Uri>()

    // Not found is the one failure ExoPlayer doesn't wait and try again on.
    private val offline = failing { FileNotFoundException("offline") }

    // Any other failure is tried again later, and later never comes while the clock stands still.
    private val stalled = failing { IOException("stalled") }

    private fun failing(failure: () -> IOException) = DataSource.Factory {
        object : BaseDataSource(true) {
            override fun open(dataSpec: DataSpec): Long {
                opened += dataSpec.uri
                throw failure()
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int) = C.RESULT_END_OF_INPUT

            override fun getUri(): Uri? = null

            override fun close() = Unit
        }
    }

    private fun video(index: Int): MediaItem =
        MediaItem.Builder().setUri("https://videos.example/$index.mp4").setCustomCacheKey("video_$index").build()

    /** Playback runs on its own threads, which only see time pass when the test moves the clock. */
    private fun waitFor(what: String, condition: () -> Boolean) {
        composeRule.waitUntil(what, 10_000) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(50))
            shadowOf(Looper.getMainLooper()).idle()
            condition()
        }
    }

    @Test
    fun `the pool stays the same size however many videos go by and lets every player go`() {
        var visit by mutableIntStateOf(0)
        var onScreen by mutableStateOf(false)
        var showing by mutableIntStateOf(0)
        var lent: ExoPlayer? = null
        composeRule.setContent {
            if (onScreen) {
                key(visit) {
                    val players = rememberVideoPreviewPlayers { offline }
                    LaunchedEffect(showing) { players.preload(video(showing), video(showing + 1)) }
                    key(showing) {
                        val player = rememberVideoPreviewPlayer(players, video(showing))
                        VideoPreviewSurface(player, PlayerView.SHOW_BUFFERING_NEVER)
                        lent = player
                    }
                }
            }
        }

        fun browse(videos: Int): Set<ExoPlayer> {
            val built = mutableSetOf<ExoPlayer>()
            visit += 1
            onScreen = true
            repeat(videos) { index ->
                showing = index
                waitFor("video $index has a player") {
                    lent?.currentMediaItem == video(index)
                }
                built += checkNotNull(lent)
                assertEquals("only the video on screen plays", 1, built.count { it.playWhenReady && it.currentMediaItem != null })
            }
            assertTrue("players are alive while the feed is", built.none { it.isReleased })
            onScreen = false
            composeRule.waitForIdle()
            assertTrue("a player outlived the feed", built.all { it.isReleased })
            return built
        }

        val few = browse(4).size
        val many = browse(40).size
        assertEquals("players grew with the number of videos", few, many)
        assertTrue("$many players for a pool of $VIDEO_PREVIEW_POOL_SIZE", many <= VIDEO_PREVIEW_POOL_SIZE)
    }

    @Test
    fun `a video that couldn't be opened early is opened again on its turn`() {
        val players = VideoPreviewPlayers(context, offline)
        try {
            players.preload(video(0), video(1))
            waitFor("the next video is opened early") { opened.isNotEmpty() }
            assertEquals(listOf(video(1).localConfiguration!!.uri), opened.distinct())
            // The failure is handed back a moment after the open.
            repeat(20) {
                Thread.sleep(5)
                ShadowSystemClock.advanceBy(Duration.ofMillis(50))
                shadowOf(Looper.getMainLooper()).idle()
            }
            val early = opened.size

            var player: ExoPlayer? = null
            players.pool.executeForAll { player = this }
            assertEquals("nothing is built until a video plays", null, player)
            composeRule.setContent { player = rememberVideoPreviewPlayer(players, video(1)) }
            waitFor("the video is opened again") { opened.size > early }
            assertFalse(checkNotNull(player).isReleased)
        } finally {
            players.release()
        }
    }

    private val rain = savedVideo("px_9", "Rain", "https://videos.pexels.com/video-files/9/9-hd.mp4")
    private val ocean = savedVideo("px_10", "Ocean", "https://videos.pexels.com/video-files/10/10-hd.mp4")

    private fun savedVideo(id: String, title: String, url: String): FavoriteEntity = checkNotNull(
        VideoWallpaperItem(
            id = id,
            title = title,
            thumbnailUrl = "",
            source = "Pexels",
            contentSource = ContentSource.PEXELS,
            sourcePageUrl = "https://www.pexels.com/video/${id.removePrefix("px_")}/",
        ).toVideoFavoriteEntity(url),
    )

    private fun showSaved(
        streams: Map<String, String>,
        failed: Set<String> = emptySet(),
        source: DataSource.Factory = offline,
    ) {
        val viewModel = mockk<VideoWallpapersViewModel>(relaxed = true) {
            every { state } returns MutableStateFlow(VideoWallpapersState())
            every { resolvedIds } returns MutableStateFlow(streams.keys)
            every { streamFailedIds } returns MutableStateFlow(failed)
            every { favoriteVideoIds } returns MutableStateFlow(setOf(rain.id, ocean.id))
            every { videoWallpaperPresentation } returns MutableStateFlow(WALLPAPER_PRESENTATION_FILL)
            every { videoFitCanvasMode } returns MutableStateFlow(FitCanvasMode.AMOLED_BLACK.preferenceValue)
            every { videoFitCanvasColor } returns MutableStateFlow(DEFAULT_FIT_CANVAS_COLOR)
            every { communityReportsEnabled } returns MutableStateFlow(false)
            every { getStreamUrl(any()) } answers { streams[firstArg()] }
            every { previewDataSourceFactory() } returns source
        }
        composeRule.setContent {
            FreeVibeTheme(darkTheme = true) {
                SavedVideoPreview(
                    favorites = listOf(rain, ocean),
                    startId = rain.id,
                    onCrop = { _, _ -> },
                    onDismiss = {},
                    viewModel = viewModel,
                )
            }
        }
    }

    private val unavailable get() = context.getString(R.string.video_wp_preview_unavailable)
    private val pause get() = context.getString(PlayerR.string.playpause_button_pause)
    private val play get() = context.getString(PlayerR.string.playpause_button_play)

    @Test
    fun `the next video is opened while the first is on screen, and a failed one says so`() {
        showSaved(mapOf(rain.id to rain.fullUrl, ocean.id to ocean.fullUrl))

        waitFor("the next video is opened early") { Uri.parse(ocean.fullUrl) in opened }
        composeRule.onNodeWithText("Rain").assertIsDisplayed()
        composeRule.onNodeWithText("Ocean").assertIsNotDisplayed()
        waitFor("the playback error shows") {
            composeRule.onAllNodesWithText(unavailable).fetchSemanticsNodes().size == 1
        }
        assertTrue("the first video was tried", Uri.parse(rain.fullUrl) in opened)
        composeRule.onNodeWithContentDescription(pause).assertDoesNotExist()
    }

    @Test
    fun `a full screen preview can be paused and played again`() {
        showSaved(mapOf(rain.id to rain.fullUrl), source = stalled)

        composeRule.onNodeWithContentDescription(pause).assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription(play).assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription(pause).assertIsDisplayed()
    }

    @Test
    fun `a video with no stream says its preview is unavailable without a player`() {
        showSaved(streams = emptyMap(), failed = setOf(rain.id))

        composeRule.onNodeWithText(unavailable).assertExists()
        assertTrue("nothing to open", opened.isEmpty())
    }
}
