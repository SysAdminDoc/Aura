package com.freevibe.data.repository

import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class RedditListingParserTest {

    @Test
    fun `parses a direct image with its attribution, measured size and marks`() {
        val page = parseRedditListingPage(
            json = listing(
                """
                {"kind": "t3", "data": {
                  "id": "abc123", "name": "t3_abc123",
                  "title": "Quiet coast [1080x1920]",
                  "author": "pixelmaker", "subreddit": "MobileWallpaper",
                  "permalink": "/r/MobileWallpaper/comments/abc123/quiet_coast/",
                  "url": "https://i.redd.it/abc123.jpg",
                  "url_overridden_by_dest": "https://i.redd.it/abc123.jpg",
                  "thumbnail": "https://b.thumbs.redditmedia.com/abc123.jpg",
                  "over_18": true, "link_flair_text": "Request",
                  "preview": {"images": [{
                    "source": {"url": "https://preview.redd.it/abc123.jpg?width=1440&s=x", "width": 1440, "height": 3200},
                    "resolutions": [
                      {"url": "https://preview.redd.it/abc123.jpg?width=320&s=a", "width": 320, "height": 711},
                      {"url": "https://preview.redd.it/abc123.jpg?width=640&s=b", "width": 640, "height": 1422},
                      {"url": "https://preview.redd.it/abc123.jpg?width=960&s=c", "width": 960, "height": 2133}
                    ]
                  }]}
                }}
                """,
                after = null,
            ),
            fallbackSubreddit = "wallpapers",
        )

        with(page.entries.single()) {
            assertEquals("abc123", id)
            assertEquals("Quiet coast [1080x1920]", title)
            assertEquals("pixelmaker", author)
            assertEquals("MobileWallpaper", subreddit)
            assertEquals("https://www.reddit.com/r/MobileWallpaper/comments/abc123/quiet_coast/", sourcePageUrl)
            assertEquals("https://i.redd.it/abc123.jpg", mediaUrl)
            assertEquals("https://preview.redd.it/abc123.jpg?width=640&s=b", thumbnailUrl)
            // Reddit's measured size wins over the size the title claims.
            assertEquals(1440, width)
            assertEquals(3200, height)
            assertTrue(isAdult)
            assertEquals("Request", flair)
            assertFalse(isAnimated)
        }
        assertNull(page.nextAfter)
    }

    @Test
    fun `a reddit-hosted video keeps its own size and reads as animated`() {
        val entry = parseRedditListingPage(
            json = listing(
                """
                {"kind": "t3", "data": {
                  "id": "loop42", "title": "Rainy window loop", "author": "loops",
                  "permalink": "/r/Cinemagraphs/comments/loop42/rain/",
                  "url": "https://v.redd.it/loop42",
                  "secure_media": {"reddit_video": {"width": 1080, "height": 1920}},
                  "preview": {"images": [{"source": {"url": "https://preview.redd.it/loop42.jpg", "width": 640, "height": 1138}}]}
                }}
                """,
            ),
            fallbackSubreddit = "Cinemagraphs",
        ).entries.single()

        assertEquals("https://v.redd.it/loop42", entry.mediaUrl)
        assertEquals("Cinemagraphs", entry.subreddit)
        assertEquals(1080 to 1920, entry.width to entry.height)
        assertTrue(entry.isAnimated)
    }

    @Test
    fun `a post with no preview falls back to the size in its title`() {
        val entry = parseRedditListingPage(
            json = listing("""{"kind": "t3", "data": {"id": "t1", "title": "Dunes [1440x3120]", "url": "https://i.redd.it/t1.png"}}"""),
            fallbackSubreddit = "iWallpaper",
        ).entries.single()

        assertEquals(1440 to 3120, entry.width to entry.height)
        assertEquals("iWallpaper", entry.subreddit)
        assertEquals("https://i.redd.it/t1.png", entry.thumbnailUrl)
    }

    @Test
    fun `gallery, link and text posts count toward the page but are not wallpapers`() {
        val page = parseRedditListingPage(
            json = listing(
                """{"kind": "t3", "data": {"id": "image1", "title": "Direct original", "url": "https://i.redd.it/image1.jpg"}}""",
                """{"kind": "t3", "data": {"id": "gallery2", "title": "Gallery", "url": "https://www.reddit.com/gallery/gallery2",
                    "thumbnail": "https://b.thumbs.redditmedia.com/gallery2.jpg"}}""",
                """{"kind": "t3", "data": {"id": "preview3", "title": "Preview only", "url": "https://preview.redd.it/preview3.jpg?width=140"}}""",
                """{"kind": "t3", "data": {"id": "text4", "title": "Discussion", "url": "https://www.reddit.com/r/wallpapers/comments/text4/talk/"}}""",
                after = "t3_text4",
            ),
            fallbackSubreddit = "MobileWallpaper",
        )

        assertEquals(listOf("image1"), page.entries.map { it.id })
        assertEquals(4, page.rawEntryCount)
        assertEquals("t3_text4", page.nextAfter)
    }

    @Test
    fun `entries that are not posts are skipped and a deleted author reads as blank`() {
        val page = parseRedditListingPage(
            json = listing(
                """{"kind": "t1", "data": {"id": "comment", "title": "x", "url": "https://i.redd.it/comment.jpg"}}""",
                """{"kind": "t3", "data": {"id": "kept", "title": "Kept", "author": "[deleted]", "url": "https://i.redd.it/kept.jpg"}}""",
                """{"kind": "t3", "data": {"id": "untitled", "title": " ", "url": "https://i.redd.it/untitled.jpg"}}""",
            ),
            fallbackSubreddit = "wallpapers",
        )

        assertEquals(listOf("kept"), page.entries.map { it.id })
        assertEquals("", page.entries.single().author)
    }

    @Test
    fun `an after value that is not a post fullname ends the feed`() {
        val page = parseRedditListingPage(listing(after = "<script>"), "wallpapers")

        assertNull(page.nextAfter)
        assertEquals(0, page.rawEntryCount)
    }

    @Test
    fun `a listing response is read into a page`() {
        val page = readRedditListing(
            response(200, listing("""{"kind": "t3", "data": {"id": "ok1", "title": "Ok", "url": "https://i.redd.it/ok1.jpg"}}""")),
            "wallpapers",
        )

        assertEquals(listOf("ok1"), page.entries.map { it.id })
    }

    @Test
    fun `a block page from Reddit is reported as blocked, even when it says 200`() {
        val humanCheck = assertThrows(RedditHttpException::class.java) {
            readRedditListing(response(200, "<!DOCTYPE html><html><body>Prove your humanity</body></html>", "text/html"), "wallpapers")
        }
        val networkBlock = assertThrows(RedditHttpException::class.java) {
            readRedditListing(response(403, "<html>You've been blocked by network security.</html>", "text/html"), "wallpapers")
        }
        val missing = assertThrows(RedditHttpException::class.java) {
            readRedditListing(response(404, """{"message": "Not Found", "error": 404}"""), "wallpapers")
        }

        assertTrue(humanCheck.blocked)
        assertTrue(networkBlock.blocked)
        assertEquals(404, missing.code)
        assertFalse(missing.blocked)
    }

    @Test
    fun `an unreadable listing is an IO error`() {
        assertThrows(IOException::class.java) { parseRedditListingPage("""{"data": {"children": "nope"}}""", "wallpapers") }
    }

    @Test
    fun `listing url asks for json with the cursor and large page limit`() {
        assertEquals(
            "https://www.reddit.com/r/iWallpaper+MobileWallpaper/new.json?limit=100&count=100&after=t3_abc123&raw_json=1",
            redditListingUrl(
                subreddits = "iWallpaper+MobileWallpaper",
                sort = "new",
                timeRange = "all",
                after = "t3_abc123",
                count = 100,
            ),
        )
        assertEquals(
            "https://www.reddit.com/r/Amoledbackgrounds/top.json?limit=100&t=year&raw_json=1",
            redditListingUrl(subreddits = "Amoledbackgrounds", sort = "top", timeRange = "year"),
        )
    }

    @Test
    fun `reddit retry delay honors rate limit headers and conservative floor`() {
        assertEquals(
            90_000L,
            redditRetryAfterMs(Headers.headersOf("Retry-After", "90")),
        )
        assertEquals(
            60_000L,
            redditRetryAfterMs(Headers.headersOf("X-Ratelimit-Reset", "12.5")),
        )
        assertEquals(60_000L, redditRetryAfterMs(Headers.headersOf()))
    }

    private fun listing(vararg children: String, after: String? = null): String =
        """{"kind": "Listing", "data": {"after": ${after?.let { "\"$it\"" } ?: "null"}, "dist": ${children.size},
            "children": [${children.joinToString(",") { it.trimIndent() }}]}}"""

    private fun response(code: Int, body: String, type: String = "application/json"): Response =
        Response.Builder()
            .request(Request.Builder().url("https://www.reddit.com/r/wallpapers/new.json").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody(type.toMediaType()))
            .build()
}
