package com.freevibe.data.repository

import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class NewestFeedTest {

    @Test
    fun `pages run on by date however the sources split their own`() = runTest {
        val daily = pages(listOf("d9", "d8", "d7"), listOf("d3", "d1"))
        val hourly = pages(listOf("h10", "h6"), listOf("h5", "h4"), listOf("h2"))
        val feed = NewestFeed(listOf(daily, hourly))

        val shown = buildList {
            while (feed.hasMore) add(feed.next(3).map { it.id })
        }

        assertEquals(listOf(listOf("h10", "d9", "d8"), listOf("d7", "h6", "h5"), listOf("h4", "d3", "h2"), listOf("d1")), shown)
    }

    @Test
    fun `a source that fails is left out and the other goes on`() = runTest {
        var asked = 0
        val failing: suspend (Int) -> SearchResult<DatedWallpaper> = { page ->
            asked++
            if (page == 2) throw IOException("down")
            answer(listOf("a9", "a8"), hasMore = true)
        }
        val feed = NewestFeed(listOf(failing, pages(listOf("b7", "b6"), listOf("b5"))))

        assertEquals(listOf("a9", "a8", "b7"), feed.next(3).map { it.id })
        // Asked again now, the failed one could only add pictures newer than b7 below it.
        assertEquals(listOf("b6", "b5"), feed.next(3).map { it.id })
        assertEquals(2, asked)
        assertFalse(feed.hasMore)
    }

    @Test
    fun `with nothing to show the failure comes out and the same page is tried again`() {
        val asked = mutableListOf<Int>()
        val shaky: suspend (Int) -> SearchResult<DatedWallpaper> = { page ->
            asked += page
            if (asked == listOf(1, 2)) throw IOException("down")
            answer(listOf("a${9 - page}"), hasMore = page < 2)
        }
        val feed = NewestFeed(listOf(shaky, pages(emptyList())))

        assertEquals(listOf("a8"), runBlocking { feed.next(1) }.map { it.id })
        assertThrows(IOException::class.java) { runBlocking { feed.next(1) } }
        assertTrue(feed.hasMore)
        assertEquals(listOf("a7"), runBlocking { feed.next(1) }.map { it.id })
        assertEquals(listOf(1, 2, 2), asked)
    }

    @Test
    fun `what was gathered before a failure is still shown`() = runTest {
        val shortLived: suspend (Int) -> SearchResult<DatedWallpaper> = { page ->
            if (page == 1) answer(listOf("a9", "a8"), hasMore = true) else throw IOException("down")
        }
        val feed = NewestFeed(listOf(shortLived))

        assertEquals(listOf("a9", "a8"), feed.next(5).map { it.id })
        assertTrue(feed.hasMore)
    }

    @Test
    fun `a picture without a readable date stays beside its neighbor`() = runTest {
        val gaps: suspend (Int) -> SearchResult<DatedWallpaper> = {
            SearchResult(
                listOf(dated("a9"), dated("a0").copy(addedAt = null), dated("a4")),
                totalCount = 3,
                currentPage = 1,
                hasMore = false,
            )
        }
        val feed = NewestFeed(listOf(gaps, pages(listOf("b8", "b5"))))

        assertEquals(listOf("a9", "a0", "b8", "b5", "a4"), feed.next(9).map { it.id })
    }

    @Test
    fun `pages that come up empty don't go on forever`() = runTest {
        var asked = 0
        val empty: suspend (Int) -> SearchResult<DatedWallpaper> = {
            asked++
            answer(emptyList(), hasMore = true)
        }
        val feed = NewestFeed(listOf(empty))

        assertTrue(feed.next(3).isEmpty())
        assertTrue(feed.hasMore)
        assertEquals(4, asked)
    }

    private fun pages(vararg pages: List<String>): suspend (Int) -> SearchResult<DatedWallpaper> =
        { page -> answer(pages[page - 1], hasMore = page < pages.size) }

    private fun answer(ids: List<String>, hasMore: Boolean) =
        SearchResult(ids.map(::dated), totalCount = ids.size, currentPage = 1, hasMore = hasMore)

    /** The number in [id] is the hour it was added. */
    private fun dated(id: String) = DatedWallpaper(
        wallpaper = Wallpaper(
            id = id,
            source = ContentSource.WALLHAVEN,
            thumbnailUrl = "https://example.com/$id.jpg",
            fullUrl = "https://example.com/$id.jpg",
            width = 1440,
            height = 3200,
        ),
        addedAt = Instant.parse("2026-12-22T00:00:00Z").plusSeconds(id.drop(1).toLong() * 3_600),
    )
}
