package com.freevibe.service

import android.content.Context
import com.freevibe.R
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Sound
import java.io.IOException

/** A server answered, but not with the file. [message] may be worded for people, so the number is kept apart. */
class HttpStatusException(
    val status: Int,
    message: String = "Download failed: HTTP $status",
) : IllegalStateException(message)

/** YouTube refused a link and the one that replaced it. [message] tells the user what to try. */
class YouTubeStreamRefusedException(context: Context, cause: Throwable) :
    IOException(context.getString(R.string.youtube_stream_refused), cause)

/** True when the link stopped being served, which says nothing about what it points to. */
internal fun Throwable.isRefusedLink(): Boolean =
    generateSequence(this) { it.cause }.take(8).any { it is HttpStatusException && it.status in REFUSED_LINK_STATUSES }

/**
 * Runs [fetch] on [url]. YouTube sometimes stops serving a link partway through, and the next one
 * usually plays to the end, so a refusal is answered with [anotherLink] once.
 */
internal suspend fun <T> fetchYouTubeStream(
    context: Context,
    url: String,
    anotherLink: suspend () -> String?,
    fetch: suspend (String) -> Result<T>,
): Result<T> {
    val first = fetch(url)
    val refusal = first.exceptionOrNull()?.takeIf { it.isRefusedLink() } ?: return first
    val second = anotherLink()?.takeIf(String::isNotBlank)?.let { fetch(it) }
    if (second != null && second.exceptionOrNull()?.isRefusedLink() != true) return second
    return Result.failure(YouTubeStreamRefusedException(context, second?.exceptionOrNull() ?: refusal))
}

/** Fetches [sound] from the [url] this resolver gave for it, with [fetchYouTubeStream]'s second try for a YouTube one. */
internal suspend fun <T> SoundUrlResolver.fetch(
    context: Context,
    sound: Sound,
    url: String,
    fetch: suspend (String) -> Result<T>,
): Result<T> = if (sound.source == ContentSource.YOUTUBE) {
    fetchYouTubeStream(context, url, { resolve(sound, linkRefused = true) }, fetch)
} else {
    fetch(url)
}

/** YouTube answers 403 for a link it has cut off, and 410 for one that ran out. */
private val REFUSED_LINK_STATUSES = setOf(403, 410)
