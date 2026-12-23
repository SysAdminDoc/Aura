package com.freevibe.service

import android.app.Application
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Gainmap
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.model.FitCanvasMode
import com.freevibe.data.model.FitCanvasStyle
import com.freevibe.data.model.WallpaperTarget
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Date

/**
 * An Ultra HDR wallpaper stays Ultra HDR through each transform. Robolectric can hold a gainmap but
 * not read one out of a JPEG, so the pictures here are made in memory. WallpaperGainmapInstrumentedTest
 * starts from a real file.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35])
class WallpaperGainmapTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var applier: WallpaperApplier

    @Before
    fun setUp() {
        applier = WallpaperApplier(context, OkHttpClient(), mockk(relaxed = true))
        overlayPrefs().edit().clear().commit()
    }

    @Test
    fun `night and darken keep the gainmap as it is`() {
        val source = ultraHdr(gain = 200)
        assertTrue(source.isUltraHdr())

        for (result in listOf(applier.applyNightVariant(source), applier.applyDarken(source, 40))) {
            assertNotSame(source, result)
            assertTrue(result.isUltraHdr())
            assertSame(source.gainmap!!.gainmapContents, result.gainmap!!.gainmapContents)
        }
    }

    @Test
    fun `an ordinary picture gets no gainmap from any of them`() {
        overlayPrefs().edit().putBoolean(WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF, true).commit()
        val source = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)

        assertFalse(applier.applyNightVariant(source).isUltraHdr())
        assertFalse(applier.applyDarken(source, 40).isUltraHdr())
        assertFalse(bitmapWithWallpaperClockOverlay(context, source).isUltraHdr())
        assertFalse(FitCanvasRenderer.render(source, 400, 400, FitCanvasStyle()).bitmap.isUltraHdr())
    }

    @Test
    fun `the clock keeps the gainmap but isn't lit up by it`() {
        overlayPrefs().edit()
            .putBoolean(WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF, true)
            .putString(WALLPAPER_CLOCK_OVERLAY_POSITION_PREF, WallpaperClockOverlayPosition.TOP_LEFT.preferenceValue)
            .commit()
        val source = ultraHdr(gain = 200)

        val result = bitmapWithWallpaperClockOverlay(context, source, Date(1_725_000_000_000L))

        val before = source.gainmap!!.gainmapContents
        val after = result.gainmap!!.gainmapContents
        // The clock's panel is 72% black, so what's under it loses at least that much.
        val covered = (0 until after.height).sumOf { y -> (0 until after.width).count { x -> after.gainAt(x, y) <= 60 } }
        assertTrue("$covered gains cleared", covered > 100)
        assertEquals("away from the clock", 200, after.gainAt(after.width - 1, after.height - 1))
        assertEquals("the source keeps its own", 200, before.gainAt(20, 20))
        assertEquals(source.gainmap!!.displayRatioForFullHdr, result.gainmap!!.displayRatioForFullHdr, 0f)
        assertEquals(source.gainmap!!.ratioMax.toList(), result.gainmap!!.ratioMax.toList())
    }

    @Test
    fun `a Fit canvas puts the gainmap where the picture is and leaves the rest alone`() {
        // Twice as wide as tall, on a square canvas: the middle half is picture.
        val source = ultraHdr(gain = 200, width = 400, height = 200)

        val result = FitCanvasRenderer.render(source, 400, 400, FitCanvasStyle(FitCanvasMode.AMOLED_BLACK)).bitmap

        val gains = result.gainmap!!.gainmapContents
        assertEquals(gains.width, gains.height)
        assertEquals(0, gains.gainAt(gains.width / 2, 2))
        assertEquals(200, gains.gainAt(gains.width / 2, gains.height / 2))
        assertEquals(0, gains.gainAt(gains.width / 2, gains.height - 3))
    }

    @Test
    fun `a wallpaper locked to the screen brings along the part of the gainmap it shows`() {
        // 90 of these 400 columns fit the screen, 155 to 245. Only the picture's right half is bright.
        val source = ultraHdr(gain = 0, width = 400, height = 200)
        val gains = source.gainmap!!.gainmapContents
        for (x in 100 until 200) for (y in 0 until 100) gains.setPixel(x, y, Color.argb(200, 0, 0, 0))

        val sized = screenSizedWallpaper(source, 90, 200)

        val kept = sized.gainmap!!.gainmapContents
        assertEquals(45 to 100, kept.width to kept.height)
        assertEquals("left of the middle", 0, kept.gainAt(5, 50))
        assertEquals("right of the middle", 200, kept.gainAt(40, 50))
        assertEquals(source.gainmap!!.displayRatioForFullHdr, sized.gainmap!!.displayRatioForFullHdr, 0f)
    }

    @Test
    fun `a gainmap that can also darken is filled with the level that changes nothing`() {
        // Gains from a half to four times: no change sits a third of the way up in each of three channels.
        val source = ultraHdr(gain = 255, width = 400, height = 200, config = Bitmap.Config.ARGB_8888) {
            setRatioMin(0.5f, 0.5f, 0.5f)
            setRatioMax(4f, 4f, 4f)
        }
        val result = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)

        result.placeGainmapOf(source, RectF(0f, 100f, 400f, 300f))

        val gains = result.gainmap!!.gainmapContents
        assertEquals(Color.rgb(85, 85, 85), gains.getPixel(gains.width / 2, 2))
        assertEquals(Color.WHITE, gains.getPixel(gains.width / 2, gains.height / 2))
        assertEquals(listOf(0.5f, 0.5f, 0.5f), result.gainmap!!.ratioMin.toList())
    }

    @Test
    fun `an Ultra HDR bitmap is handed over encoded and an ordinary one as it is`() = runBlocking {
        val manager = shadowOf(WallpaperManager.getInstance(context))
        val plain = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        applier.applyFromBitmap(plain, WallpaperTarget.HOME).getOrThrow()
        assertSame(plain, manager.getBitmap(WallpaperManager.FLAG_SYSTEM))

        val hdr = ultraHdr(gain = 200)
        applier.applyFromBitmap(hdr, WallpaperTarget.HOME).getOrThrow()

        val applied = manager.getBitmap(WallpaperManager.FLAG_SYSTEM)!!
        assertNotSame("setBitmap would save a PNG, which drops the gainmap", hdr, applied)
        assertEquals(WIDTH, applied.width)
    }

    private fun overlayPrefs() = context.getSharedPreferences(WALLPAPER_CLOCK_OVERLAY_PREFS_NAME, Context.MODE_PRIVATE)

    private fun Bitmap.gainAt(x: Int, y: Int): Int = Color.alpha(getPixel(x, y))

    private fun ultraHdr(
        gain: Int,
        width: Int = WIDTH,
        height: Int = HEIGHT,
        config: Bitmap.Config = Bitmap.Config.ALPHA_8,
        settings: Gainmap.() -> Unit = { setRatioMax(4f, 4f, 4f) },
    ): Bitmap {
        val contents = Bitmap.createBitmap(width / 2, height / 2, config)
        contents.eraseColor(if (config == Bitmap.Config.ALPHA_8) Color.argb(gain, 0, 0, 0) else Color.rgb(gain, gain, gain))
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.GRAY)
            gainmap = Gainmap(contents).apply {
                // Android starts these at 1, Robolectric at 0.
                setRatioMin(1f, 1f, 1f)
                setGamma(1f, 1f, 1f)
                displayRatioForFullHdr = 4f
                settings()
            }
        }
    }

    private companion object {
        const val WIDTH = 480
        const val HEIGHT = 800
    }
}
