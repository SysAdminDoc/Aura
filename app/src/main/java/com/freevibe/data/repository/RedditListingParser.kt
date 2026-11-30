package com.freevibe.data.repository

import com.freevibe.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.JsonDataException
import com.squareup.moshi.Moshi
import okhttp3.Response
import java.io.IOException
import java.util.Locale

/**
 * One media post from a Reddit listing. The Rss names date from the Atom feed Reddit retired in
 * November 2026; the cursor and cache code built on them reads the JSON listing the same way.
 */
internal data class RedditRssMediaEntry(
    val id: String,
    val title: String,
    val author: String,
    val subreddit: String,
    val sourcePageUrl: String,
    val thumbnailUrl: String,
    val mediaUrl: String,
    val width: Int,
    val height: Int,
    /** Reddit's own 18+ mark, which a title doesn't always carry. */
    val isAdult: Boolean = false,
    /** The post's flair text, such as "Request" or "Help". */
    val flair: String = "",
) {
    val isAnimated: Boolean
        get() = mediaUrl.substringBefore('?').lowercase().let { url ->
            url.endsWith(".gif") || url.endsWith(".mp4") || url.endsWith(".webm") ||
                url.contains("v.redd.it/")
    }
}

/**
 * A post asking for a wallpaper rather than sharing one, which is usually a photo of someone's
 * phone. Wallpaper subreddits tag these with a flair like Request or Help, or the title says so.
 */
internal val RedditRssMediaEntry.isWallpaperRequest: Boolean
    get() = REDDIT_REQUEST_FLAIR.containsMatchIn(flair) || REDDIT_REQUEST_TITLE.containsMatchIn(title)

private val REDDIT_REQUEST_FLAIR = Regex(
    "\\b(?:request(?:ed|s)?|help|question|identif(?:y|ication)|looking for|sauce)\\b",
    RegexOption.IGNORE_CASE,
)

private val REDDIT_REQUEST_TITLE = Regex(
    "^\\s*[\\[(]\\s*(?:request|req|help|id)\\s*[\\])]" +
        "|\\blooking for\\b" +
        "|\\bdoes any(?:one|body) (?:have|know)\\b" +
        "|\\bany(?:one|body) (?:have|know|got) (?:this|the|that|a|where)\\b" +
        "|\\bwhere (?:can|do|could) i (?:find|get)\\b" +
        "|\\bwhat (?:wallpaper|wall|image|picture|pic|background) is (?:this|that)\\b" +
        "|\\bhelp (?:me )?(?:find|identify)\\b" +
        "|\\bneed (?:this|the|that) (?:wallpaper|wall|image|picture|pic)\\b" +
        "|\\bsauce\\s*(?:\\?|pl[sz]|please)" +
        "|\\bsource\\s*\\?",
    RegexOption.IGNORE_CASE,
)

/**
 * A page from a Reddit listing. [nextAfter] is the listing's own `after` fullname, and
 * [rawEntryCount] counts every post Reddit returned, media or not, so a page of text posts still
 * reads as a full page.
 */
internal data class RedditRssPage(
    val entries: List<RedditRssMediaEntry>,
    val nextAfter: String?,
    val rawEntryCount: Int,
)

/** Reddit answered with an error, or with a page meant for people (a block or a "prove you're human" check). */
internal class RedditHttpException(
    val code: Int,
    val blocked: Boolean = code == 403,
) : IOException()

/** Reddit asks API clients for a unique, descriptive User-Agent. */
internal fun redditUserAgent(): String =
    "android:com.freevibe:v${BuildConfig.VERSION_NAME} (Aura open-source wallpaper app)"

/** Reads a listing response; the caller handles 429 first, since each feed books its wait differently. */
internal fun readRedditListing(response: Response, fallbackSubreddit: String): RedditRssPage {
    if (!response.isSuccessful) throw RedditHttpException(response.code)
    val body = response.body?.string().orEmpty()
    // A block or human check comes back as an HTML page, sometimes with a 200.
    if (!body.trimStart().startsWith("{")) throw RedditHttpException(response.code, blocked = true)
    return parseRedditListingPage(body, fallbackSubreddit)
}

internal fun parseRedditListingPage(
    json: String,
    fallbackSubreddit: String,
): RedditRssPage {
    val listing = try {
        listingAdapter.fromJson(json)
    } catch (e: JsonDataException) {
        throw IOException("Unreadable Reddit listing", e)
    } ?: throw IOException("Empty Reddit listing")
    val children = listing.data?.children.orEmpty()
    val entries = children
        .filter { it.kind == "t3" }
        .mapNotNull { it.data?.toMediaEntry(fallbackSubreddit) }
        .distinctBy { it.id }
    return RedditRssPage(
        entries = entries,
        nextAfter = listing.data?.after?.trim()?.takeIf { it.matches(REDDIT_FULLNAME_REGEX) },
        rawEntryCount = children.size,
    )
}

private fun RedditPostDto.toMediaEntry(fallbackSubreddit: String): RedditRssMediaEntry? {
    val postId = id?.trim().orEmpty().ifBlank { name?.trim()?.removePrefix("t3_").orEmpty() }
    if (postId.isBlank()) return null
    val cleanTitle = title?.trim().orEmpty()
    if (cleanTitle.isBlank()) return null
    // Gallery and link posts carry only preview images, which are resized copies. Keep posts whose
    // own address is the original image or a Reddit-hosted video.
    val mediaUrl = listOfNotNull(urlOverriddenByDest, url)
        .map(String::trim)
        .firstOrNull(::isRedditDirectMediaUrl)
        ?: return null
    val image = preview?.images?.firstOrNull()
    val video = (secureMedia ?: media)?.redditVideo
    // Reddit's measured size beats the one a title claims.
    val (width, height) = video?.takeIf { mediaUrl.contains("v.redd.it/", ignoreCase = true) }
        ?.let { sizeOrNull(it.width, it.height) }
        ?: image?.source?.let { sizeOrNull(it.width, it.height) }
        ?: REDDIT_RESOLUTION_REGEX.find(cleanTitle)
            ?.let { sizeOrNull(it.groupValues[1].toIntOrNull(), it.groupValues[2].toIntOrNull()) }
        ?: (0 to 0)
    val sizes = image?.resolutions.orEmpty().filter { !it.url.isNullOrBlank() }
    val thumbnailUrl = (sizes.firstOrNull { (it.width ?: 0) >= REDDIT_THUMBNAIL_MIN_WIDTH } ?: sizes.lastOrNull())?.url
        ?: thumbnail?.takeIf { it.startsWith("https://", ignoreCase = true) }
        ?: mediaUrl
    return RedditRssMediaEntry(
        id = postId,
        title = cleanTitle,
        author = author?.takeUnless { it == "[deleted]" }.orEmpty(),
        subreddit = subreddit?.takeIf { it.isNotBlank() } ?: fallbackSubreddit.removePrefix("r/"),
        sourcePageUrl = permalink?.takeIf { it.startsWith("/r/") }?.let { "https://www.reddit.com$it" }.orEmpty(),
        thumbnailUrl = thumbnailUrl,
        mediaUrl = mediaUrl,
        width = width,
        height = height,
        isAdult = over18 == true,
        flair = linkFlairText?.trim().orEmpty(),
    )
}

private fun sizeOrNull(width: Int?, height: Int?): Pair<Int, Int>? =
    if (width != null && height != null && width > 0 && height > 0) width to height else null

private fun isRedditDirectMediaUrl(url: String): Boolean {
    val normalized = url.substringBefore('?').lowercase(Locale.ROOT)
    if (!normalized.startsWith("https://") && !normalized.startsWith("http://")) return false
    if (normalized.contains("preview.redd.it/") || normalized.contains("external-preview.redd.it/")) return false
    return normalized.contains("i.redd.it/") ||
        normalized.contains("v.redd.it/") ||
        normalized.endsWith(".jpg") || normalized.endsWith(".jpeg") ||
        normalized.endsWith(".png") || normalized.endsWith(".webp") ||
        normalized.endsWith(".gif") || normalized.endsWith(".mp4") ||
        normalized.endsWith(".webm")
}

@JsonClass(generateAdapter = true)
internal data class RedditListingDto(
    @Json(name = "data") val data: RedditListingDataDto? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditListingDataDto(
    @Json(name = "after") val after: String? = null,
    @Json(name = "children") val children: List<RedditChildDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditChildDto(
    @Json(name = "kind") val kind: String? = null,
    @Json(name = "data") val data: RedditPostDto? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditPostDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "title") val title: String? = null,
    @Json(name = "author") val author: String? = null,
    @Json(name = "subreddit") val subreddit: String? = null,
    @Json(name = "permalink") val permalink: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "url_overridden_by_dest") val urlOverriddenByDest: String? = null,
    @Json(name = "thumbnail") val thumbnail: String? = null,
    @Json(name = "over_18") val over18: Boolean? = null,
    @Json(name = "link_flair_text") val linkFlairText: String? = null,
    @Json(name = "preview") val preview: RedditPreviewDto? = null,
    @Json(name = "secure_media") val secureMedia: RedditMediaDto? = null,
    @Json(name = "media") val media: RedditMediaDto? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditPreviewDto(
    @Json(name = "images") val images: List<RedditPreviewImageDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditPreviewImageDto(
    @Json(name = "source") val source: RedditImageSizeDto? = null,
    @Json(name = "resolutions") val resolutions: List<RedditImageSizeDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditImageSizeDto(
    @Json(name = "url") val url: String? = null,
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditMediaDto(
    @Json(name = "reddit_video") val redditVideo: RedditVideoDto? = null,
)

@JsonClass(generateAdapter = true)
internal data class RedditVideoDto(
    @Json(name = "width") val width: Int? = null,
    @Json(name = "height") val height: Int? = null,
)

private val listingAdapter = Moshi.Builder().build().adapter(RedditListingDto::class.java)

private const val REDDIT_THUMBNAIL_MIN_WIDTH = 640
private val REDDIT_FULLNAME_REGEX = Regex("t3_[a-zA-Z0-9]+")
private val REDDIT_RESOLUTION_REGEX = Regex("(\\d{3,5})\\s*[xX×]\\s*(\\d{3,5})")
