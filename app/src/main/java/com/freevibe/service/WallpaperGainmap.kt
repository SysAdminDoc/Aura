package com.freevibe.service

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Gainmap
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * An Ultra HDR picture is an ordinary picture plus a gainmap: a second, usually smaller, picture of
 * how much brighter each part gets on an HDR screen. Drawing one onto a new bitmap copies the
 * ordinary half only, so every transform that makes a new bitmap has to bring the gainmap along.
 * Android has had them since 14, and before that everything here does nothing.
 */
internal fun Bitmap.isUltraHdr(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && gainmap != null

/** Gives this bitmap [source]'s gainmap. For a transform that leaves everything where it was in the frame. */
internal fun Bitmap.keepGainmapOf(source: Bitmap): Bitmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) source.gainmap?.let { gainmap = it }
    return this
}

/**
 * Gives this bitmap [source]'s gainmap, moved the way [source] was: into [frame], which may reach
 * past this bitmap's edges. What [source] doesn't cover gets no extra brightness.
 */
internal fun Bitmap.placeGainmapOf(source: Bitmap, frame: RectF) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    val original = source.gainmap ?: return
    val contents = original.gainmapContents
    // As much detail as the original had, and never more than this bitmap has.
    val scale = (contents.width / frame.width()).coerceAtMost(1f)
    val placed = Bitmap.createBitmap(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1),
        if (contents.config == Bitmap.Config.ALPHA_8) Bitmap.Config.ALPHA_8 else Bitmap.Config.ARGB_8888,
    )
    val scaleX = placed.width / width.toFloat()
    val scaleY = placed.height / height.toFloat()
    val neutral = original.neutralLevels()
    placed.eraseColor(gainColor(placed, neutral[0], neutral[1], neutral[2]))
    Canvas(placed).drawBitmap(
        contents,
        null,
        RectF(frame.left * scaleX, frame.top * scaleY, frame.right * scaleX, frame.bottom * scaleY),
        Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.SRC },
    )
    gainmap = original.withContents(placed)
}

/**
 * Takes the extra brightness away wherever [drawOverlay] draws, so lettering over a bright sky
 * isn't lit up in the shape of the clouds behind it. [drawOverlay] gets a canvas in this bitmap's
 * own coordinates.
 */
internal fun Bitmap.clearGainmapUnder(drawOverlay: (Canvas) -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    val original = gainmap ?: return
    val contents = original.gainmapContents
    val config = if (contents.config == Bitmap.Config.ALPHA_8) Bitmap.Config.ALPHA_8 else Bitmap.Config.ARGB_8888
    // The other transforms share the source's gainmap, so this one works on a copy.
    val cleared = contents.copy(config, true) ?: return
    val cover = Bitmap.createBitmap(cleared.width, cleared.height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(cover)
        canvas.scale(cleared.width / width.toFloat(), cleared.height / height.toFloat())
        drawOverlay(canvas)
        cleared.fadeTo(original.neutralLevels(), cover)
    } finally {
        cover.recycle()
    }
    gainmap = original.withContents(cleared)
}

/** Moves each gain towards [levels] by as much as [cover] is opaque there. */
private fun Bitmap.fadeTo(levels: IntArray, cover: Bitmap) {
    val gains = IntArray(width)
    val covers = IntArray(width)
    for (y in 0 until height) {
        cover.getPixels(covers, 0, width, 0, y, width, 1)
        if (covers.all { Color.alpha(it) == 0 }) continue
        getPixels(gains, 0, width, 0, y, width, 1)
        for (x in 0 until width) {
            val amount = Color.alpha(covers[x])
            if (amount == 0) continue
            fun fade(from: Int, to: Int) = from + (to - from) * amount / 255
            val gain = gains[x]
            gains[x] = if (config == Bitmap.Config.ALPHA_8) {
                gainColor(this, fade(Color.alpha(gain), levels[0]), 0, 0)
            } else {
                gainColor(
                    this,
                    fade(Color.red(gain), levels[0]),
                    fade(Color.green(gain), levels[1]),
                    fade(Color.blue(gain), levels[2]),
                )
            }
        }
        setPixels(gains, 0, width, 0, y, width, 1)
    }
}

/** A gain as [contents] stores it: in the alpha of a one-channel gainmap, or in the colors of one with three. */
private fun gainColor(contents: Bitmap, red: Int, green: Int, blue: Int): Int =
    if (contents.config == Bitmap.Config.ALPHA_8) Color.argb(red, 0, 0, 0) else Color.rgb(red, green, blue)

/**
 * The stored value that leaves a pixel exactly as bright as the ordinary picture has it. A gain is
 * `mix(ln(ratioMin), ln(ratioMax), value^gamma)`, and this is the value that makes it 0.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun Gainmap.neutralLevels(): IntArray {
    val min = ratioMin
    val max = ratioMax
    val gammas = gamma
    return IntArray(3) { channel ->
        val low = ln(min[channel].coerceAtLeast(SMALLEST))
        val high = ln(max[channel].coerceAtLeast(SMALLEST))
        val share = if (high > low) (-low / (high - low)).coerceIn(0f, 1f) else 0f
        (share.pow(1f / gammas[channel].coerceAtLeast(SMALLEST)) * 255f).roundToInt()
    }
}

/**
 * This gainmap's settings around other [contents]. Android 16 gave gainmaps more settings, and its
 * copying constructor brings those too. Before that, these are all there are.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun Gainmap.withContents(contents: Bitmap): Gainmap {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) return Gainmap(this, contents)
    val from = this
    return Gainmap(contents).apply {
        from.ratioMin.let { (r, g, b) -> setRatioMin(r, g, b) }
        from.ratioMax.let { (r, g, b) -> setRatioMax(r, g, b) }
        from.gamma.let { (r, g, b) -> setGamma(r, g, b) }
        from.epsilonSdr.let { (r, g, b) -> setEpsilonSdr(r, g, b) }
        from.epsilonHdr.let { (r, g, b) -> setEpsilonHdr(r, g, b) }
        displayRatioForFullHdr = from.displayRatioForFullHdr
        minDisplayRatioForHdrTransition = from.minDisplayRatioForHdrTransition
    }
}

/** Stands in for a ratio or gamma of 0, which has no logarithm and can't be divided by. */
private const val SMALLEST = 0.0001f
