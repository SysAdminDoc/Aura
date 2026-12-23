package com.freevibe.service

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Rect
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.media.ExifInterface
import android.view.Display
import android.view.Surface
import com.freevibe.data.model.MediaTechnicalMetadata
import com.freevibe.data.model.FitCanvasStyle
import com.freevibe.data.model.WallpaperTarget
import com.freevibe.data.model.decideWallpaperOptimization
import com.freevibe.data.model.mediaOptimizationKey
import com.freevibe.data.model.originalTechnicalMetadata
import com.freevibe.data.model.wallpaperOptimizationReason
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.data.remote.purpose
import com.freevibe.util.rethrowIfCancelled
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

internal fun nightWallpaperVariantColorMatrix(): FloatArray = floatArrayOf(
    0.72f, 0f, 0f, 0f, -24f,
    0f, 0.72f, 0f, 0f, -24f,
    0f, 0f, 0.72f, 0f, -24f,
    0f, 0f, 0f, 1f, 0f,
)

/**
 * The centered part of a [sourceWidth] x [sourceHeight] picture that has the screen's shape, which
 * is what the preview's Fill shows. Null when a size is unknown.
 */
internal fun centeredFillCrop(sourceWidth: Int, sourceHeight: Int, screenWidth: Int, screenHeight: Int): Rect? {
    if (sourceWidth <= 0 || sourceHeight <= 0 || screenWidth <= 0 || screenHeight <= 0) return null
    val sourceIsWider = sourceWidth.toLong() * screenHeight > screenWidth.toLong() * sourceHeight
    return if (sourceIsWider) {
        val width = (sourceHeight.toLong() * screenWidth / screenHeight).toInt().coerceIn(1, sourceWidth)
        val left = (sourceWidth - width) / 2
        Rect(left, 0, left + width, sourceHeight)
    } else {
        val height = (sourceWidth.toLong() * screenHeight / screenWidth).toInt().coerceIn(1, sourceHeight)
        val top = (sourceHeight - height) / 2
        Rect(0, top, sourceWidth, top + height)
    }
}

const val WALLPAPER_POSITION_PREFS_NAME = "freevibe_wallpaper_position"
const val WALLPAPER_POSITION_LOCK_PREF = "locked"

internal fun isWallpaperPositionLocked(context: Context): Boolean =
    context.getSharedPreferences(WALLPAPER_POSITION_PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(WALLPAPER_POSITION_LOCK_PREF, false)

/**
 * What [centeredFillCrop] shows of [source], or of the part [within] it, drawn at the screen's own
 * size. With no picture left past the screen's edges a launcher has nothing to slide.
 */
internal fun screenSizedWallpaper(source: Bitmap, screenWidth: Int, screenHeight: Int, within: Rect? = null): Bitmap {
    val area = within ?: Rect(0, 0, source.width, source.height)
    val crop = centeredFillCrop(area.width(), area.height(), screenWidth, screenHeight) ?: return source
    crop.offset(area.left, area.top)
    // An opaque picture stays opaque, so its saved copy can still be a JPEG.
    val sized = Bitmap.createBitmap(screenWidth, screenHeight, Bitmap.Config.ARGB_8888, source.hasAlpha())
    try {
        Canvas(sized).drawBitmap(source, crop, Rect(0, 0, screenWidth, screenHeight), Paint(Paint.FILTER_BITMAP_FLAG))
        // Where the whole picture would land if the crop's edges didn't cut it off.
        val scaleX = screenWidth / crop.width().toFloat()
        val scaleY = screenHeight / crop.height().toFloat()
        val left = -crop.left * scaleX
        val top = -crop.top * scaleY
        sized.placeGainmapOf(source, RectF(left, top, left + source.width * scaleX, top + source.height * scaleY))
    } catch (t: Throwable) {
        sized.recycle()
        throw t
    }
    return sized
}

/** Headers past this point are rare enough that the picture simply gets no crop of ours. */
internal const val WALLPAPER_HEADER_PEEK_BYTES = 1024 * 1024

/**
 * The pixel size a picture's header gives, read from its first [WALLPAPER_HEADER_PEEK_BYTES] and
 * rewound, so [input] still holds the whole picture. Null where a crop can't safely be worked out:
 * a header that can't be read, a format other than JPEG, PNG or WebP, or a JPEG its EXIF turns
 * (the system measures it unturned).
 */
internal fun peekWallpaperBounds(input: BufferedInputStream): Pair<Int, Int>? {
    fun <T> peek(read: (InputStream) -> T): T? {
        input.mark(WALLPAPER_HEADER_PEEK_BYTES)
        return try {
            read(HeaderPeekStream(input, WALLPAPER_HEADER_PEEK_BYTES))
        } catch (_: Exception) {
            null
        } finally {
            input.reset()
        }
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    peek { BitmapFactory.decodeStream(it, null, options) }
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    when (options.outMimeType?.lowercase(Locale.ROOT)) {
        "image/png", "image/webp" -> Unit
        "image/jpeg" -> {
            val orientation = peek {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
            if (orientation != ExifInterface.ORIENTATION_NORMAL && orientation != ExifInterface.ORIENTATION_UNDEFINED) {
                return null
            }
        }
        else -> return null
    }
    return options.outWidth to options.outHeight
}

/**
 * Lets a header reader see at most [remaining] bytes and hides mark, reset and close from it, so
 * the mark [peekWallpaperBounds] set stays valid and the stream stays open for the system.
 */
private class HeaderPeekStream(input: InputStream, private var remaining: Int) : FilterInputStream(input) {
    override fun read(): Int {
        if (remaining <= 0) return -1
        return super.read().also { if (it >= 0) remaining-- }
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (remaining <= 0) return -1
        val count = super.read(b, off, minOf(len, remaining))
        if (count > 0) remaining -= count
        return count
    }

    override fun skip(n: Long): Long {
        if (remaining <= 0) return 0
        val skipped = super.skip(minOf(n, remaining.toLong()))
        remaining -= skipped.toInt()
        return skipped
    }

    override fun available(): Int = minOf(super.available(), remaining)
    override fun markSupported(): Boolean = false
    override fun mark(readlimit: Int) = Unit
    override fun reset(): Unit = throw java.io.IOException("mark/reset not supported")
    override fun close() = Unit
}

@Singleton
class WallpaperApplier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val mediaCopyStore: MediaCopyStore,
) {
    private val wallpaperManager = WallpaperManager.getInstance(context)

    /**
     * The shared client with its own redirect following switched off. [downloadCheckedToFile] gets
     * each redirect back as an answer, and asks about the next address before going there.
     */
    internal val redirectCheckedClient: OkHttpClient by lazy {
        okHttpClient.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    /** Download image from URL and apply as wallpaper */
    suspend fun applyFromUrl(
        url: String,
        target: WallpaperTarget = WallpaperTarget.BOTH,
        cropRect: Rect? = null,
        nightVariant: Boolean = false,
        fitCanvasStyle: FitCanvasStyle? = null,
        imageFlow: MediaIngestionImageFlow = MediaIngestionImageFlow.LOCAL_APPLY,
        savedOriginalId: String? = null,
        sourceWidth: Int = 0,
        sourceHeight: Int = 0,
    ): Result<Unit> = applyByLocator(
        locator = url,
        target = target,
        cropRect = cropRect,
        nightVariant = nightVariant,
        fitCanvasStyle = fitCanvasStyle,
        imageFlow = imageFlow,
        savedOriginalId = savedOriginalId,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
    )

    /**
     * Apply a wallpaper from any locator — http(s) URL, file:// URI, content:// URI,
     * or a bare absolute path. Earlier revisions only spoke HTTP via [applyFromUrl];
     * callers that need to handle locally-stored wallpapers (AI-generated, gallery,
     * parallax cache, user uploads) should use this entrypoint instead.
     */
    suspend fun applyByLocator(
        locator: String,
        target: WallpaperTarget = WallpaperTarget.BOTH,
        cropRect: Rect? = null,
        darkenPercent: Int = 0,
        nightVariant: Boolean = false,
        fitCanvasStyle: FitCanvasStyle? = null,
        imageFlow: MediaIngestionImageFlow = MediaIngestionImageFlow.LOCAL_APPLY,
        savedOriginalId: String? = null,
        sourceWidth: Int = 0,
        sourceHeight: Int = 0,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (savedOriginal, effectiveLocator) = mediaCopyStore.findOriginal(savedOriginalId, locator)
            val targetDimensions = getScreenDimensions()
            val knownMetadata = savedOriginal?.originalTechnicalMetadata()?.let { metadata ->
                if (metadata.width > 0 && metadata.height > 0) metadata else metadata.copy(
                    width = sourceWidth,
                    height = sourceHeight,
                )
            } ?: MediaTechnicalMetadata(width = sourceWidth, height = sourceHeight)
            val overlayEnabled = isWallpaperClockOverlayEnabled(context)
            val positionLocked = isWallpaperPositionLocked(context)
            // A locked wallpaper is cut to the screen below, so there's nothing left for the system to crop.
            val systemCrop = cropRect.takeUnless { positionLocked }
            // A Fit canvas is already the screen's shape; anything else gets the preview's Fill crop.
            val fillScreen = fitCanvasStyle == null
            val hasPixelTransform = darkenPercent > 0 || nightVariant || fitCanvasStyle != null ||
                cropRect != null || overlayEnabled || positionLocked
            val optimization = decideWallpaperOptimization(
                metadata = knownMetadata,
                targetWidth = targetDimensions.first,
                targetHeight = targetDimensions.second,
                hasPixelTransform = hasPixelTransform,
            )
            // WallpaperManager can consume the encoded source directly. Keep the bitmap
            // path below for transformations, but avoid expanding a normal JPEG/PNG into
            // a full ARGB bitmap before the system receives it.
            if (!optimization.required && streamLocatorToWallpaper(effectiveLocator, target, cropRect, fillScreen)
            ) {
                return@runCatching Unit
            }
            val optimizationKey = mediaOptimizationKey(
                // An HDR original's copies made before they kept its gainmap are SDR, so those aren't reused.
                if (savedOriginal?.originalHdr == true) "wallpaper-gainmap" else "wallpaper",
                savedOriginal?.originalSha256.orEmpty().ifBlank { effectiveLocator },
                target.name,
                cropRect?.flattenToString().orEmpty(),
                darkenPercent,
                nightVariant,
                fitCanvasStyle?.mode?.preferenceValue.orEmpty(),
                fitCanvasStyle?.customColor ?: 0,
                overlayEnabled,
                positionLocked,
                targetDimensions.first,
                targetDimensions.second,
            )
            if (savedOriginal != null) {
                mediaCopyStore.reusableCopy(savedOriginal.id, optimizationKey)?.let { reusable ->
                    if (streamLocalFile(reusable.file.absolutePath) { input ->
                            setWallpaperStream(input, systemCrop, fillScreen, target)
                        }
                    ) {
                        return@runCatching Unit
                    }
                }
            }
            val decodeLongEdge = if (fitCanvasStyle != null) {
                val (screenWidth, screenHeight) = targetDimensions
                maxOf(screenWidth, screenHeight).coerceAtLeast(1)
            } else {
                targetWallpaperDecodeLongEdge()
            }
            var bitmap = decodeFromLocator(effectiveLocator, imageFlow, decodeLongEdge)
                ?: throw IllegalStateException("Failed to decode wallpaper image")
            try {
                if (darkenPercent > 0) {
                    val darkened = applyDarken(bitmap, darkenPercent.coerceIn(1, 100))
                    bitmap.recycle()
                    bitmap = darkened
                }
                if (nightVariant) {
                    val nightBitmap = applyNightVariant(bitmap)
                    bitmap.recycle()
                    bitmap = nightBitmap
                }
                if (fitCanvasStyle != null) {
                    val (targetWidth, targetHeight) = getScreenDimensions()
                    val fitted = FitCanvasRenderer.render(
                        source = bitmap,
                        targetWidth = targetWidth,
                        targetHeight = targetHeight,
                        style = fitCanvasStyle,
                    ).bitmap
                    bitmap.recycle()
                    bitmap = fitted
                }
                if (positionLocked && fitCanvasStyle == null) {
                    val (screenWidth, screenHeight) = targetDimensions
                    val sized = screenSizedWallpaper(bitmap, screenWidth, screenHeight, cropRect)
                    if (sized !== bitmap) {
                        bitmap.recycle()
                        bitmap = sized
                    }
                }
                val overlayBitmap = bitmapWithWallpaperClockOverlay(context, bitmap)
                if (overlayBitmap !== bitmap) {
                    bitmap.recycle()
                    bitmap = overlayBitmap
                }
                if (savedOriginal != null) {
                    // Only JPEG can hold a gainmap. A transform's new bitmap says it has alpha even when it's opaque.
                    val format = if (bitmap.hasAlpha() && !bitmap.isUltraHdr()) {
                        Bitmap.CompressFormat.PNG
                    } else {
                        Bitmap.CompressFormat.JPEG
                    }
                    val extension = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
                    val reason = wallpaperOptimizationReason(
                        optimization.reason,
                        savedOriginal.originalHdr && !bitmap.isUltraHdr(),
                    )
                    val sourceBitmap = bitmap
                    val prepared = mediaCopyStore.prepareCopy(
                        downloadId = savedOriginal.id,
                        sourceIdentity = savedOriginal.originalSha256.ifBlank { effectiveLocator },
                        optimizationKey = optimizationKey,
                        reason = reason,
                        extension = extension,
                        expectedBytes = sourceBitmap.byteCount.toLong().coerceAtMost(MAX_WALLPAPER_BYTES),
                        maxBytes = MAX_WALLPAPER_BYTES,
                    ) { pending ->
                        pending.outputStream().use { output ->
                            if (!sourceBitmap.compress(format, 94, output)) {
                                throw java.io.IOException("Could not write optimized wallpaper copy")
                            }
                        }
                    }
                    streamLocalFile(prepared.file.absolutePath) { input ->
                        setWallpaperStream(input, systemCrop, fillScreen, target)
                    }
                } else {
                    val crop = systemCrop ?: if (fillScreen) {
                        val (screenWidth, screenHeight) = targetDimensions
                        centeredFillCrop(bitmap.width, bitmap.height, screenWidth, screenHeight)
                    } else {
                        null
                    }
                    setWallpaperBitmap(bitmap, crop, target)
                }
                Unit
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }.onFailure { it.rethrowIfCancelled() }
    }

    /**
     * Hands an encoded picture to the system. With no [cropRect] and [fillScreen] set, the system is
     * given the centered crop the preview's Fill shows. Left to choose, it picks its own crop, which
     * on many phones is the image's left edge zoomed in for parallax.
     */
    private fun setWallpaperStream(input: InputStream, cropRect: Rect?, fillScreen: Boolean, target: WallpaperTarget) {
        val buffered = BufferedInputStream(input, WALLPAPER_STREAM_BUFFER_BYTES)
        val crop = cropRect ?: if (fillScreen) {
            peekWallpaperBounds(buffered)?.let { (width, height) ->
                val (screenWidth, screenHeight) = getScreenDimensions()
                centeredFillCrop(width, height, screenWidth, screenHeight)
            }
        } else {
            null
        }
        wallpaperManager.setStream(
            WallpaperByteLimitInputStream(buffered, MAX_WALLPAPER_BYTES),
            crop,
            true,
            wallpaperFlags(target),
        )
    }

    /**
     * Hands a bitmap to the system. setBitmap saves it as a PNG, which can't hold a gainmap, so an
     * Ultra HDR one goes over as the JPEG that Android writes with the gainmap inside.
     */
    private fun setWallpaperBitmap(bitmap: Bitmap, crop: Rect?, target: WallpaperTarget) {
        if (!bitmap.isUltraHdr()) {
            wallpaperManager.setBitmap(bitmap, crop, true, wallpaperFlags(target))
            return
        }
        val encoded = java.io.ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, encoded)) {
            throw java.io.IOException("Could not write the Ultra HDR wallpaper")
        }
        wallpaperManager.setStream(encoded.toByteArray().inputStream(), crop, true, wallpaperFlags(target))
    }

    /** Stream an encoded source directly to WallpaperManager when no pixel transform is needed. */
    private fun streamLocatorToWallpaper(
        locator: String,
        target: WallpaperTarget,
        cropRect: Rect?,
        fillScreen: Boolean,
    ): Boolean {
        if (locator.isBlank()) return false
        fun apply(input: InputStream) = setWallpaperStream(input, cropRect, fillScreen, target)

        return when {
            locator.startsWith("http://", ignoreCase = true) ||
                locator.startsWith("https://", ignoreCase = true) -> {
                okHttpClient.newCall(Request.Builder().purpose(RequestPurpose.APPLY).url(locator).build()).execute().use { response ->
                    if (!response.isSuccessful) throw java.io.IOException("Download failed: ${response.code}")
                    val body = response.body ?: throw java.io.IOException("Empty response body")
                    val advertised = body.contentLength()
                    if (advertised > MAX_WALLPAPER_BYTES) {
                        throw java.io.IOException("Wallpaper too large: $advertised > $MAX_WALLPAPER_BYTES bytes")
                    }
                    apply(body.byteStream())
                }
                true
            }
            locator.startsWith("content://", ignoreCase = true) -> {
                val input = context.contentResolver.openInputStream(android.net.Uri.parse(locator))
                    ?: throw java.io.IOException("Could not open wallpaper content")
                input.use(::apply)
                true
            }
            locator.startsWith("file:", ignoreCase = true) -> {
                val path = android.net.Uri.parse(locator).path ?: return false
                streamLocalFile(path, ::apply)
            }
            locator.startsWith("/") -> streamLocalFile(locator, ::apply)
            else -> false
        }
    }

    private fun streamLocalFile(path: String, apply: (InputStream) -> Unit): Boolean {
        val file = java.io.File(path)
        if (!file.exists() || !file.canRead()) {
            throw java.io.IOException("Wallpaper file is unavailable")
        }
        if (file.length() > MAX_WALLPAPER_BYTES) {
            throw java.io.IOException("Wallpaper too large: ${file.length()} > $MAX_WALLPAPER_BYTES bytes")
        }
        file.inputStream().use(apply)
        return true
    }

    /** Apply wallpaper from an already-loaded bitmap */
    suspend fun applyFromBitmap(
        bitmap: Bitmap,
        target: WallpaperTarget = WallpaperTarget.BOTH,
        fitCanvasStyle: FitCanvasStyle? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (targetWidth, targetHeight) = getScreenDimensions()
            val fittedBitmap = when {
                fitCanvasStyle != null -> FitCanvasRenderer.render(bitmap, targetWidth, targetHeight, fitCanvasStyle).bitmap
                isWallpaperPositionLocked(context) ->
                    screenSizedWallpaper(bitmap, targetWidth, targetHeight).takeIf { it !== bitmap }
                else -> null
            }
            val sourceBitmap = fittedBitmap ?: bitmap
            val overlayBitmap = bitmapWithWallpaperClockOverlay(context, sourceBitmap)
            try {
                setWallpaperBitmap(overlayBitmap, null, target)
            } finally {
                if (overlayBitmap !== sourceBitmap && !overlayBitmap.isRecycled) overlayBitmap.recycle()
                if (fittedBitmap != null && !fittedBitmap.isRecycled) fittedBitmap.recycle()
            }
            Unit
        }.onFailure { it.rethrowIfCancelled() }
    }

    /**
     * Download image from URL, save to internal storage, and store path in
     * SharedPreferences for ParallaxWallpaperService to read.
     * Returns the saved file path on success.
     */
    suspend fun prepareParallaxWallpaper(url: String, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (isLocalMediaLocator(url)) {
                saveParallaxImage(openLocalMediaLocator(context, url), fileName)
            } else {
                val request = Request.Builder().purpose(RequestPurpose.APPLY).url(url).build()
                val response = okHttpClient.newCall(request).execute()
                response.use { resp ->
                    if (!resp.isSuccessful) throw java.io.IOException("Download failed: ${resp.code}")
                    val body = resp.body ?: throw java.io.IOException("Empty response body")
                    saveParallaxImage(body.byteStream(), fileName)
                }
            }
        }.onFailure { it.rethrowIfCancelled() }
    }

    private fun saveParallaxImage(source: InputStream, fileName: String): String {
        val dir = java.io.File(context.filesDir, "parallax")
        dir.mkdirs()
        val file = java.io.File(dir, fileName)
        // Atomic temp-then-rename: if copy is interrupted mid-stream, the
        // ParallaxWallpaperService used to read a truncated file on the next surface
        // creation. Write to a sibling .tmp, rename on success, and clean up the .tmp
        // on any failure so orphaned partial writes never accumulate.
        val tempFile = java.io.File(dir, "$fileName.tmp")
        try {
            source.use { input ->
                tempFile.outputStream().use { output ->
                    copyCapped(input, output, MAX_WALLPAPER_BYTES)
                }
            }
            if (!tempFile.renameTo(file)) {
                // renameTo can fail across filesystems; fall back to copy+delete.
                tempFile.copyTo(file, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            try { tempFile.delete() } catch (_: Exception) {}
            throw e
        }
        // Store path for ParallaxWallpaperService
        context.getSharedPreferences("freevibe_parallax", Context.MODE_PRIVATE)
            .edit()
            .putString("image_path", file.absolutePath)
            .apply()
        return file.absolutePath
    }

    /**
     * Saves the image at [url] to [destination] without applying it, under the same size cap as an
     * apply. Rotation uses it to fetch the next wallpaper ahead of time. Returns the bytes written.
     * Cancelling the caller closes the transfer at once and leaves no file behind.
     */
    suspend fun downloadToFile(url: String, destination: java.io.File): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val call = okHttpClient.newCall(Request.Builder().purpose(RequestPurpose.DOWNLOAD).url(url).build())
            cancelCallWithCoroutine(call) { call.execute().use { resp -> saveBody(resp, destination) } }
        }.onFailure { it.rethrowIfCancelled() }
    }

    /**
     * [downloadToFile] for an address that is fetched with nobody looking. [mayFetch] is asked about
     * [url], and then about every address a redirect names, each time before anything is sent
     * there. A no ends the download with [WallpaperAddressRefusedException]. The 24H pack uses it
     * so an address on a provider's host can't hand the phone on to a host that isn't the provider's.
     */
    suspend fun downloadCheckedToFile(
        url: String,
        destination: java.io.File,
        mayFetch: (String) -> Boolean,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching { saveChecked(url, destination, mayFetch) }.onFailure { it.rethrowIfCancelled() }
    }

    /** Walks the redirects itself, one request for each, so every address is asked about first. */
    private suspend fun saveChecked(url: String, destination: java.io.File, mayFetch: (String) -> Boolean): Long {
        var address = url.trim().toHttpUrlOrNull() ?: throw java.io.IOException("Not a web address")
        var redirects = 0
        while (true) {
            if (!mayFetch(address.toString())) throw WallpaperAddressRefusedException(address.host)
            val from = address
            val call = redirectCheckedClient.newCall(Request.Builder().purpose(RequestPurpose.DOWNLOAD).url(from).build())
            val hop = cancelCallWithCoroutine(call) {
                call.execute().use { resp ->
                    if (resp.isRedirect) {
                        val target = resp.header("Location")?.let(from::resolve)
                            ?: throw java.io.IOException("Redirect without an address to follow")
                        CheckedHop(redirectTo = target, savedBytes = 0L)
                    } else {
                        CheckedHop(redirectTo = null, savedBytes = saveBody(resp, destination))
                    }
                }
            }
            val next = hop.redirectTo ?: return hop.savedBytes
            redirects++
            if (redirects > MAX_CHECKED_REDIRECTS) throw java.io.IOException("Too many redirects")
            address = next
        }
    }

    /** Writes a successful response to [destination] through a temp file beside it. Returns the bytes written. */
    private fun saveBody(resp: Response, destination: java.io.File): Long {
        if (!resp.isSuccessful) throw java.io.IOException("Download failed: ${resp.code}")
        val body = resp.body ?: throw java.io.IOException("Empty response body")
        val advertised = body.contentLength()
        if (advertised > MAX_WALLPAPER_BYTES) {
            throw java.io.IOException("Wallpaper too large: $advertised > $MAX_WALLPAPER_BYTES bytes")
        }
        val tempFile = java.io.File(destination.parentFile, "${destination.name}.tmp")
        try {
            body.byteStream().use { input ->
                tempFile.outputStream().use { output ->
                    copyCapped(input, output, MAX_WALLPAPER_BYTES)
                }
            }
            if (tempFile.length() == 0L) throw java.io.IOException("Empty response body")
            if (!tempFile.renameTo(destination)) {
                tempFile.copyTo(destination, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            try { tempFile.delete() } catch (_: Exception) {}
            throw e
        }
        return destination.length()
    }

    /**
     * Parallax variant for a user-supplied local URI (gallery / share intent). Same output
     * path + atomic write as prepareParallaxWallpaper(url), so ParallaxWallpaperService
     * reads from the same SharedPreferences key.
     */
    suspend fun prepareParallaxFromUri(uri: android.net.Uri, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = java.io.File(context.filesDir, "parallax")
            dir.mkdirs()
            val file = java.io.File(dir, fileName)
            val tempFile = java.io.File(dir, "$fileName.tmp")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw java.io.IOException("Could not open photo")
                input.use { inStream ->
                    tempFile.outputStream().use { output ->
                        copyCapped(inStream, output, MAX_WALLPAPER_BYTES)
                    }
                }
                if (!tempFile.renameTo(file)) {
                    tempFile.copyTo(file, overwrite = true)
                    tempFile.delete()
                }
            } catch (e: Exception) {
                try { tempFile.delete() } catch (_: Exception) {}
                throw e
            }
            context.getSharedPreferences("freevibe_parallax", Context.MODE_PRIVATE)
                .edit()
                .putString("image_path", file.absolutePath)
                .apply()
            file.absolutePath
        }.onFailure { it.rethrowIfCancelled() }
    }

    /**
     * Parallax variant for editor-generated bitmaps. This writes through the same
     * atomic file + SharedPreferences path as URL/gallery parallax sources.
     */
    suspend fun prepareParallaxFromBitmap(bitmap: Bitmap, fileName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = java.io.File(context.filesDir, "parallax")
            dir.mkdirs()
            val file = java.io.File(dir, fileName)
            val tempFile = java.io.File(dir, "$fileName.tmp")
            try {
                tempFile.outputStream().use { output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, output)) {
                        throw java.io.IOException("Could not write parallax image")
                    }
                }
                if (tempFile.length() <= 0L) {
                    throw java.io.IOException("Parallax image is empty")
                }
                if (tempFile.length() > MAX_WALLPAPER_BYTES) {
                    throw java.io.IOException("Parallax image too large: ${tempFile.length()} > $MAX_WALLPAPER_BYTES bytes")
                }
                if (!tempFile.renameTo(file)) {
                    tempFile.copyTo(file, overwrite = true)
                    tempFile.delete()
                }
            } catch (e: Exception) {
                try { tempFile.delete() } catch (_: Exception) {}
                throw e
            }
            context.getSharedPreferences("freevibe_parallax", Context.MODE_PRIVATE)
                .edit()
                .putString("image_path", file.absolutePath)
                .apply()
            file.absolutePath
        }.onFailure { it.rethrowIfCancelled() }
    }

    /** Check if wallpaper operations are supported */
    fun isSupported(): Boolean {
        return wallpaperManager.isWallpaperSupported && wallpaperManager.isSetWallpaperAllowed
    }

    /**
     * The full size of the default display, system bars included, which is the area a wallpaper
     * covers. The app's display metrics can leave the navigation bar out, which gives a crop or a
     * Fit canvas the wrong shape. A phone held sideways still gives its upright size, since that's
     * how its home and lock screens stand.
     */
    fun getScreenDimensions(): Pair<Int, Int> {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display != null) {
            val size = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)
            if (size.x > 0 && size.y > 0) {
                val turned = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
                return if (turned && size.x > size.y) size.y to size.x else size.x to size.y
            }
        }
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    /**
     * Dispatch decode by scheme. Returns null on unknown scheme or decode failure.
     * Visible for tests (internal).
     */
    internal suspend fun decodeFromLocator(
        locator: String,
        imageFlow: MediaIngestionImageFlow = MediaIngestionImageFlow.LOCAL_APPLY,
        maxLongEdge: Int = targetWallpaperDecodeLongEdge(),
    ): Bitmap? {
        if (locator.isBlank()) return null
        return when {
            locator.startsWith("http://", ignoreCase = true) ||
                locator.startsWith("https://", ignoreCase = true) ->
                downloadBitmap(locator, imageFlow, maxLongEdge)
            locator.startsWith("content://", ignoreCase = true) ->
                decodeFromContentUri(locator, imageFlow, maxLongEdge)
            locator.startsWith("file:", ignoreCase = true) -> {
                // Both file:/path and file:///path produce a parseable Uri; decode the
                // raw path so local wallpaper files share the same bounded image helper.
                val path = android.net.Uri.parse(locator).path
                if (path.isNullOrBlank()) null else decodeLocalPath(path, imageFlow, maxLongEdge)
            }
            locator.startsWith("/") -> decodeLocalPath(locator, imageFlow, maxLongEdge)
            else -> null
        }
    }

    private suspend fun decodeFromContentUri(
        uri: String,
        imageFlow: MediaIngestionImageFlow,
        maxLongEdge: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val parsed = runCatching { android.net.Uri.parse(uri) }.getOrNull() ?: return@withContext null
        decodeImageUriForFlow(
            context = context,
            uri = parsed,
            flow = imageFlow,
            maxLongEdge = maxLongEdge,
        )
    }

    private suspend fun decodeLocalPath(
        path: String,
        imageFlow: MediaIngestionImageFlow,
        maxLongEdge: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val file = java.io.File(path)
        if (!file.exists() || !file.canRead()) return@withContext null
        // Cap local files at MAX_WALLPAPER_BYTES — even if the file is on user storage we
        // don't want a runaway 200 MB PNG to wedge the WallpaperManager IPC.
        if (file.length() > MAX_WALLPAPER_BYTES) return@withContext null
        decodeImageFileForFlow(
            file = file,
            flow = imageFlow,
            maxLongEdge = maxLongEdge,
        )
    }

    private fun targetWallpaperDecodeLongEdge(): Int {
        val (width, height) = getScreenDimensions()
        return (maxOf(width, height) * 2).coerceAtLeast(1)
    }

    private suspend fun downloadBitmap(
        url: String,
        imageFlow: MediaIngestionImageFlow,
        maxLongEdge: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val request = Request.Builder().purpose(RequestPurpose.APPLY).url(url).build()
        val response = okHttpClient.newCall(request).execute()
        response.use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("Download failed: ${resp.code}")
            val body = resp.body ?: throw java.io.IOException("Empty response body")
            // Reject oversized payloads up front so a hostile or misbehaving CDN can't make us
            // allocate a huge byte[] just to OOM during decode. 64 MB is larger than any real
            // 8K JPG/PNG/WEBP wallpaper. We still stream-cap below in case Content-Length
            // is missing (chunked transfer) or lies.
            val advertised = body.contentLength()
            if (advertised in 1..Long.MAX_VALUE && advertised > MAX_WALLPAPER_BYTES) {
                throw java.io.IOException("Wallpaper too large: $advertised > $MAX_WALLPAPER_BYTES bytes")
            }
            // Stream into a bounded buffer rather than calling body.bytes(), which has no
            // upper bound and will happily allocate gigabytes when Content-Length is unknown
            // or wrong. Abort the read the moment we exceed the cap.
            val bytes = readCapped(body.byteStream(), MAX_WALLPAPER_BYTES)
            if (bytes.isEmpty()) throw java.io.IOException("Empty response body")

            decodeImageBytesForFlow(
                bytes = bytes,
                flow = imageFlow,
                declaredMimeType = body.contentType()?.toString(),
                extension = url.substringBefore('?').substringAfterLast('.', missingDelimiterValue = ""),
                maxLongEdge = maxLongEdge,
            )
        }
    }

    /**
     * Copy bytes from [input] to [output], aborting (and throwing) if more than [cap]
     * bytes have been written. The output stream's bytes-so-far are intentionally
     * left in place so callers can rely on their own try/finally cleanup.
     */
    private fun copyCapped(input: java.io.InputStream, output: java.io.OutputStream, cap: Long) {
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read <= 0) break
            total += read
            if (total > cap) {
                throw java.io.IOException("Source exceeds cap of $cap bytes")
            }
            output.write(chunk, 0, read)
        }
    }

    /**
     * Read at most [cap] bytes from [input] into a ByteArray, throwing IOException if
     * the source produces more. Used to defend against unbounded responses where
     * Content-Length is absent or lies.
     */
    private fun readCapped(input: java.io.InputStream, cap: Long): ByteArray {
        val buffer = java.io.ByteArrayOutputStream(64 * 1024)
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read <= 0) break
            total += read
            if (total > cap) {
                throw java.io.IOException("Wallpaper too large: exceeds $cap bytes")
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    /** Visible for tests (internal). */
    internal fun applyDarken(src: Bitmap, percent: Int): Bitmap {
        val brightness = -2.55f * percent
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(result)
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                    1f, 0f, 0f, 0f, brightness,
                    0f, 1f, 0f, 0f, brightness,
                    0f, 0f, 1f, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f,
                )))
            }
            canvas.drawBitmap(src, 0f, 0f, paint)
        } catch (t: Throwable) {
            result.recycle()
            throw t
        }
        return result.keepGainmapOf(src)
    }

    /** Visible for tests (internal). */
    internal fun applyNightVariant(src: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(result)
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(nightWallpaperVariantColorMatrix()))
            }
            canvas.drawBitmap(src, 0f, 0f, paint)
        } catch (t: Throwable) {
            result.recycle()
            throw t
        }
        return result.keepGainmapOf(src)
    }

    private fun wallpaperFlags(target: WallpaperTarget): Int = when (target) {
        WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
        WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
        WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
    }

    private companion object {
        /** Hard cap on single-wallpaper downloads — mirrors DownloadManager's ceiling. */
        private const val MAX_WALLPAPER_BYTES = 64L * 1024 * 1024

        private const val WALLPAPER_STREAM_BUFFER_BYTES = 64 * 1024

        /** A real provider gets a picture to its file host in a hop or two. More than this is a loop. */
        private const val MAX_CHECKED_REDIRECTS = 5
    }
}

/**
 * Runs [transfer], a blocking exchange on [call], and cancels [call] the moment the coroutine that
 * asked for it is cancelled. A blocking read doesn't notice a cancellation by itself, so without
 * this a stopped download goes on writing until the server has sent everything.
 */
internal suspend fun <T> cancelCallWithCoroutine(call: Call, transfer: () -> T): T = coroutineScope {
    val finished = AtomicBoolean(false)
    // Started in place, so it is already listening for the cancellation when the transfer begins.
    val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
        suspendCancellableCoroutine<Unit> { waiting ->
            waiting.invokeOnCancellation { if (!finished.get()) call.cancel() }
        }
    }
    try {
        transfer()
    } catch (e: java.io.IOException) {
        // A cancelled call fails its read. What happened is the cancellation, not the read.
        ensureActive()
        throw e
    } finally {
        finished.set(true)
        watcher.cancel()
    }
}

/** What one request of a checked download came to: the address a redirect named, or the bytes saved. */
private class CheckedHop(val redirectTo: HttpUrl?, val savedBytes: Long)

/** A checked download was told not to contact [host]. Nothing was sent to it. */
class WallpaperAddressRefusedException(val host: String) :
    java.io.IOException("The wallpaper's address leads to $host, which Aura doesn't fetch from by itself")

/** InputStream guard used by WallpaperManager.setStream, including chunked HTTP responses. */
internal class WallpaperByteLimitInputStream(
    input: InputStream,
    private val maxBytes: Long,
) : FilterInputStream(input) {
    private var bytesRead = 0L

    override fun read(): Int {
        val value = super.read()
        if (value >= 0) recordBytes(1)
        return value
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val remaining = (maxBytes - bytesRead + 1).coerceAtMost(length.toLong()).toInt()
        val count = super.read(buffer, offset, remaining)
        if (count > 0) recordBytes(count.toLong())
        return count
    }

    override fun skip(byteCount: Long): Long {
        val remaining = (maxBytes - bytesRead).coerceAtLeast(0L)
        val skipped = super.skip(byteCount.coerceAtMost(remaining))
        bytesRead += skipped
        return skipped
    }

    private fun recordBytes(count: Long) {
        bytesRead += count
        if (bytesRead > maxBytes) {
            throw java.io.IOException("Wallpaper too large: exceeds $maxBytes bytes")
        }
    }
}
