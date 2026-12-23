package com.freevibe.data.remote.nasa

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * NASA's Astronomy Picture of the Day, newest first, from the feed behind science.nasa.gov.
 * It needs no key. The old api.nasa.gov endpoint stopped answering in 2026.
 */
interface NasaApodApi {

    /** [fields] keeps the article text out of the answer, which is most of its size. */
    @GET("wp-json/wp/v2/apod-basic")
    suspend fun getEntries(
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = PAGE_SIZE,
        @Query("_fields") fields: String = FIELDS,
    ): List<NasaApodEntry>

    companion object {
        const val BASE_URL = "https://science.nasa.gov/"
        const val PAGE_SIZE = 5

        /** Past picks come from the newest 2,000 entries, which are all full-size pictures. */
        const val HISTORY_PAGES = 400
        private const val FIELDS = "date,title,permalink,media_type,copyright,hdurl"
    }
}

@JsonClass(generateAdapter = true)
data class NasaApodEntry(
    @Json(name = "date") val date: String = "",
    @Json(name = "title") val title: String? = null,
    @Json(name = "permalink") val permalink: String? = null,
    @Json(name = "media_type") val mediaType: String? = null,
    /** HTML, sometimes with its own "Image Credit & Copyright:" label in front. */
    @Json(name = "copyright") val copyright: String? = null,
    @Json(name = "hdurl") val hdUrl: String? = null,
)
