package com.freevibe.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Gainmap
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.freevibe.data.local.FreeVibeDatabase
import com.freevibe.data.model.FitCanvasStyle
import com.freevibe.ui.screens.editor.WallpaperOverlayLayer
import com.freevibe.ui.screens.editor.WallpaperOverlayType
import com.freevibe.ui.screens.editor.renderWallpaperOverlays
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Takes a real Ultra HDR JPEG through decoding, each transform and the JPEG handed to Android, and
 * looks for the gainmap at every step. It doesn't change the phone's wallpaper.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 34)
class WallpaperGainmapInstrumentedTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val overlay = context.getSharedPreferences(WALLPAPER_CLOCK_OVERLAY_PREFS_NAME, Context.MODE_PRIVATE)
    private val overlayWasOn = overlay.getBoolean(WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF, false)
    private lateinit var database: FreeVibeDatabase
    private lateinit var applier: WallpaperApplier
    private lateinit var picture: File

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, FreeVibeDatabase::class.java).build()
        applier = WallpaperApplier(context, OkHttpClient(), MediaCopyStore(context, database.downloadDao()))
        val gains = Bitmap.createBitmap(270, 600, Bitmap.Config.ALPHA_8).apply { eraseColor(Color.argb(200, 0, 0, 0)) }
        val source = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(90, 120, 200))
            gainmap = Gainmap(gains).apply {
                setRatioMax(4f, 4f, 4f)
                displayRatioForFullHdr = 4f
            }
        }
        picture = File.createTempFile("ultra_hdr", ".jpg", context.cacheDir)
        picture.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
    }

    @After
    fun tearDown() {
        overlay.edit().putBoolean(WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF, overlayWasOn).commit()
        picture.delete()
        database.close()
    }

    @Test
    fun everyTransformKeepsTheGainmap() {
        overlay.edit().putBoolean(WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF, true).commit()
        val source = decode(maxLongEdge = 2400)
        assertTrue("decoded", source.isUltraHdr())
        val text = WallpaperOverlayLayer(id = 1, type = WallpaperOverlayType.TEXT, text = "Aura", color = Color.WHITE)

        val results = mapOf(
            "decoded smaller" to decode(maxLongEdge = 1200),
            "night" to applier.applyNightVariant(source),
            "darken" to applier.applyDarken(source, 40),
            "clock" to bitmapWithWallpaperClockOverlay(context, source),
            "fit canvas" to FitCanvasRenderer.render(source, 1080, 1080, FitCanvasStyle()).bitmap,
            "text" to renderWallpaperOverlays(source, listOf(text), "Aura"),
            "crop" to Bitmap.createBitmap(source, 0, 300, 1080, 1200),
            "position lock" to screenSizedWallpaper(source, 1080, 1920),
            "editor blur" to Bitmap.createScaledBitmap(source, 540, 1200, true),
        )

        for ((name, result) in results) {
            assertTrue(name, result.isUltraHdr())
            val encoded = File.createTempFile("ultra_hdr_result", ".jpg", context.cacheDir)
            try {
                encoded.outputStream().use { assertTrue(result.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
                assertTrue("$name, encoded", readMediaTechnicalMetadata(encoded).isHdr)
            } finally {
                encoded.delete()
            }
        }
    }

    @Test
    fun aPngOfItHasNone() {
        // The reason an Ultra HDR bitmap never goes through WallpaperManager.setBitmap.
        val encoded = File.createTempFile("ultra_hdr_result", ".png", context.cacheDir)
        try {
            encoded.outputStream().use { decode(maxLongEdge = 2400).compress(Bitmap.CompressFormat.PNG, 90, it) }
            assertFalse(readMediaTechnicalMetadata(encoded).isHdr)
        } finally {
            encoded.delete()
        }
    }

    private fun decode(maxLongEdge: Int): Bitmap =
        decodeImageFileForFlow(picture, MediaIngestionImageFlow.LOCAL_APPLY, maxLongEdge = maxLongEdge)
}
