package com.freevibe.data.repository

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Wallpaper
import com.freevibe.service.PatternPalette
import com.freevibe.service.PatternRecipe
import com.freevibe.service.PatternStyle
import com.freevibe.service.drawPattern
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.Random
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The rotation source that draws a new pattern each time. */
const val WALLPAPER_SOURCE_PATTERNS = "patterns"

/** What a saved pattern says under License. No provider and no AI had a part in it. */
internal const val PATTERN_LICENSE = "Made in Aura"

/** Makes pattern wallpapers on the phone and keeps their files. Nothing here uses the network. */
@Singleton
class PatternWallpaperRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val referenceIndex: GeneratedAssetReferenceIndex,
    private val prefs: PreferencesManager,
) {
    // Inside the folder for generated pictures, which backup, cleanup and export already know.
    private val dir get() = File(context.filesDir, "ai_wallpapers/patterns")
    private val saving = Mutex()

    /** The palettes this phone has. Its own colors came with Android 12. */
    val palettes: List<PatternPalette> = PatternPalette.entries
        .filter { it != PatternPalette.PHONE || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }

    /** One picture for this screen. With no [style] or no [palette], [seed] picks one of those too. */
    fun recipe(style: PatternStyle?, palette: PatternPalette?, seed: Long): PatternRecipe {
        val choice = Random(seed)
        val (width, height) = screenSize()
        return PatternRecipe(
            style = style ?: PatternStyle.entries[choice.nextInt(PatternStyle.entries.size)],
            colors = colorsOf(palette?.takeIf { it in palettes } ?: palettes[choice.nextInt(palettes.size)]),
            seed = seed,
            width = width,
            height = height,
        )
    }

    /** A picture nobody has seen before, in the pattern and colors last picked on the Patterns screen. */
    suspend fun next(): Wallpaper {
        val recipe = recipe(
            style = patternStyle(prefs.patternStyle.first()),
            palette = patternPalette(prefs.patternPalette.first()),
            seed = Random().nextLong(),
        )
        val picture = withContext(Dispatchers.Default) { draw(recipe) }
        return try {
            save(recipe, picture)
        } finally {
            picture.recycle()
        }
    }

    /** Out of memory is a picture that couldn't be made, not a reason to take the app down. */
    fun draw(recipe: PatternRecipe): Bitmap = try {
        drawPattern(recipe)
    } catch (e: OutOfMemoryError) {
        throw IOException("Not enough memory for a ${recipe.width}x${recipe.height} pattern", e)
    }

    suspend fun save(recipe: PatternRecipe, picture: Bitmap): Wallpaper = withContext(Dispatchers.IO) {
        saving.withLock {
            val file = File(dir, "${recipe.id}.jpg")
            if (!file.isFile) write(picture, file)
            prune(keep = file)
            val locator = file.toURI().toString()
            Wallpaper(
                id = recipe.id,
                source = ContentSource.PROCEDURAL,
                thumbnailUrl = locator,
                fullUrl = locator,
                width = recipe.width,
                height = recipe.height,
                tags = listOf("pattern", recipe.style.key),
                colors = recipe.colors.map { "#%06X".format(Locale.ROOT, it and 0xFFFFFF) },
                fileType = "image/jpeg",
                license = PATTERN_LICENSE,
                isAiGenerated = false,
            )
        }
    }

    private fun write(picture: Bitmap, file: File) {
        if (!dir.mkdirs() && !dir.isDirectory) throw IOException("The pattern folder couldn't be made")
        val part = File(dir, "${file.name}.tmp")
        try {
            // A PNG of a soft gradient runs to several megabytes, and history keeps a hundred pictures.
            val encoded = part.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            if (!encoded || !part.renameTo(file)) throw IOException("The pattern couldn't be saved")
        } finally {
            part.delete()
        }
    }

    /**
     * Deletes older pictures that no favorite, collection, history entry or setting points at. The
     * newest few stay either way, since a screen may still be showing one.
     */
    private suspend fun prune(keep: File) {
        // Left by a save the phone cut short. This one is done, and saves run one at a time.
        dir.listFiles { file -> file.extension == "tmp" }?.forEach { it.delete() }
        dir.listFiles { file -> file != keep && file.extension == "jpg" }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .drop(KEPT_UNREFERENCED)
            .filter { referenceIndex.isUnreferenced(it) }
            .forEach { it.delete() }
    }

    private fun colorsOf(palette: PatternPalette): List<Int> {
        if (palette != PatternPalette.PHONE || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return palette.colors
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val background = if (night) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_100
        return listOf(
            background,
            android.R.color.system_accent2_600,
            android.R.color.system_accent1_400,
            android.R.color.system_accent3_200,
        ).map(context::getColor)
    }

    /** The screen's own size the way it stands upright, however the phone is held right now. */
    @Suppress("DEPRECATION") // WindowMetrics needs a window, and a rotation in the background has none.
    private fun screenSize(): Pair<Int, Int> {
        val metrics = DisplayMetrics()
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display == null) metrics.setTo(context.resources.displayMetrics) else display.getRealMetrics(metrics)
        val turned = display?.rotation == Surface.ROTATION_90 || display?.rotation == Surface.ROTATION_270
        return if (turned) {
            metrics.heightPixels to metrics.widthPixels
        } else {
            metrics.widthPixels to metrics.heightPixels
        }
    }

    internal companion object {
        const val KEPT_UNREFERENCED = 10
        private const val JPEG_QUALITY = 95
    }
}

/** The style [key] names, or null for a mix of them all. */
internal fun patternStyle(key: String): PatternStyle? = PatternStyle.entries.firstOrNull { it.key == key }

/** The palette [key] names, or null for a mix of them all. */
internal fun patternPalette(key: String): PatternPalette? = PatternPalette.entries.firstOrNull { it.key == key }
