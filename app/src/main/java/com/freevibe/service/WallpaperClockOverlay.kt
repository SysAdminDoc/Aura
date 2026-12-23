package com.freevibe.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.format.DateFormat
import com.freevibe.R
import java.util.Date
import kotlin.math.min

const val WALLPAPER_CLOCK_OVERLAY_PREFS_NAME = "freevibe_wallpaper_clock_overlay"
const val WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF = "enabled"
const val WALLPAPER_CLOCK_OVERLAY_MODE_PREF = "mode"
const val WALLPAPER_CLOCK_OVERLAY_POSITION_PREF = "position"

enum class WallpaperClockOverlayMode(val preferenceValue: String) {
    TIME("time"),
    DATE("date"),
    TIME_AND_DATE("time_and_date");

    companion object {
        fun fromPreference(value: String?): WallpaperClockOverlayMode =
            entries.firstOrNull { it.preferenceValue == value } ?: TIME_AND_DATE
    }
}

enum class WallpaperClockOverlayPosition(val preferenceValue: String) {
    TOP_LEFT("top_left"),
    TOP_RIGHT("top_right"),
    BOTTOM_LEFT("bottom_left"),
    BOTTOM_RIGHT("bottom_right");

    companion object {
        fun fromPreference(value: String?): WallpaperClockOverlayPosition =
            entries.firstOrNull { it.preferenceValue == value } ?: BOTTOM_RIGHT
    }
}

data class WallpaperClockOverlayConfig(
    val enabled: Boolean = false,
    val mode: WallpaperClockOverlayMode = WallpaperClockOverlayMode.TIME_AND_DATE,
    val position: WallpaperClockOverlayPosition = WallpaperClockOverlayPosition.BOTTOM_RIGHT,
)

fun readWallpaperClockOverlayConfig(context: Context): WallpaperClockOverlayConfig {
    val prefs = context.getSharedPreferences(WALLPAPER_CLOCK_OVERLAY_PREFS_NAME, Context.MODE_PRIVATE)
    return WallpaperClockOverlayConfig(
        enabled = prefs.getBoolean(WALLPAPER_CLOCK_OVERLAY_ENABLED_PREF, false),
        mode = WallpaperClockOverlayMode.fromPreference(
            prefs.getString(WALLPAPER_CLOCK_OVERLAY_MODE_PREF, null),
        ),
        position = WallpaperClockOverlayPosition.fromPreference(
            prefs.getString(WALLPAPER_CLOCK_OVERLAY_POSITION_PREF, null),
        ),
    )
}

fun isWallpaperClockOverlayEnabled(context: Context): Boolean =
    readWallpaperClockOverlayConfig(context).enabled

internal fun wallpaperClockOverlayLabel(
    context: Context,
    mode: WallpaperClockOverlayMode,
    now: Date,
): String {
    val time = DateFormat.getTimeFormat(context).format(now)
    val date = DateFormat.getDateFormat(context).format(now)
    return when (mode) {
        WallpaperClockOverlayMode.TIME -> time
        WallpaperClockOverlayMode.DATE -> date
        WallpaperClockOverlayMode.TIME_AND_DATE ->
            context.getString(R.string.wallpaper_clock_overlay_time_date, time, date)
    }
}

fun drawWallpaperClockOverlay(
    context: Context,
    canvas: Canvas,
    now: Date = Date(),
    config: WallpaperClockOverlayConfig = readWallpaperClockOverlayConfig(context),
    width: Int = canvas.width,
    height: Int = canvas.height,
) {
    if (!config.enabled || width <= 0 || height <= 0) return

    val density = context.resources.displayMetrics.density
    val shortestSide = min(width, height).toFloat()
    val textSize = (shortestSide * 0.045f).coerceIn(24f * density, 68f * density)
    val paddingX = 14f * density
    val paddingY = 9f * density
    val margin = (shortestSide * 0.055f).coerceAtLeast(18f * density)
    val label = wallpaperClockOverlayLabel(context, config.mode, now)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        this.textSize = textSize
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setShadowLayer(3f * density, 0f, 1f * density, Color.BLACK)
    }
    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xB8000000.toInt()
    }
    val textWidth = textPaint.measureText(label)
    val fontMetrics = textPaint.fontMetrics
    val textHeight = fontMetrics.bottom - fontMetrics.top
    val boxWidth = textWidth + paddingX * 2f
    val boxHeight = textHeight + paddingY * 2f
    val top = when (config.position) {
        WallpaperClockOverlayPosition.TOP_LEFT,
        WallpaperClockOverlayPosition.TOP_RIGHT -> margin
        WallpaperClockOverlayPosition.BOTTOM_LEFT,
        WallpaperClockOverlayPosition.BOTTOM_RIGHT -> height - margin - boxHeight
    }.coerceIn(0f, (height - boxHeight).coerceAtLeast(0f))
    val left = when (config.position) {
        WallpaperClockOverlayPosition.TOP_LEFT,
        WallpaperClockOverlayPosition.BOTTOM_LEFT -> margin
        WallpaperClockOverlayPosition.TOP_RIGHT,
        WallpaperClockOverlayPosition.BOTTOM_RIGHT -> width - margin - boxWidth
    }.coerceIn(0f, (width - boxWidth).coerceAtLeast(0f))
    val rect = RectF(left, top, left + boxWidth, top + boxHeight)

    canvas.drawRoundRect(rect, 12f * density, 12f * density, backgroundPaint)
    val baseline = rect.top + paddingY - fontMetrics.top
    textPaint.textAlign = Paint.Align.LEFT
    canvas.drawText(label, rect.left + paddingX, baseline, textPaint)
}

/** Returns an owned copy when the overlay is enabled; the input remains caller-owned. */
fun bitmapWithWallpaperClockOverlay(
    context: Context,
    bitmap: Bitmap,
    now: Date = Date(),
): Bitmap {
    if (!isWallpaperClockOverlayEnabled(context)) return bitmap
    val copy = bitmap.copy(Bitmap.Config.ARGB_8888, true) ?: return bitmap
    drawWallpaperClockOverlay(context, Canvas(copy), now)
    copy.keepGainmapOf(bitmap).clearGainmapUnder { canvas ->
        drawWallpaperClockOverlay(context, canvas, now, width = copy.width, height = copy.height)
    }
    return copy
}
