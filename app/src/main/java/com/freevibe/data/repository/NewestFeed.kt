package com.freevibe.data.repository

import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.util.rethrowIfCancelled
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Instant

/** A picture and when its source says it was added. Null when the source's date can't be read. */
data class DatedWallpaper(val wallpaper: Wallpaper, val addedAt: Instant?)

/**
 * Merges sources that each list their newest picture first into one feed by date.
 *
 * A picture is only handed out while every source still in the feed has its next one ready to compare, so a later
 * page never holds anything newer than an earlier one.
 */
internal class NewestFeed(
    sources: List<suspend (page: Int) -> SearchResult<DatedWallpaper>>,
    private val now: () -> Instant = Instant::now,
) {
    private class Waiting(val wallpaper: Wallpaper, val addedAt: Instant)

    private inner class Source(val read: suspend (page: Int) -> SearchResult<DatedWallpaper>) {
        val waiting = ArrayDeque<Waiting>()
        var nextPage = 1
        var finished = false
        private var lastDate: Instant? = null

        /** Reads one page. Returns why it couldn't, and stays on that page. */
        suspend fun readOn(): Exception? = try {
            val answer = read(nextPage)
            answer.items.forEach { item ->
                // Without a date of its own a picture stays next to the one its source listed before it.
                val date = item.addedAt ?: lastDate ?: now()
                lastDate = date
                waiting += Waiting(item.wallpaper, date)
            }
            nextPage++
            finished = !answer.hasMore
            null
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            e
        }
    }

    private val sources = sources.map { Source(it) }

    val hasMore: Boolean get() = sources.any { !it.finished || it.waiting.isNotEmpty() }

    /** The next [count] pictures, or fewer when the sources come up short. Throws only when nothing at all came. */
    suspend fun next(count: Int): List<Wallpaper> {
        val page = mutableListOf<Wallpaper>()
        var reads = 0
        while (page.size < count) {
            val dry = sources.filter { !it.finished && it.waiting.isEmpty() }
            if (dry.isEmpty()) {
                val newest = sources.filter { it.waiting.isNotEmpty() }.maxByOrNull { it.waiting.first().addedAt } ?: break
                page += newest.waiting.removeFirst().wallpaper
                continue
            }
            if (reads++ == MAX_READS_PER_PAGE) break
            val answers = coroutineScope { dry.map { async { it to it.readOn() } }.awaitAll() }
            val failed = answers.mapNotNull { (source, error) -> error?.let { source to it } }.toMap()
            if (failed.isEmpty()) continue
            if (sources.none { it !in failed && (!it.finished || it.waiting.isNotEmpty()) }) {
                if (page.isEmpty()) throw failed.values.first()
                break
            }
            // The others carry the feed from here. Coming back later, this one would put newer pictures below older.
            failed.keys.forEach { it.finished = true }
        }
        return page
    }

    private companion object {
        const val MAX_READS_PER_PAGE = 4
    }
}
