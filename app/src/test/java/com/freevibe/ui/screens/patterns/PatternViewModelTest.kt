package com.freevibe.ui.screens.patterns

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.repository.PatternWallpaperRepository
import com.freevibe.service.PatternPalette
import com.freevibe.service.PatternRecipe
import com.freevibe.service.PatternStyle
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PatternViewModelTest {

    private val style = MutableStateFlow("")
    private val palette = MutableStateFlow("")
    private val picture = mockk<Bitmap>()
    private val patterns = mockk<PatternWallpaperRepository>()
    private val prefs = mockk<PreferencesManager>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { prefs.patternStyle } returns style
        every { prefs.patternPalette } returns palette
        coEvery { prefs.setPatternStyle(any()) } answers { style.value = firstArg() }
        coEvery { prefs.setPatternPalette(any()) } answers { palette.value = firstArg() }
        every { patterns.palettes } returns PatternPalette.entries
        every { patterns.recipe(any(), any(), any()) } answers {
            PatternRecipe(firstArg<PatternStyle?>() ?: PatternStyle.GLOW, PatternPalette.DUSK.colors, thirdArg(), 90, 200)
        }
        every { patterns.draw(any()) } returns picture
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a choice is kept for rotation and redraws the same seed, and Draw another changes it`() = runBlocking {
        val viewModel = PatternViewModel(patterns, prefs, SavedStateHandle())
        val first = viewModel.settled { it.recipe != null }

        viewModel.setStyle(PatternStyle.RINGS)
        val rings = viewModel.settled { it.recipe?.style == PatternStyle.RINGS }
        assertEquals("rings", style.value)
        assertEquals(first.recipe?.seed, rings.recipe?.seed)

        viewModel.drawAnother()
        val another = viewModel.settled { it.recipe?.seed != rings.recipe?.seed }
        assertEquals(PatternStyle.RINGS, another.recipe?.style)

        // Waited for, or the redraw comes back to a Main dispatcher that is already gone.
        viewModel.setStyle(null)
        viewModel.settled { it.recipe?.style == PatternStyle.GLOW }
        assertEquals("", style.value)
    }

    @Test
    fun `the picture on screen comes back after Android closes the app`() = runBlocking {
        val saved = SavedStateHandle()
        val before = PatternViewModel(patterns, prefs, saved).settled { it.recipe != null }

        val after = PatternViewModel(patterns, prefs, saved).settled { it.recipe != null }

        assertEquals(before.recipe, after.recipe)
        assertNotEquals(0L, after.recipe?.seed)
    }

    @Test
    fun `using a picture saves the one on screen and opens it once`() = runBlocking {
        val viewModel = PatternViewModel(patterns, prefs, SavedStateHandle())
        val shown = requireNotNull(viewModel.settled { it.recipe != null }.recipe)
        val wallpaper = Wallpaper(id = shown.id, source = ContentSource.PROCEDURAL, thumbnailUrl = "", fullUrl = "", width = 90, height = 200)
        coEvery { patterns.save(shown, picture) } returns wallpaper

        viewModel.open()

        assertEquals(wallpaper, viewModel.settled { it.opened != null }.opened)
        viewModel.onOpened()
        assertNull(viewModel.state.value.opened)
    }

    @Test
    fun `a picture that can't be drawn or saved says so and leaves the screen usable`() = runBlocking {
        val viewModel = PatternViewModel(patterns, prefs, SavedStateHandle())
        val shown = viewModel.settled { it.recipe != null }
        coEvery { patterns.save(any(), any()) } throws IOException("disk full")

        viewModel.open()
        assertEquals(shown.recipe, viewModel.settled { it.failed }.recipe)
        viewModel.onFailureShown()

        every { patterns.draw(any()) } throws IOException("no memory")
        viewModel.drawAnother()
        assertEquals(shown.recipe, viewModel.settled { it.failed }.recipe)
    }

    private suspend fun PatternViewModel.settled(matches: (PatternState) -> Boolean): PatternState =
        withTimeout(10_000) { state.first { !it.isBusy && matches(it) } }
}
