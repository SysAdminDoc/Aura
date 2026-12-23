package com.freevibe.data.repository

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.remote.toWallpaper
import com.freevibe.data.remote.wikimedia.CommonsAnswer
import com.freevibe.data.remote.wikimedia.CommonsMember
import com.freevibe.data.remote.wikimedia.WikimediaCommonsApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pages through the pictures in Wikimedia Commons categories, newest addition first.
 *
 * A category's member list is short and cheap, so it's read once and kept for an hour. That also keeps pages from
 * shifting under the reader while Commons adds pictures.
 */
@Singleton
class CommonsRepository @Inject constructor(
    private val api: WikimediaCommonsApi,
    private val prefs: PreferencesManager,
) {
    internal var now: () -> Long = System::currentTimeMillis

    private val lock = Mutex()
    private val lists = mutableMapOf<List<String>, MemberList>()

    @Volatile
    private var heldUntilMs = 0L

    private class MemberList(val readAtMs: Long, val members: List<CommonsMember>, val nextToken: String?)

    /** Several categories are read as one feed, up to [WikimediaCommonsApi] list limit pictures from each. */
    suspend fun getPictures(categories: List<String>, page: Int): SearchResult<Wallpaper> {
        val dated = getDatedPictures(categories, page)
        return SearchResult(dated.items.map { it.wallpaper }, dated.totalCount, dated.currentPage, dated.hasMore)
    }

    /** [getPictures], each with the time it joined its category. */
    suspend fun getDatedPictures(categories: List<String>, page: Int): SearchResult<DatedWallpaper> {
        val start = (page - 1).coerceAtLeast(0) * COMMONS_PAGE_SIZE
        val end = start + COMMONS_PAGE_SIZE
        val list = readList(categories, startOver = page <= 1, upTo = end)
        val wanted = list.members.drop(start).take(COMMONS_PAGE_SIZE)
        val found = if (wanted.isEmpty()) {
            emptyMap()
        } else {
            ask { api.getImages(wanted.joinToString("|") { it.pageId.toString() }) }
                .query?.pages.orEmpty().associateBy { it.pageId }
        }
        val showAdult = prefs.showNsfwContent.first()
        return SearchResult(
            items = wanted.mapNotNull { member ->
                found[member.pageId]?.takeIf { showAdult || !isMarkedAdult(it.title) }?.toWallpaper()
                    ?.let { DatedWallpaper(it, runCatching { Instant.parse(member.addedAt) }.getOrNull()) }
            },
            totalCount = list.members.size,
            currentPage = page,
            hasMore = list.members.size > end || list.nextToken != null,
        )
    }

    private suspend fun readList(categories: List<String>, startOver: Boolean, upTo: Int): MemberList = lock.withLock {
        var list = lists[categories]?.takeUnless { startOver && now() - it.readAtMs >= COMMONS_LIST_MAX_AGE_MS }
            ?: readFirstMembers(categories).also { lists[categories] = it }
        while (list.members.size < upTo && list.nextToken != null) {
            val answer = ask { api.getCategoryFiles(categories.first(), list.nextToken) }
            val members = (list.members + answer.query?.members.orEmpty()).distinctBy { it.pageId }
            // An answer with nothing new ends the list, or a repeated page would be asked for forever.
            val nextToken = answer.next?.token.takeIf { members.size > list.members.size }
            list = MemberList(list.readAtMs, members, nextToken)
            lists[categories] = list
        }
        list
    }

    private suspend fun readFirstMembers(categories: List<String>): MemberList = coroutineScope {
        val answers = categories.map { category -> async { ask { api.getCategoryFiles(category) } } }.awaitAll()
        val members = answers.flatMap { it.query?.members.orEmpty() }.distinctBy { it.pageId }
        MemberList(
            readAtMs = now(),
            members = if (categories.size == 1) members else members.sortedByDescending { it.addedAt },
            nextToken = answers.singleOrNull()?.next?.token,
        )
    }

    /** Runs one request, unless Commons just said it's too busy. It says so in a 200 answer as well as by status. */
    private suspend fun <T : CommonsAnswer> ask(request: suspend () -> T): T {
        if (now() < heldUntilMs) throw IOException("Wikimedia Commons is busy")
        val answer = try {
            request()
        } catch (error: HttpException) {
            if (error.code() in COMMONS_BUSY_STATUSES) {
                hold(error.response()?.headers()?.get("Retry-After")?.toLongOrNull())
            }
            throw error
        }
        answer.error?.let { error ->
            if (COMMONS_BUSY_CODES.any { it in error.code }) hold(null)
            throw IOException("Wikimedia Commons answered ${error.code}")
        }
        return answer
    }

    private fun hold(retryAfterSeconds: Long?) {
        val seconds = (retryAfterSeconds ?: COMMONS_HOLD_SECONDS).coerceIn(1L, COMMONS_MAX_HOLD_SECONDS)
        heldUntilMs = now() + seconds * 1_000L
    }
}

internal const val COMMONS_PAGE_SIZE = 30
internal const val COMMONS_LIST_MAX_AGE_MS = 60 * 60 * 1_000L
private const val COMMONS_HOLD_SECONDS = 60L
private const val COMMONS_MAX_HOLD_SECONDS = 60 * 60L
private val COMMONS_BUSY_STATUSES = setOf(429, 503)
private val COMMONS_BUSY_CODES = listOf("ratelimited", "maxlag", "too-busy")

private val ADULT_TITLE_MARKER = Regex("""(?i)\b(?:nsfw|nsfl|nudes?|nudity|porn\w*|hentai|lewd)\b|\b18\+""")

private fun isMarkedAdult(title: String): Boolean = ADULT_TITLE_MARKER.containsMatchIn(title)
