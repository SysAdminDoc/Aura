package com.freevibe.data.remote

import com.freevibe.data.model.*
import com.freevibe.data.remote.bing.BingDailyApi
import com.freevibe.data.remote.bing.BingImage
import com.freevibe.data.remote.lemmy.LemmyPostView
import com.freevibe.data.remote.nasa.NasaApodEntry
import com.freevibe.data.remote.pixabay.PixabayPhoto
import com.freevibe.data.remote.wallhaven.WallhavenWallpaper
import com.freevibe.data.remote.wikimedia.COMMONS_FULL_WIDTH
import com.freevibe.data.remote.wikimedia.COMMONS_THUMBNAIL_WIDTH
import com.freevibe.data.remote.wikimedia.CommonsPage
import com.freevibe.data.remote.wikimedia.WikimediaPotdImage
import java.util.Locale

// -- Wallhaven -> Wallpaper --

fun WallhavenWallpaper.toWallpaper() = Wallpaper(
    id = "wh_$id",
    source = ContentSource.WALLHAVEN,
    thumbnailUrl = thumbs.large.ifEmpty { thumbs.original },
    fullUrl = path,
    width = dimensionX,
    height = dimensionY,
    category = category,
    tags = tags?.map { it.name } ?: emptyList(),
    colors = colors,
    fileSize = fileSize,
    fileType = fileType,
    sourcePageUrl = url,
    views = views,
    favorites = favorites,
)

// -- Bing Daily -> Wallpaper --

private val BING_COPYRIGHT_REGEX = Regex("""\(([^)]+)\)""")

fun BingImage.toWallpaper(bingBaseUrl: String = BingDailyApi.BASE_URL) = Wallpaper(
    id = "bing_${startDate}_${urlbase.hashCode().toUInt()}",
    source = ContentSource.BING,
    thumbnailUrl = BingDailyApi.thumbUrl(urlbase, bingBaseUrl),
    fullUrl = BingDailyApi.fullUrl(urlbase, bingBaseUrl),
    width = 3840,  // UHD
    height = 2160,
    category = "daily",
    tags = listOf("bing", "daily", "curated"),
    sourcePageUrl = copyrightLink,
    uploaderName = BING_COPYRIGHT_REGEX.find(copyright)?.groupValues?.get(1)
        ?: copyright.take(80),
)

// -- NASA APOD -> Wallpaper --

private const val NASA_FILE_PATH = "/content/dam/science/"
private const val NASA_RESIZED_PATH = "/dynamicimage/assets/science/"
private const val NASA_THUMBNAIL_WIDTH = 960

/** A resized PNG stays a PNG, so it gets a smaller width to keep the download reasonable. */
private const val NASA_PNG_THUMBNAIL_WIDTH = 640
private const val NASA_CREDIT_LENGTH = 200
private val NASA_CREDIT_LABEL = Regex("""^[\w ]{0,20}Credits?\b[^:]{0,40}:\s*""", RegexOption.IGNORE_CASE)

private val SPACE_BEFORE_PUNCTUATION = Regex("""\s+([,;:])""")

/** Null on the days NASA posts a video. */
fun NasaApodEntry.toWallpaper(): Wallpaper? {
    val imageUrl = hdUrl.orEmpty()
    if (mediaType != "image" || imageUrl.isBlank()) return null
    val width = if (imageUrl.endsWith(".png", ignoreCase = true)) NASA_PNG_THUMBNAIL_WIDTH else NASA_THUMBNAIL_WIDTH
    return Wallpaper(
        id = "nasa_apod_$date",
        source = ContentSource.NASA,
        thumbnailUrl = if (NASA_FILE_PATH in imageUrl) {
            imageUrl.replace(NASA_FILE_PATH, NASA_RESIZED_PATH) + "?w=$width"
        } else {
            imageUrl
        },
        fullUrl = imageUrl,
        width = 0,
        height = 0,
        category = "astronomy",
        tags = listOf("nasa", "apod", "astronomy", "space"),
        sourcePageUrl = permalink?.takeIf { it.isNotBlank() }
            ?: "https://apod.nasa.gov/apod/ap${date.replace("-", "").drop(2)}.html",
        uploaderName = plainText(copyright.orEmpty())
            .replace(NASA_CREDIT_LABEL, "")
            .replace(SPACE_BEFORE_PUNCTUATION, "$1")
            .take(NASA_CREDIT_LENGTH)
            .ifBlank { "NASA" },
    )
}

// -- Wikipedia POTD -> Wallpaper --

private val HTML_TAG_REGEX = Regex("<[^>]+>")

fun WikimediaPotdImage.toWallpaper(date: String): Wallpaper? {
    val fullSource = image?.source ?: return null
    if (fullSource.isBlank()) return null
    val thumbSource = thumbnail?.source ?: fullSource
    val artistName = artist?.text
        ?.replace(HTML_TAG_REGEX, "")
        ?.trim()
        ?.take(80)
        ?: "Wikimedia Commons"
    return Wallpaper(
        id = "wiki_potd_$date",
        source = ContentSource.WIKIMEDIA,
        thumbnailUrl = thumbSource,
        fullUrl = fullSource,
        width = image.width,
        height = image.height,
        category = "photography",
        tags = listOf("wikipedia", "potd", "featured", "commons"),
        sourcePageUrl = filePage ?: "",
        uploaderName = artistName,
        license = license?.type.orEmpty(),
    )
}

// -- Wikimedia Commons -> Wallpaper --

private val COMMONS_PICTURE_TYPES = setOf("image/jpeg", "image/png", "image/webp")
private const val COMMONS_MIN_SHORT_SIDE = 1080
private const val COMMONS_CREDIT_LENGTH = 80

/** Null for a file that wouldn't make a wallpaper: gone, not a photo format, small, a long strip, or restricted. */
fun CommonsPage.toWallpaper(): Wallpaper? {
    val file = images.firstOrNull() ?: return null
    fun text(field: String) = plainText(file.metadata[field]?.value?.toString().orEmpty())
    if (file.mimeType !in COMMONS_PICTURE_TYPES || minOf(file.width, file.height) < COMMONS_MIN_SHORT_SIDE) return null
    if (file.width > file.height * 2 || file.height > file.width * 3) return null
    // "personality", "trademarked" and the like: the license covers the photo but not every use of what's in it.
    if (text("Restrictions").isNotEmpty()) return null

    val thumbnail = file.thumbnailUrl.substringBefore('?')
    val original = file.url.substringBefore('?')
    if (thumbnail.isEmpty() || original.isEmpty()) return null
    // Originals run to 100 MB. Commons keeps a 3840 pixel copy of the wider ones ready.
    val readyCopy = thumbnail.replace("/${COMMONS_THUMBNAIL_WIDTH}px-", "/${COMMONS_FULL_WIDTH}px-")
        .takeIf { it != thumbnail && file.width > COMMONS_FULL_WIDTH }
    return Wallpaper(
        id = "commons_$pageId",
        source = ContentSource.WIKIMEDIA,
        thumbnailUrl = thumbnail,
        fullUrl = readyCopy ?: original,
        width = if (readyCopy == null) file.width else COMMONS_FULL_WIDTH,
        height = if (readyCopy == null) file.height else (file.height.toLong() * COMMONS_FULL_WIDTH / file.width).toInt(),
        category = text("ObjectName").ifEmpty { title.removePrefix("File:").substringBeforeLast('.') },
        tags = listOf("wikimedia", "commons"),
        fileSize = if (readyCopy == null) file.sizeBytes else 0L,
        fileType = file.mimeType,
        sourcePageUrl = file.filePageUrl,
        uploaderName = text("Artist").take(COMMONS_CREDIT_LENGTH).trim().ifEmpty { "Wikimedia Commons" },
        license = text("LicenseShortName"),
    )
}

private val HTML_BLOCK_REGEX = Regex("(?i)</?(?:div|table|tr|td|th|p|li|ul|br)\\b[^>]*>")
private val HTML_ENTITY_REGEX = Regex("&(#\\d{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")
private val WHITESPACE_REGEX = Regex("\\s+")

/** Commons writes authors and titles as small bits of HTML. */
internal fun plainText(html: String): String = html
    .replace(HTML_BLOCK_REGEX, " ")
    .replace(HTML_TAG_REGEX, "")
    .replace(HTML_ENTITY_REGEX) { match -> decodeEntity(match.groupValues[1]) ?: match.value }
    .replace(WHITESPACE_REGEX, " ")
    .trim()

private fun decodeEntity(name: String): String? = when {
    name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(16)?.let(::codePointText)
    name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointText)
    else -> when (name) {
        "amp" -> "&"
        "lt" -> "<"
        "gt" -> ">"
        "quot" -> "\""
        "apos" -> "'"
        "nbsp" -> " "
        else -> null
    }
}

private fun codePointText(code: Int): String? = when {
    code == NO_BREAK_SPACE -> " "
    code > 0 && Character.isValidCodePoint(code) -> String(Character.toChars(code))
    else -> null
}

private const val NO_BREAK_SPACE = 160

// -- Pixabay -> Wallpaper --

fun PixabayPhoto.toWallpaper() = Wallpaper(
    id = "pb_$id",
    source = ContentSource.PIXABAY,
    thumbnailUrl = webformatUrl,
    fullUrl = largeImageUrl,
    width = imageWidth,
    height = imageHeight,
    tags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
    fileSize = imageSize,
    sourcePageUrl = pageUrl,
    uploaderName = user,
    views = views,
    favorites = likes,
)

// -- Domain -> FavoriteEntity --

fun Wallpaper.toFavoriteEntity() = FavoriteEntity(
    id = id,
    source = source.name,
    type = "WALLPAPER",
    thumbnailUrl = thumbnailUrl,
    fullUrl = webUrl,
    width = width,
    height = height,
    tags = tags.takeIf { it.isNotEmpty() }?.joinToString(" ||| "),
    colors = colors.takeIf { it.isNotEmpty() }?.joinToString(" ||| "),
    category = category.takeIf { it.isNotEmpty() },
    uploaderName = uploaderName.takeIf { it.isNotEmpty() },
    sourcePageUrl = sourcePageUrl.takeIf { it.isNotEmpty() },
    license = license.takeIf { it.isNotEmpty() },
    fileSize = fileSize.takeIf { it > 0 },
    fileType = fileType.takeIf { it.isNotEmpty() },
    views = views.toLong().takeIf { it > 0 },
    favoritesCount = favorites.toLong().takeIf { it > 0 },
    sourceAvailability = normalizeSourceAvailability(sourceAvailability),
    sourceAvailabilityReason = sourceAvailabilityReason.takeIf { it.isNotBlank() },
)

fun Sound.toFavoriteEntity() = FavoriteEntity(
    id = id,
    source = source.name,
    type = "SOUND",
    thumbnailUrl = "",
    fullUrl = when (source) {
        ContentSource.YOUTUBE -> sourcePageUrl.ifBlank { downloadUrl.ifBlank { previewUrl } }
        else -> downloadUrl.ifBlank { previewUrl }
    },
    name = name,
    duration = duration,
    tags = tags.takeIf { it.isNotEmpty() }?.joinToString(" ||| "),
    category = null,
    uploaderName = uploaderName.takeIf { it.isNotEmpty() },
    sourcePageUrl = sourcePageUrl.takeIf { it.isNotEmpty() },
    license = license.takeIf { it.isNotEmpty() },
    fileSize = fileSize.takeIf { it > 0 },
    fileType = fileType.takeIf { it.isNotEmpty() },
    sourceAvailability = normalizeSourceAvailability(sourceAvailability),
    sourceAvailabilityReason = sourceAvailabilityReason.takeIf { it.isNotBlank() },
)

// -- FavoriteEntity -> Domain --

fun FavoriteEntity.toWallpaper() = Wallpaper(
    id = id,
    source = try { ContentSource.valueOf(source) } catch (_: Exception) { ContentSource.WALLHAVEN },
    thumbnailUrl = thumbnailUrl,
    fullUrl = offlinePath.ifBlank { fullUrl },
    remoteFullUrl = fullUrl.takeIf { offlinePath.isNotBlank() }.orEmpty(),
    width = width,
    height = height,
    tags = tags?.split(" ||| ")?.filter { it.isNotEmpty() } ?: emptyList(),
    colors = colors?.split(" ||| ")?.filter { it.isNotEmpty() } ?: emptyList(),
    category = category ?: "",
    uploaderName = uploaderName ?: "",
    sourcePageUrl = sourcePageUrl ?: "",
    license = license ?: "",
    fileSize = fileSize ?: 0L,
    fileType = fileType ?: "",
    views = views?.toInt() ?: 0,
    favorites = favoritesCount?.toInt() ?: 0,
    sourceAvailability = normalizeSourceAvailability(sourceAvailability),
    sourceAvailabilityReason = sourceAvailabilityReason ?: "",
)

fun FavoriteEntity.toSound(): Sound {
    val restoredSource = try {
        ContentSource.valueOf(source)
    } catch (_: Exception) {
        ContentSource.FREESOUND
    }
    val restoredSourcePageUrl = when {
        !sourcePageUrl.isNullOrBlank() -> sourcePageUrl
        restoredSource == ContentSource.YOUTUBE && fullUrl.isYouTubePageUrl() -> fullUrl
        else -> ""
    }
    val restoredDirectUrl = if (restoredSource == ContentSource.YOUTUBE) "" else fullUrl

    return Sound(
        id = id,
        source = restoredSource,
        name = name,
        previewUrl = restoredDirectUrl,
        downloadUrl = restoredDirectUrl,
        duration = duration,
        tags = tags?.split(" ||| ")?.filter { it.isNotEmpty() } ?: emptyList(),
        license = license ?: "",
        uploaderName = uploaderName ?: "",
        sourcePageUrl = restoredSourcePageUrl ?: "",
        fileSize = fileSize ?: 0L,
        fileType = fileType ?: "",
        sourceAvailability = normalizeSourceAvailability(sourceAvailability),
        sourceAvailabilityReason = sourceAvailabilityReason ?: "",
    )
}

private fun String.isYouTubePageUrl(): Boolean =
    contains("youtube.com", ignoreCase = true) || contains("youtu.be", ignoreCase = true)

// -- Lemmy -> Wallpaper --

private val IMAGE_URL_REGEX = Regex("""(?i)\.(jpe?g|png|webp|gif)(\?.*)?$""")

/** The kinds every Android version Aura runs on can decode, so no AVIF or HEIC. */
private val IMAGE_CONTENT_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif")

/** The post's own picture, or null for a link, a text post or anything marked NSFW. */
fun LemmyPostView.toWallpaper(): Wallpaper? {
    val imageUrl = post.url?.takeIf { it.startsWith("https://", ignoreCase = true) } ?: return null
    // Lemmy says what a link holds. Some servers' picture links have no file extension.
    val contentType = post.urlContentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
    val isPicture = if (contentType.isNullOrEmpty()) {
        IMAGE_URL_REGEX.containsMatchIn(imageUrl)
    } else {
        contentType in IMAGE_CONTENT_TYPES
    }
    if (!isPicture || post.nsfw) return null
    return Wallpaper(
        id = "lemmy_${post.id}",
        source = ContentSource.LEMMY,
        thumbnailUrl = post.thumbnailUrl ?: imageUrl,
        fullUrl = imageUrl,
        width = 0,
        height = 0,
        category = "community",
        tags = listOf("lemmy", "community"),
        sourcePageUrl = post.apId.ifBlank { "https://lemmy.world/post/${post.id}" },
        uploaderName = creator.displayName ?: creator.name,
        views = counts.score,
        favorites = counts.upvotes,
    )
}

