package com.freevibe.service

import android.app.Application
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Sound
import com.freevibe.data.model.stableKey
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What a preview does when its server stops answering partway. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AudioPlaybackManagerTest {

    private val controller = mockk<MediaController>(relaxed = true)
    private val manager = AudioPlaybackManager(RuntimeEnvironment.getApplication())
    private val refusals = mutableListOf<Long>()
    private val sound = Sound(
        id = "yt_focus12345",
        source = ContentSource.YOUTUBE,
        name = "Focus Loop",
        previewUrl = "https://rr1.example.test/videoplayback",
        downloadUrl = "",
    )

    @Before
    fun setUp() {
        every { controller.isConnected } returns true
        every { controller.currentPosition } returns 42_000L
        AudioPlaybackManager::class.java.getDeclaredField("controller")
            .apply { isAccessible = true }
            .set(manager, controller)
    }

    private fun play(startAtMs: Long = 0L) =
        manager.play(sound, sound.previewUrl, startAtMs = startAtMs, onLinkRefused = { refusals += it })

    private fun fail(code: Int) {
        val error = PlaybackException("stopped", null, code)
        every { controller.playerError } returns error
        val listener = AudioPlaybackManager::class.java.getDeclaredField("playerListener")
            .apply { isAccessible = true }
            .get(manager) as Player.Listener
        listener.onPlayerError(error)
    }

    @Test
    fun `a refused link hands over how far it played and keeps the sound current`() {
        play()

        fail(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

        assertEquals(listOf(42_000L), refusals)
        assertEquals(sound.stableKey(), manager.currentSoundId.value)
        assertFalse(manager.isPlaying.value)

        fail(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        assertEquals("one link is one refusal", listOf(42_000L), refusals)
        assertNull(manager.currentSoundId.value)
    }

    @Test
    fun `any other failure just ends the preview`() {
        play()

        fail(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

        assertEquals(emptyList<Long>(), refusals)
        assertNull(manager.currentSoundId.value)
    }

    @Test
    fun `a stopped preview doesn't come back`() {
        play()
        manager.stop()

        fail(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

        assertEquals(emptyList<Long>(), refusals)
        assertNull(manager.currentSoundId.value)
    }

    @Test
    fun `playback starts where it's told to`() {
        play(startAtMs = 42_000L)

        verify(exactly = 1) { controller.setMediaItem(any<MediaItem>(), 42_000L) }
    }
}
