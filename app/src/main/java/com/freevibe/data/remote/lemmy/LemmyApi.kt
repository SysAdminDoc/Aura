package com.freevibe.data.remote.lemmy

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Public Lemmy posts, read through lemmy.world without an account, at about one request a second.
 * lemmy.world carries posts from communities on other servers too, under `name@server`.
 */
interface LemmyApi {

    @GET("api/v3/post/list")
    suspend fun getPosts(
        @Query("community_name") communityName: String,
        @Query("page") page: Int = 1,
        @Query("sort") sort: String = "New",
        @Query("limit") limit: Int = PAGE_SIZE,
        @Query("type_") type: String = "All",
    ): LemmyPostListResponse

    companion object {
        const val BASE_URL = "https://lemmy.world/"
        const val PAGE_SIZE = 10
        val COMMUNITIES = listOf("wallpapers@lemmy.ca", "photography@lemmy.world")
    }
}

@JsonClass(generateAdapter = true)
data class LemmyPostListResponse(
    @Json(name = "posts") val posts: List<LemmyPostView> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class LemmyPostView(
    @Json(name = "post") val post: LemmyPost = LemmyPost(),
    @Json(name = "counts") val counts: LemmyPostCounts = LemmyPostCounts(),
    @Json(name = "creator") val creator: LemmyPerson = LemmyPerson(),
)

@JsonClass(generateAdapter = true)
data class LemmyPost(
    @Json(name = "id") val id: Long = 0,
    @Json(name = "name") val name: String = "",
    @Json(name = "url") val url: String? = null,
    @Json(name = "url_content_type") val urlContentType: String? = null,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "ap_id") val apId: String = "",
    @Json(name = "published") val published: String = "",
    @Json(name = "nsfw") val nsfw: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class LemmyPostCounts(
    @Json(name = "score") val score: Int = 0,
    @Json(name = "upvotes") val upvotes: Int = 0,
    @Json(name = "downvotes") val downvotes: Int = 0,
    @Json(name = "comments") val comments: Int = 0,
)

@JsonClass(generateAdapter = true)
data class LemmyPerson(
    @Json(name = "name") val name: String = "",
    @Json(name = "display_name") val displayName: String? = null,
)
