package com.freevibe.service

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.DownloadDao
import com.freevibe.data.model.FitCanvasStyle
import com.freevibe.data.model.WallpaperTarget
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * An applied wallpaper shows what the preview's Fill showed: the centered part of the picture in
 * the screen's shape. The screen here is 1080 x 2400.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
class WallpaperApplierFillCropTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var applier: WallpaperApplier
    private val wallpaperManager get() = shadowOf(WallpaperManager.getInstance(ApplicationProvider.getApplicationContext()))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        applier = WallpaperApplier(context, OkHttpClient(), MediaCopyStore(context, mockk<DownloadDao>(relaxed = true)))
    }

    @Test
    fun `the screen is measured whole`() {
        assertEquals(1080 to 2400, applier.getScreenDimensions())
    }

    @Test
    fun `a desktop wallpaper is applied as its centered screen-shaped part`() = runBlocking<Unit> {
        val picture = picture("desktop.png", 3838, 2160, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.absolutePath, WallpaperTarget.BOTH).getOrThrow()

        val crop = assertCenteredScreenCrop(WallpaperManager.FLAG_SYSTEM, 3838, 2160)
        assertEquals(2160, crop.height())
        assertEquals(crop, wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `a picture taller than the screen keeps its full width and loses top and bottom evenly`() = runBlocking<Unit> {
        val picture = picture("tall.jpg", 1080, 3000, Bitmap.CompressFormat.JPEG)

        applier.applyByLocator(picture.absolutePath, WallpaperTarget.HOME).getOrThrow()

        val crop = assertCenteredScreenCrop(WallpaperManager.FLAG_SYSTEM, 1080, 3000)
        assertEquals(1080, crop.width())
    }

    @Test
    fun `a picture already in the screen's shape is kept whole`() = runBlocking<Unit> {
        val picture = picture("phone.webp", 1440, 3200, Bitmap.CompressFormat.WEBP_LOSSLESS)

        applier.applyByLocator(picture.absolutePath, WallpaperTarget.LOCK).getOrThrow()

        assertEquals(Rect(0, 0, 1440, 3200), wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `a darkened wallpaper gets the same centered crop`() = runBlocking<Unit> {
        val picture = picture("desktop.png", 1920, 1080, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.absolutePath, WallpaperTarget.HOME, darkenPercent = 30).getOrThrow()

        assertCenteredScreenCrop(WallpaperManager.FLAG_SYSTEM, 1920, 1080)
    }

    @Test
    fun `a Fit canvas is left as the screen-sized picture it already is`() = runBlocking<Unit> {
        val picture = picture("desktop.png", 1920, 1080, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.absolutePath, WallpaperTarget.HOME, fitCanvasStyle = FitCanvasStyle()).getOrThrow()

        assertNull(wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
        assertEquals(1080, wallpaperManager.getBitmap(WallpaperManager.FLAG_SYSTEM)?.width)
        assertEquals(2400, wallpaperManager.getBitmap(WallpaperManager.FLAG_SYSTEM)?.height)
    }

    @Test
    fun `a picture whose header can't be read is applied as before, with no crop of ours`() = runBlocking<Unit> {
        val notAPicture = File(folder.root, "odd.bin").apply { writeBytes(ByteArray(2048) { 7 }) }

        applier.applyByLocator(notAPicture.absolutePath, WallpaperTarget.HOME)

        assertNull(wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
    }

    /** Checks the crop has the screen's shape, sits in the picture's middle and stays inside it. */
    private fun assertCenteredScreenCrop(which: Int, pictureWidth: Int, pictureHeight: Int): Rect {
        val crop = wallpaperManager.getVisibleCropHint(which)
        assertNotNull("the system was left to pick its own crop", crop)
        crop!!
        assertTrue("$crop is outside the picture", crop.left >= 0 && crop.top >= 0 && crop.right <= pictureWidth && crop.bottom <= pictureHeight)
        assertTrue("$crop isn't centered across", abs(crop.left - (pictureWidth - crop.right)) <= 1)
        assertTrue("$crop isn't centered down", abs(crop.top - (pictureHeight - crop.bottom)) <= 1)
        val screenShape = 1080.0 / 2400.0
        assertEquals("$crop isn't the screen's shape", screenShape, crop.width().toDouble() / crop.height(), 0.002)
        return crop
    }

    private fun picture(name: String, width: Int, height: Int, format: Bitmap.CompressFormat): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 90, 160)) }
        return File(folder.root, name).apply {
            outputStream().use { bitmap.compress(format, 90, it) }
            bitmap.recycle()
        }
    }
}
