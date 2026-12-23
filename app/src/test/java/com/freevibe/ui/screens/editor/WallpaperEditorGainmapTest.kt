package com.freevibe.ui.screens.editor

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Gainmap
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import com.freevibe.service.DepthPortraitComposer
import com.freevibe.service.DepthPortraitResult
import com.freevibe.service.isUltraHdr
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the editor does with an Ultra HDR picture's gainmap, and what it says when it can't keep it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35])
class WallpaperEditorGainmapTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val composer = mockk<DepthPortraitComposer>()
    private lateinit var viewModel: WallpaperEditorViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = WallpaperEditorViewModel(
            context = context,
            wallpaperApplier = mockk(relaxed = true),
            depthPortraitComposer = composer,
            okHttpClient = mockk(relaxed = true),
            applyCoordinator = mockk(relaxed = true),
        )
    }

    @After
    fun tearDown() {
        runBlocking { viewModel.viewModelScope.coroutineContext[Job]!!.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    @Test
    fun `filters keep it`() = runBlocking {
        val source = ultraHdr()
        viewModel.setSourceBitmap(source)

        viewModel.applyPreset(
            brightness = 10f, contrast = 1.1f, saturation = 1.2f, blur = 0f,
            vignette = 0.5f, grain = 0.4f, amoledCrush = 0.3f, warmth = 5f,
        )

        val edited = withTimeout(20_000) {
            viewModel.state.first { !it.isProcessing && it.editedBitmap !== source }.editedBitmap!!
        }
        assertTrue(edited.isUltraHdr())
    }

    @Test
    fun `lettering keeps it and isn't lit up by it`() {
        val source = ultraHdr()
        val text = WallpaperOverlayLayer(id = 1, type = WallpaperOverlayType.TEXT, text = "MMMM", color = Color.WHITE)

        val result = renderWallpaperOverlays(source, listOf(text), "Aura")

        val gains = result.gainmap!!.gainmapContents
        val middle = (0 until gains.width).minOf { Color.alpha(gains.getPixel(it, gains.height / 2)) }
        assertTrue("lowest gain across the text is $middle", middle < 40)
        assertEquals(200, Color.alpha(gains.getPixel(gains.width / 2, 2)))
        assertEquals(200, Color.alpha(source.gainmap!!.gainmapContents.getPixel(gains.width / 2, gains.height / 2)))
    }

    @Test
    fun `a depth portrait says it will be applied in SDR`() {
        coEvery { composer.compose(any(), any()) } answers {
            DepthPortraitResult(Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888), segmentationApplied = true)
        }
        viewModel.setSourceBitmap(ultraHdr())

        viewModel.composeDepthPortrait()

        assertFalse(viewModel.state.value.editedBitmap!!.isUltraHdr())
        assertEquals(context.getString(R.string.editor_wallpaper_depth_sdr_notice), viewModel.state.value.notice)
    }

    @Test
    fun `a depth portrait of an ordinary picture says nothing about HDR`() {
        coEvery { composer.compose(any(), any()) } answers {
            DepthPortraitResult(Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888), segmentationApplied = true)
        }
        viewModel.setSourceBitmap(Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888))

        viewModel.composeDepthPortrait()

        assertNull(viewModel.state.value.notice)
    }

    private fun ultraHdr(): Bitmap {
        val gains = Bitmap.createBitmap(WIDTH / 2, HEIGHT / 2, Bitmap.Config.ALPHA_8)
        gains.eraseColor(Color.argb(200, 0, 0, 0))
        return Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.GRAY)
            gainmap = Gainmap(gains).apply {
                // Android starts the first two at 1, Robolectric at 0.
                setRatioMin(1f, 1f, 1f)
                setGamma(1f, 1f, 1f)
                setRatioMax(4f, 4f, 4f)
            }
        }
    }

    private companion object {
        const val WIDTH = 240
        const val HEIGHT = 400
    }
}
