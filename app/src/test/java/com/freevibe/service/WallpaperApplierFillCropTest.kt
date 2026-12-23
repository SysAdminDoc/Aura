package com.freevibe.service

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.net.Uri
import android.view.Display
import android.view.Surface
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.DownloadDao
import com.freevibe.data.model.FitCanvasStyle
import com.freevibe.data.model.WallpaperTarget
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
import org.robolectric.RuntimeEnvironment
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

    /** Pictures the test client answers for, by file name, at [SERVED_HOST]. */
    private val served = mutableMapOf<String, File>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        lockPosition(false)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val file = served[chain.request().url.pathSegments.last()]
            val response = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            if (file == null) {
                response.code(404).message("Not Found").body("".toResponseBody()).build()
            } else {
                response.code(200).message("OK").body(file.readBytes().toResponseBody("image/png".toMediaType())).build()
            }
        }.build()
        applier = WallpaperApplier(context, client, MediaCopyStore(context, mockk<DownloadDao>(relaxed = true)))
    }

    @Test
    fun `the screen is measured whole`() {
        assertEquals(1080 to 2400, applier.getScreenDimensions())
    }

    @Test
    fun `a phone held sideways is measured upright`() {
        RuntimeEnvironment.setQualifiers("+land")
        val display = ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        for (side in listOf(Surface.ROTATION_90, Surface.ROTATION_270)) {
            shadowOf(display).setRotation(side)
            assertEquals(1080 to 2400, applier.getScreenDimensions())
        }

        // A tablet that's landscape the way it was made.
        shadowOf(display).setRotation(Surface.ROTATION_0)
        assertEquals(2400 to 1080, applier.getScreenDimensions())
    }

    @Test
    fun `a desktop wallpaper is applied as its centered screen-shaped part`() = runBlocking<Unit> {
        val picture = picture("desktop.png", 3838, 2160, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.locator(), WallpaperTarget.BOTH).getOrThrow()

        val crop = assertCenteredScreenCrop(WallpaperManager.FLAG_SYSTEM, 3838, 2160)
        assertEquals(2160, crop.height())
        assertEquals(crop, wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `a picture taller than the screen keeps its full width and loses top and bottom evenly`() = runBlocking<Unit> {
        val picture = picture("tall.jpg", 1080, 3000, Bitmap.CompressFormat.JPEG)

        applier.applyByLocator(picture.locator(), WallpaperTarget.HOME).getOrThrow()

        val crop = assertCenteredScreenCrop(WallpaperManager.FLAG_SYSTEM, 1080, 3000)
        assertEquals(1080, crop.width())
    }

    @Test
    fun `a picture already in the screen's shape is kept whole`() = runBlocking<Unit> {
        val picture = picture("phone.webp", 1440, 3200, Bitmap.CompressFormat.WEBP_LOSSLESS)

        applier.applyByLocator(picture.locator(), WallpaperTarget.LOCK).getOrThrow()

        assertEquals(Rect(0, 0, 1440, 3200), wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_LOCK))
    }

    @Test
    fun `a darkened wallpaper gets the same centered crop`() = runBlocking<Unit> {
        val picture = picture("desktop.png", 1920, 1080, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.servedLocator(), WallpaperTarget.HOME, darkenPercent = 30).getOrThrow()

        assertCenteredScreenCrop(WallpaperManager.FLAG_SYSTEM, 1920, 1080)
    }

    @Test
    fun `a Fit canvas is left as the screen-sized picture it already is`() = runBlocking<Unit> {
        val picture = picture("desktop.png", 1920, 1080, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.servedLocator(), WallpaperTarget.HOME, fitCanvasStyle = FitCanvasStyle()).getOrThrow()

        assertNull(wallpaperManager.getVisibleCropHint(WallpaperManager.FLAG_SYSTEM))
        assertEquals(1080, wallpaperManager.getBitmap(WallpaperManager.FLAG_SYSTEM)?.width)
        assertEquals(2400, wallpaperManager.getBitmap(WallpaperManager.FLAG_SYSTEM)?.height)
    }

    private fun lockPosition(locked: Boolean) = ApplicationProvider.getApplicationContext<android.content.Context>()
        .getSharedPreferences(WALLPAPER_POSITION_PREFS_NAME, android.content.Context.MODE_PRIVATE)
        .edit().putBoolean(WALLPAPER_POSITION_LOCK_PREF, locked).commit()

    /** The whole picture handed over is the screen, so a launcher has nothing past its edges to slide to. */
    private fun assertNothingToSlideTo(which: Int): Bitmap {
        val applied = wallpaperManager.getBitmap(which)
        assertNotNull("nothing was applied", applied)
        applied!!
        assertEquals(1080 to 2400, applied.width to applied.height)
        val crop = wallpaperManager.getVisibleCropHint(which)
        assertTrue("$crop cuts into the screen", crop == null || crop == Rect(0, 0, 1080, 2400))
        return applied
    }

    @Test
    fun `a locked wallpaper is cut to the screen itself`() = runBlocking<Unit> {
        lockPosition(true)
        val picture = picture("desktop.png", 1920, 1080, Bitmap.CompressFormat.PNG)

        applier.applyByLocator(picture.servedLocator(), WallpaperTarget.HOME).getOrThrow()

        assertNothingToSlideTo(WallpaperManager.FLAG_SYSTEM)
    }

    @Test
    fun `a locked edit is cut to the screen around its middle`() = runBlocking<Unit> {
        lockPosition(true)
        // The left and right thirds are red, the middle one green.
        val edited = Bitmap.createBitmap(3000, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            android.graphics.Canvas(this).drawRect(1000f, 0f, 2000f, 1000f, android.graphics.Paint().apply { color = Color.GREEN })
        }

        applier.applyFromBitmap(edited, WallpaperTarget.LOCK).getOrThrow()
        assertNothingToSlideTo(WallpaperManager.FLAG_LOCK)

        // The applier recycles what it handed over, so the pixels are read from the same cut made here.
        val cut = screenSizedWallpaper(edited, 1080, 2400)
        for (x in listOf(5, 540, 1075)) assertEquals("at $x", Color.GREEN, cut.getPixel(x, 1200))
    }

    @Test
    fun `a locked wallpaper keeps to the part that was asked for`() {
        val source = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
            android.graphics.Canvas(this).drawRect(200f, 0f, 400f, 200f, android.graphics.Paint().apply { color = Color.BLUE })
        }

        val sized = screenSizedWallpaper(source, 90, 200, within = Rect(200, 0, 400, 200))

        assertEquals(90 to 200, sized.width to sized.height)
        for (x in listOf(0, 45, 89)) assertEquals("at $x", Color.BLUE, sized.getPixel(x, 100))
    }

    @Test
    fun `an edit is applied whole while the position isn't locked`() = runBlocking<Unit> {
        applier.applyFromBitmap(Bitmap.createBitmap(3000, 1000, Bitmap.Config.ARGB_8888), WallpaperTarget.HOME).getOrThrow()

        assertEquals(3000, wallpaperManager.getBitmap(WallpaperManager.FLAG_SYSTEM)?.width)
    }

    @Test
    fun `a picture whose header can't be read is applied as before, with no crop of ours`() = runBlocking<Unit> {
        val notAPicture = File(folder.root, "odd.bin").apply { writeBytes(ByteArray(2048) { 7 }) }

        applier.applyByLocator(notAPicture.locator(), WallpaperTarget.HOME)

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

    /** The applier takes locators, not host paths: a `file:` address loads the same on any machine. */
    private fun File.locator(): String = Uri.fromFile(this).toString()

    /**
     * A darkened or Fit picture is decoded to a bitmap first. Robolectric's native ImageDecoder
     * refuses a File source ("Only supported on Android"), so those cases fetch the picture over
     * HTTP, which decodes from bytes in memory.
     */
    private fun File.servedLocator(): String {
        served[name] = this
        return "https://$SERVED_HOST/$name"
    }

    private companion object {
        const val SERVED_HOST = "wallpapers.test"
    }

    private fun picture(name: String, width: Int, height: Int, format: Bitmap.CompressFormat): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 90, 160)) }
        return File(folder.root, name).apply {
            outputStream().use { bitmap.compress(format, 90, it) }
            bitmap.recycle()
        }
    }
}
