package com.freevibe.data.repository

import android.content.Context
import android.util.Log
import com.freevibe.BuildConfig
import com.freevibe.R
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.data.remote.purpose
import com.freevibe.service.MAX_VIDEO_WALLPAPER_BYTES
import com.freevibe.service.advertisedLengthExceeds
import com.freevibe.service.cancelCallWithCoroutine
import com.freevibe.service.copyStreamCapped
import com.freevibe.service.hlsDownloadFailureText
import com.freevibe.service.moveIntoPlace
import com.freevibe.service.transmuxHlsToMp4
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import okhttp3.Headers
import okhttp3.Headers.Companion.headersOf
import okhttp3.OkHttpClient
import okhttp3.Request

// A clip's DASH manifest is a few KB, and the duration sits in its opening tag.
private const val REDDIT_CLIP_MANIFEST_MAX_BYTES = 64L * 1024L

/** Reddit's request budget is spent, or Reddit answered 429 with [headers]. */
internal class RedditFeedRateLimited(val headers: Headers = headersOf()) : IOException()

/** The requests the Videos tab makes itself: Reddit's motion feed, a clip's manifest and a video's file. */
@Singleton
class VideoRemoteRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val redditRepo: RedditRepository,
) {
    /** Reads one page of a Reddit listing. The caller claims Reddit's request budget first. */
    internal suspend fun redditListing(url: String, fallbackSubreddit: String): RedditRssPage {
        val call = okHttpClient.newCall(
            Request.Builder().purpose(RequestPurpose.CATALOG)
                .url(url)
                .header("User-Agent", redditUserAgent())
                .header("Accept", "application/json")
                .build(),
        )
        return try {
            cancelCallWithCoroutine(call) {
                call.execute().use { response ->
                    if (response.code == 429) throw RedditFeedRateLimited(response.headers)
                    readRedditListing(response, fallbackSubreddit)
                }
            }
        } catch (limited: RedditFeedRateLimited) {
            redditRepo.recordRssRateLimit(limited.headers)
            throw limited
        }
    }

    /** The start of a Reddit-hosted clip's DASH manifest, or null when it can't be read. */
    suspend fun redditClipManifest(videoId: String): String? = try {
        val call = okHttpClient.newCall(
            Request.Builder().purpose(RequestPurpose.RESOLVE)
                .url("https://v.redd.it/$videoId/DASHPlaylist.mpd")
                .header("User-Agent", redditUserAgent())
                .build(),
        )
        cancelCallWithCoroutine(call) {
            call.execute().use { response ->
                if (!response.isSuccessful) null
                else response.body?.source()?.let { body ->
                    body.request(REDDIT_CLIP_MANIFEST_MAX_BYTES)
                    body.buffer.snapshot().utf8()
                }
            }
        }
    } catch (e: IOException) {
        if (BuildConfig.DEBUG) Log.w("VideoWP", "Reddit clip length unread for $videoId: ${e.message}")
        null
    }

    /** Saves the video file at [url] to [destination], up to the size a live wallpaper can be. */
    suspend fun downloadVideo(url: String, destination: File) {
        val call = okHttpClient.newCall(Request.Builder().purpose(RequestPurpose.DOWNLOAD).url(url).build())
        cancelCallWithCoroutine(call) {
            call.execute().use { resp ->
                if (!resp.isSuccessful) throw Exception(context.getString(R.string.download_failed_http, resp.code))
                val body = resp.body ?: throw Exception(context.getString(R.string.video_wp_err_empty_body))
                if (advertisedLengthExceeds(body.contentLength(), MAX_VIDEO_WALLPAPER_BYTES)) {
                    throw Exception(context.getString(R.string.video_wp_err_too_large))
                }
                body.byteStream().use { input ->
                    destination.parentFile?.mkdirs()
                    destination.outputStream().use { output ->
                        copyStreamCapped(input, output, MAX_VIDEO_WALLPAPER_BYTES)
                    }
                }
            }
        }
    }

    /**
     * Saves the video behind an HLS playlist to [destination]. A Reddit HLS URL is a playlist, not a
     * video file. Media3 fetches its segments into a bounded MP4; raw-copying the m3u8 bytes would
     * create an invalid wallpaper file.
     */
    suspend fun downloadHlsVideo(url: String, destination: File) {
        val hlsOutput = File(destination.parentFile, "${destination.name}.hls.mp4")
        try {
            try {
                transmuxHlsToMp4(context, url, hlsOutput)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw IOException(hlsDownloadFailureText(context, e), e)
            }
            // Move rather than copy: both files live in the same
            // directory, so a copy would briefly need twice the
            // video's size on a device already near its cap.
            moveIntoPlace(hlsOutput, destination)
        } finally {
            hlsOutput.delete()
        }
    }
}
