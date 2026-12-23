package com.freevibe.service

import android.app.Application
import android.content.Context
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import com.freevibe.R
import com.freevibe.util.displayMessage
import io.mockk.coEvery
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

/** A clip whose container gives no length, which is how a fragmented MP4 reads. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VideoWallpaperUnknownDurationTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val storage = VideoWallpaperStorage(
        RuntimeEnvironment.getApplication(),
        mockk(),
        mockk(relaxed = true) { coEvery { findOriginal(any(), any()) } returns (null to "") },
    )

    private fun writeClip(file: File, durationMs: Long? = null) {
        file.writeBytes(ByteArray(2_048))
        val source = DataSource.toDataSource(file.absolutePath)
        mapOf(
            MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO to "yes",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH to "180",
            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT to "320",
            MediaMetadataRetriever.METADATA_KEY_DURATION to durationMs?.toString(),
        ).forEach { (key, value) ->
            if (value != null) ShadowMediaMetadataRetriever.addMetadata(source, key, value)
        }
        ShadowMediaExtractor.addTrack(source, MediaFormat.createVideoFormat("video/avc", 180, 320), ByteArray(16))
    }

    @Test
    fun `a clip whose length can't be read is turned away with a reason`() = runTest {
        val saved = storage.prepareDownloadedVideo(contentId = "no-length") { writeClip(it) }

        assertTrue(saved.isFailure)
        assertEquals(
            context.getString(R.string.video_wp_err_unknown_length),
            saved.exceptionOrNull()?.displayMessage(context),
        )
        assertEquals(
            "nothing is left behind",
            emptyList<String>(),
            File(context.filesDir, VideoWallpaperStorage.MEDIA_ORIGINAL_DIRECTORY).list().orEmpty().toList(),
        )
    }

    @Test
    fun `a clip that gives its length is saved as before`() = runTest {
        val saved = storage.prepareDownloadedVideo(contentId = "with-length") { writeClip(it, durationMs = 5_000L) }

        assertTrue("${saved.exceptionOrNull()}", saved.isSuccess)
    }
}
