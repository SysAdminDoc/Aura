package com.freevibe.service

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PatternPainterTest {

    @Test
    fun `every pattern draws the same pixels from the same recipe, at the size it asks for`() {
        PatternStyle.entries.forEach { style ->
            val recipe = recipe(style)
            val first = drawPattern(recipe)

            assertEquals("$style", WIDTH to HEIGHT, first.width to first.height)
            assertTrue("$style changed between two draws", first.sameAs(drawPattern(recipe)))
            assertTrue("$style leaves holes", first.pixels().all { Color.alpha(it) == 255 })
            assertTrue("$style is one flat color", first.pixels().distinct().size > 10)
        }
    }

    @Test
    fun `a new seed or other colors make another picture with another name`() {
        PatternStyle.entries.forEach { style ->
            val recipe = recipe(style)
            val others = listOf(recipe.copy(seed = 43), recipe.copy(colors = PatternPalette.FOREST.colors))

            others.forEach { other ->
                assertFalse("$style ignores $other", drawPattern(recipe).sameAs(drawPattern(other)))
            }
            assertEquals(3, (others + recipe).map { it.id }.distinct().size)
        }
    }

    @Test
    fun `two colors are enough and a wide screen works like a tall one`() {
        PatternStyle.entries.forEach { style ->
            val wide = drawPattern(PatternRecipe(style, listOf(Color.BLACK, Color.WHITE), 7, HEIGHT, WIDTH))

            assertEquals("$style", HEIGHT to WIDTH, wide.width to wide.height)
        }
    }

    private fun recipe(style: PatternStyle) =
        PatternRecipe(style, PatternPalette.DUSK.colors, seed = 42, width = WIDTH, height = HEIGHT)

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    private companion object {
        const val WIDTH = 180
        const val HEIGHT = 400
    }
}
