package com.freevibe.data.remote.wikimedia

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

/** Reads Wikimedia Commons categories: first who's in one, then the pictures behind a page of those IDs. */
interface WikimediaCommonsApi {

    /** A category's files, newest addition first. */
    @GET("w/api.php?action=query&format=json&formatversion=2&list=categorymembers&cmtype=file&cmsort=timestamp&cmdir=desc")
    suspend fun getCategoryFiles(
        @Query("cmtitle") category: String,
        @Query("cmcontinue") continuation: String? = null,
        @Query("cmlimit") limit: Int = COMMONS_LIST_LIMIT,
        @Query("cmprop") properties: String = "ids|timestamp",
    ): CommonsListAnswer

    /** Addresses, size, author and license for up to 50 files, joined with `|`. Answers in its own order. */
    @GET("w/api.php?action=query&format=json&formatversion=2&prop=imageinfo&iiextmetadatalanguage=en")
    suspend fun getImages(
        @Query("pageids") pageIds: String,
        @Query("iiurlwidth") thumbnailWidth: Int = COMMONS_THUMBNAIL_WIDTH,
        @Query("iiprop") properties: String = "url|size|mime|extmetadata",
        @Query("iiextmetadatafilter") metadata: String = "Artist|LicenseShortName|ObjectName|Restrictions",
    ): CommonsImagesAnswer

    companion object {
        const val HOST = "commons.wikimedia.org"
        const val BASE_URL = "https://commons.wikimedia.org/"
    }
}

/** The most category members Commons names in one answer. */
const val COMMONS_LIST_LIMIT = 500

/** One of the widths Wikimedia keeps ready. Any other width is made on request and rate limited. */
const val COMMONS_THUMBNAIL_WIDTH = 960

/** The widest ready-made copy, used in place of a larger original. */
const val COMMONS_FULL_WIDTH = 3840

/** Commons reports trouble inside a 200 answer. */
interface CommonsAnswer {
    val error: CommonsError?
}

@JsonClass(generateAdapter = true)
data class CommonsError(
    @Json(name = "code") val code: String = "",
    @Json(name = "info") val info: String = "",
)

@JsonClass(generateAdapter = true)
data class CommonsListAnswer(
    @Json(name = "query") val query: CommonsListQuery? = null,
    @Json(name = "continue") val next: CommonsListContinue? = null,
    @Json(name = "error") override val error: CommonsError? = null,
) : CommonsAnswer

@JsonClass(generateAdapter = true)
data class CommonsListQuery(
    @Json(name = "categorymembers") val members: List<CommonsMember> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CommonsMember(
    @Json(name = "pageid") val pageId: Long,
    /** When the file joined the category, as an ISO time that sorts as text. */
    @Json(name = "timestamp") val addedAt: String = "",
)

@JsonClass(generateAdapter = true)
data class CommonsListContinue(
    @Json(name = "cmcontinue") val token: String? = null,
)

@JsonClass(generateAdapter = true)
data class CommonsImagesAnswer(
    @Json(name = "query") val query: CommonsImagesQuery? = null,
    @Json(name = "error") override val error: CommonsError? = null,
) : CommonsAnswer

@JsonClass(generateAdapter = true)
data class CommonsImagesQuery(
    @Json(name = "pages") val pages: List<CommonsPage> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CommonsPage(
    @Json(name = "pageid") val pageId: Long = 0,
    @Json(name = "title") val title: String = "",
    /** Missing for a file deleted since the list was read. */
    @Json(name = "imageinfo") val images: List<CommonsImage> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CommonsImage(
    @Json(name = "size") val sizeBytes: Long = 0,
    @Json(name = "width") val width: Int = 0,
    @Json(name = "height") val height: Int = 0,
    @Json(name = "thumburl") val thumbnailUrl: String = "",
    @Json(name = "url") val url: String = "",
    @Json(name = "descriptionurl") val filePageUrl: String = "",
    @Json(name = "mime") val mimeType: String = "",
    @Json(name = "extmetadata") val metadata: Map<String, CommonsMetadata> = emptyMap(),
)

@JsonClass(generateAdapter = true)
data class CommonsMetadata(
    /** Text for the fields Aura asks for, but Commons sends numbers for some others. */
    @Json(name = "value") val value: Any? = null,
)
