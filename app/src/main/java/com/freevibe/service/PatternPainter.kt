package com.freevibe.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The families of patterns Aura can draw. [key] is stored in settings and in picture ids, so it stays as it is. */
enum class PatternStyle(val key: String) {
    GLOW("glow"),
    WAVES("waves"),
    FACETS("facets"),
    BUBBLES("bubbles"),
    STRIPES("stripes"),
    RINGS("rings"),
}

/**
 * Colors to draw with, the background's first. [key] is stored in settings. [PHONE] has none of its
 * own: it reads the phone's Material You colors when a pattern is made.
 */
enum class PatternPalette(val key: String, val colors: List<Int>) {
    PHONE("phone", emptyList()),
    MIDNIGHT("midnight", colors(0x0B1026, 0x2B3A67, 0x5C7AEA, 0xA1C6EA)),
    EMBER("ember", colors(0x1A0B0B, 0x7A1F1F, 0xE4572E, 0xFFC857)),
    FOREST("forest", colors(0x0E1F17, 0x2D5A3D, 0x7FB069, 0xE6E8B4)),
    DUSK("dusk", colors(0x1F1235, 0x6B2D73, 0xE0607E, 0xFFC4A3)),
    SAND("sand", colors(0xF4E9D8, 0xE0C097, 0xB87A4B, 0x5C3D2E)),
    BLACK("black", colors(0x000000, 0x1C1C1E, 0x48484A, 0x8E8E93)),
}

private fun colors(vararg rgb: Int): List<Int> = rgb.map { it or Color.BLACK }

/**
 * Everything one picture is made from. The same recipe draws the same pixels every time, so a
 * picture can be made again from this alone.
 */
data class PatternRecipe(
    val style: PatternStyle,
    val colors: List<Int>,
    val seed: Long,
    val width: Int,
    val height: Int,
) {
    init {
        require(colors.size >= 2) { "A pattern needs at least two colors" }
        require(width > 0 && height > 0) { "A pattern needs a size" }
    }

    /** Names the picture. One recipe has one id, and one file. */
    val id: String
        get() = "pattern-${style.key}-${java.lang.Long.toHexString(seed)}-" +
            "${Integer.toHexString(colors.hashCode())}-${width}x$height"
}

/** Draws [recipe] at its full size. It needs no network, no model and nothing stored. */
internal fun drawPattern(recipe: PatternRecipe): Bitmap {
    val bitmap = Bitmap.createBitmap(recipe.width, recipe.height, Bitmap.Config.ARGB_8888)
    PatternPainter(Canvas(bitmap), recipe).draw()
    return bitmap
}

private class PatternPainter(private val canvas: Canvas, private val recipe: PatternRecipe) {
    // java.util.Random's sequence is part of its contract. Kotlin's own may change between versions,
    // and with it every picture a seed stands for.
    private val random = Random(recipe.seed)
    private val colors = recipe.colors
    private val width = recipe.width.toFloat()
    private val height = recipe.height.toFloat()
    private val short = min(width, height)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

    fun draw() {
        // Antialiased edges let whatever is under them through, and under a JPEG that's black.
        canvas.drawColor(colors[0])
        when (recipe.style) {
            PatternStyle.GLOW -> glow()
            PatternStyle.WAVES -> waves()
            PatternStyle.FACETS -> facets()
            PatternStyle.BUBBLES -> bubbles()
            PatternStyle.STRIPES -> stripes()
            PatternStyle.RINGS -> rings()
        }
    }

    private fun glow() {
        background(colors[0], blend(colors[0], colors[1], 0.5f))
        repeat(6) { index ->
            val color = colors[1 + index % (colors.size - 1)]
            val radius = max(width, height) * between(0.3f, 0.6f)
            val x = width * random.nextFloat()
            val y = height * random.nextFloat()
            paint.shader = RadialGradient(
                x, y, radius,
                ColorUtils.setAlphaComponent(color, 190), ColorUtils.setAlphaComponent(color, 0),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(x, y, radius, paint)
        }
    }

    private fun waves() {
        background(colors[0], blend(colors[0], colors[1], 0.4f))
        val layers = 7
        repeat(layers) { layer ->
            val depth = layer / (layers - 1f)
            val top = height * (0.3f + 0.58f * depth)
            val swing = height * between(0.015f, 0.055f)
            val turns = between(0.6f, 1.7f)
            val shift = between(0f, 2f * PI.toFloat())
            val path = Path().apply {
                moveTo(0f, height)
                for (step in 0..WAVE_STEPS) {
                    val across = step / WAVE_STEPS.toFloat()
                    lineTo(width * across, top + swing * sin(shift + across * turns * 2f * PI.toFloat()))
                }
                lineTo(width, height)
                close()
            }
            paint.color = along(0.2f + 0.8f * depth)
            canvas.drawPath(path, paint)
        }
    }

    private fun facets() {
        val columns = 7
        val rows = ceil(columns * height / width).toInt().coerceAtLeast(1)
        // One point more than there are cells each way. The outer ones stay on or past the edge.
        val points = List(rows + 1) { row ->
            List(columns + 1) { column ->
                val sideways = if (column == 0 || column == columns) 0f else between(-0.38f, 0.38f)
                val upright = if (row == 0 || row == rows) 0f else between(-0.38f, 0.38f)
                (column + sideways) * width / columns to (row + upright) * height / rows
            }
        }
        // The outline covers the hairline that antialiasing leaves between two neighbours.
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = short / 700f
        fun facet(vararg corners: Pair<Float, Float>) {
            val down = corners.map { it.second }.average().toFloat() / height
            val across = corners.map { it.first }.average().toFloat() / width
            val color = along(0.75f * down + 0.25f * across)
            val light = between(-0.2f, 0.2f)
            paint.color = blend(color, if (light > 0) Color.WHITE else Color.BLACK, abs(light))
            canvas.drawPath(
                Path().apply {
                    moveTo(corners[0].first, corners[0].second)
                    corners.drop(1).forEach { lineTo(it.first, it.second) }
                    close()
                },
                paint,
            )
        }
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val topLeft = points[row][column]
                val topRight = points[row][column + 1]
                val bottomLeft = points[row + 1][column]
                val bottomRight = points[row + 1][column + 1]
                if (random.nextBoolean()) {
                    facet(topLeft, topRight, bottomLeft)
                    facet(topRight, bottomRight, bottomLeft)
                } else {
                    facet(topLeft, topRight, bottomRight)
                    facet(topLeft, bottomRight, bottomLeft)
                }
            }
        }
    }

    private fun bubbles() {
        background(colors[0], blend(colors[0], colors[1], 0.6f))
        repeat(28) {
            paint.color = ColorUtils.setAlphaComponent(colors[1 + random.nextInt(colors.size - 1)], 50 + random.nextInt(110))
            canvas.drawCircle(width * random.nextFloat(), height * random.nextFloat(), short * between(0.04f, 0.3f), paint)
        }
    }

    private fun stripes() {
        val reach = hypot(width, height)
        val tilt = between(20f, 70f) * if (random.nextBoolean()) 1 else -1
        canvas.save()
        canvas.rotate(tilt, width / 2, height / 2)
        var left = (width - reach) / 2
        var last = -1
        while (left < (width + reach) / 2) {
            var pick = random.nextInt(colors.size)
            if (pick == last) pick = (pick + 1) % colors.size
            last = pick
            val band = short * between(0.05f, 0.24f)
            paint.color = colors[pick]
            // A pixel over, so no line shows between two bands.
            canvas.drawRect(left, (height - reach) / 2, left + band + 1f, (height + reach) / 2, paint)
            left += band
        }
        canvas.restore()
    }

    private fun rings() {
        val x = width * between(0.1f, 0.9f)
        val y = height * between(0.15f, 0.85f)
        val reach = hypot(max(x, width - x), max(y, height - y))
        val count = 12 + random.nextInt(6)
        for (ring in count downTo 1) {
            // There and back through the colors, so no step between two rings is a hard jump.
            val share = ring / count.toFloat()
            paint.color = along(1f - abs(2f * share - 1f))
            canvas.drawCircle(x, y, reach * (ring + between(-0.3f, 0.3f)) / count, paint)
        }
    }

    private fun background(top: Int, bottom: Int) {
        paint.shader = LinearGradient(0f, 0f, width * between(0f, 1f), height, top, bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, width, height, paint)
        paint.shader = null
    }

    /** The color [share] of the way from the first to the last. */
    private fun along(share: Float): Int {
        val place = share.coerceIn(0f, 1f) * (colors.size - 1)
        val before = place.toInt().coerceAtMost(colors.size - 2)
        return blend(colors[before], colors[before + 1], place - before)
    }

    private fun blend(from: Int, to: Int, share: Float): Int = ColorUtils.blendARGB(from, to, share)

    private fun between(low: Float, high: Float): Float = low + (high - low) * random.nextFloat()

    private companion object {
        const val WAVE_STEPS = 96
    }
}
