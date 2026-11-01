package com.freevibe.ui.screens.videowallpapers

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VideoCropInputTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `a Reddit playlist goes through the segment fetch and never a plain copy`() = runTest {
        // The host doesn't resolve, so a plain copy of this URL could only fail.
        val url = "https://reddit-playlist.invalid/abc/HLSPlaylist.m3u8?f=sd"

        val input = stageCropInput(context, url) { it.writeText("segments") }

        assertEquals("segments", input?.readText())
    }

    @Test
    fun `a playlist that can't be fetched stops the crop`() = runTest {
        val failure = runCatching {
            stageCropInput(context, "https://reddit-playlist.invalid/abc/HLSPlaylist.m3u8") {
                throw java.io.IOException("no segments")
            }
        }.exceptionOrNull()

        assertEquals("no segments", failure?.message)
    }

    @Test
    fun `a local video is read where it sits`() = runTest {
        val clip = File(context.cacheDir, "clip.mp4").apply { writeText("video") }

        val input = stageCropInput(context, clip.path) { error("a local file isn't a playlist") }

        assertEquals(clip, input)
        assertTrue(clip.delete())
    }

    @Test
    fun `a local video that went away is skipped`() = runTest {
        assertNull(stageCropInput(context, File(context.cacheDir, "gone.mp4").path))
    }
}
