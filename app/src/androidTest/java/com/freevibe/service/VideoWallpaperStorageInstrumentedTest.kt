package com.freevibe.service

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import com.freevibe.R
import com.freevibe.data.local.FreeVibeDatabase
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Applies fragmented MP4s whose headers give no length, the shape some hosts serve. Both fixtures are
 * ffmpeg's `testsrc2` pattern at 180x320 and 30 fps with `empty_moov` and no index at the end, one
 * 3 seconds long and one half a second.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class VideoWallpaperStorageInstrumentedTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private val prefs get() = context.getSharedPreferences(VIDEO_WALLPAPER_PREFS_NAME, Context.MODE_PRIVATE)
    private val originals get() = File(context.filesDir, VideoWallpaperStorage.MEDIA_ORIGINAL_DIRECTORY)

    private lateinit var database: FreeVibeDatabase
    private lateinit var storage: VideoWallpaperStorage
    private lateinit var selectionBefore: Map<String, *>
    private lateinit var originalsBefore: Set<String>
    private val clips = mutableListOf<File>()

    @Before
    fun setUp() {
        selectionBefore = prefs.all.toMap()
        originalsBefore = originals.list().orEmpty().toSet()
        prefs.edit().clear().commit()
        database = Room.inMemoryDatabaseBuilder(context, FreeVibeDatabase::class.java).build()
        storage = VideoWallpaperStorage(
            context,
            VideoFitCanvasComposer(context),
            MediaCopyStore(context, database.downloadDao()),
        )
    }

    @After
    fun putTheSelectionBack() {
        database.close()
        clips.forEach(File::delete)
        originals.listFiles().orEmpty().filter { it.name !in originalsBefore }.forEach(File::delete)
        prefs.edit().clear().apply {
            selectionBefore.forEach { (key, value) ->
                when (value) {
                    is String -> putString(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                }
            }
        }.commit()
    }

    private fun clip(asset: String): File = File(context.cacheDir, "storage-test-$asset").also { file ->
        clips += file
        instrumentation.context.assets.open(asset).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
    }

    @Test
    fun aFragmentedMp4WithNoLengthIsMeasuredAndApplied() = runBlocking {
        val prepared = storage.prepareFromUri(Uri.fromFile(clip("fragmented_no_duration.mp4"))).getOrThrow()

        assertEquals(prepared.absolutePath, prefs.getString("video_path", null))
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(prepared.absolutePath)
            assertTrue("the wallpaper engine needs a frame to show", retriever.getFrameAtTime(0L) != null)
        } finally {
            retriever.release()
        }
    }

    @Test
    fun aShortFragmentedMp4IsTurnedAwayEvenThoughItGivesNoLength() = runBlocking {
        val prepared = storage.prepareFromUri(Uri.fromFile(clip("fragmented_no_duration_short.mp4")))

        assertEquals("Selected video is too short", prepared.exceptionOrNull()?.message)
        assertEquals("the current wallpaper stays", null, prefs.getString("video_path", null))
    }
}
