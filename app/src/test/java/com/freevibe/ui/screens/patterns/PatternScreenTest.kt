package com.freevibe.ui.screens.patterns

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.freevibe.service.PatternPalette
import com.freevibe.service.PatternRecipe
import com.freevibe.service.PatternStyle
import com.freevibe.ui.theme.FreeVibeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PatternScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<String>()

    @Test
    fun `the picture and the choices behind it are named, and each choice is passed on`() {
        show(drawn)

        composeRule.onNodeWithContentDescription("Pattern preview: Waves").assertExists()
        composeRule.onNodeWithText("Waves").assertIsSelected()
        composeRule.onNodeWithText("Dusk").assertIsSelected()
        composeRule.onNodeWithText("Rings").performScrollTo().performClick()
        composeRule.onNodeWithText("Forest").performScrollTo().performClick()
        composeRule.onNodeWithText("Draw another").performScrollTo().performClick()
        composeRule.onNodeWithText("Use this one").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf("RINGS", "FOREST", "another", "open"), calls)
    }

    @Test
    fun `a picture that's still being drawn can't be used yet`() {
        show(drawn.copy(isBusy = true))

        composeRule.onNodeWithText("Use this one").assertIsNotEnabled()
        composeRule.onNodeWithText("Draw another").assertIsEnabled()
    }

    private val drawn = PatternState(
        style = PatternStyle.WAVES,
        palette = PatternPalette.DUSK,
        recipe = PatternRecipe(PatternStyle.WAVES, PatternPalette.DUSK.colors, 1, 90, 200),
        picture = Bitmap.createBitmap(90, 200, Bitmap.Config.ARGB_8888),
        isBusy = false,
    )

    private fun show(state: PatternState) = composeRule.setContent {
        FreeVibeTheme(darkTheme = true) {
            PatternContent(
                state = state,
                palettes = PatternPalette.entries,
                onBack = { calls += "back" },
                onStyle = { calls += it?.name ?: "mix" },
                onPalette = { calls += it?.name ?: "mix" },
                onDrawAnother = { calls += "another" },
                onOpen = { calls += "open" },
            )
        }
    }
}
