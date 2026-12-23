package com.freevibe.data.repository

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnSourceListingTest {

    private val folder = "https://pics.example.test/walls/index".toHttpUrl()

    @Test
    fun `a JSON list of addresses keeps its order, reads short names and drops repeats`() {
        assertEquals(
            listOf("https://pics.example.test/walls/b.jpg", "https://cdn.example.test/render?id=7", "https://pics.example.test/a.webp"),
            urls("""["b.jpg", "https://cdn.example.test/render?id=7", "/a.webp", "b.jpg"]"""),
        )
    }

    @Test
    fun `one JSON object is one picture, with its small size as the thumbnail`() {
        val picture = ownSourcePictures(
            """
            {"total": 1, "items": [{
                "id": "x1",
                "page": "https://pics.example.test/view/x1",
                "thumbnail": "https://pics.example.test/x1-small.jpg",
                "url": "https://pics.example.test/x1.jpg",
                "tags": ["night", "sea"]
            }]}
            """,
            folder,
        ).single()

        assertEquals("https://pics.example.test/x1.jpg", picture.url.toString())
        assertEquals("https://pics.example.test/x1-small.jpg", picture.thumbnail.toString())
    }

    @Test
    fun `a picture's address needs no file name in a field that's named for it`() {
        assertEquals(
            listOf("https://pics.example.test/asset/9"),
            urls("""{"url": "https://pics.example.test/asset/9", "page": "https://pics.example.test/view/9"}"""),
        )
        assertTrue(urls("""{"homepage": "https://pics.example.test/view/9"}""").isEmpty())
    }

    @Test
    fun `the largest size wins and nested sizes stay one picture`() {
        val picture = ownSourcePictures(
            """[{"src": {"small": "https://p.example.test/1-s.jpg", "original": "https://p.example.test/1.jpg", "large": "https://p.example.test/1-l.jpg"}}]""",
            folder,
        ).single()

        assertEquals("https://p.example.test/1.jpg", picture.url.toString())
        assertEquals("https://p.example.test/1-s.jpg", picture.thumbnail.toString())
    }

    @Test
    fun `a web server's folder page gives its picture files and not its icons`() {
        val page = """
            <!DOCTYPE html><html><body><h1>Index of /walls/</h1>
            <img src="/icons/blank.gif"><img src="/icons/image2.png">
            <a href="?C=N;O=D">Name</a> <a href="../">Parent</a>
            <a href="night%20sky.JPG">night sky.JPG</a> <a href='notes.txt'>notes.txt</a>
            <a href='sub/hill.png'>hill.png</a>
            </body></html>
        """

        assertEquals(
            listOf("https://pics.example.test/walls/night%20sky.JPG", "https://pics.example.test/walls/sub/hill.png"),
            ownSourcePictures(page, "https://pics.example.test/walls/".toHttpUrl()).map { it.url.toString() },
        )
    }

    @Test
    fun `a page that links no picture gives the ones it shows`() {
        assertEquals(
            listOf("https://pics.example.test/walls/today.jpg?a=1&b=2"),
            urls("""<html><a href="/about">About</a><img src="today.jpg?a=1&amp;b=2"></html>"""),
        )
    }

    @Test
    fun `plain text is one address a line`() {
        val lines = listOf("\uFEFFhttps://pics.example.test/1.jpg", "", "# more", "two.png", "https://pics.example.test/any/3")

        assertEquals(
            listOf("https://pics.example.test/1.jpg", "https://pics.example.test/walls/two.png", "https://pics.example.test/any/3"),
            urls(lines.joinToString("\r\n")),
        )
    }

    @Test
    fun `only https pictures count, and a login in a listed address is dropped`() {
        assertEquals(
            listOf("https://pics.example.test/ok.jpg"),
            urls("""["http://pics.example.test/no.jpg", "ftp://pics.example.test/no.jpg", "https://me:secret@pics.example.test/ok.jpg"]"""),
        )
    }

    @Test
    fun `an answer with no picture in it is an empty list, broken JSON included`() {
        listOf("", "{", "[1, null, {}]", "<html><p>Sign in</p></html>", "Not found").forEach { body ->
            assertTrue(body, urls(body).isEmpty())
        }
    }

    @Test
    fun `a very long list stops at the limit`() {
        assertEquals(MAX_OWN_SOURCE_PICTURES, urls((1..MAX_OWN_SOURCE_PICTURES + 20).joinToString("\n") { "$it.jpg" }).size)
    }

    private fun urls(body: String) = ownSourcePictures(body, folder).map { it.url.toString() }
}
