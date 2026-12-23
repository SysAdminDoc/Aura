package com.freevibe.data.remote

import com.freevibe.data.remote.wikimedia.CommonsImage
import com.freevibe.data.remote.wikimedia.CommonsImagesAnswer
import com.freevibe.data.remote.wikimedia.CommonsMetadata
import com.freevibe.data.remote.wikimedia.CommonsPage
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CommonsMapperTest {

    private val recorded: Map<Long, CommonsPage> by lazy {
        val body = checkNotNull(javaClass.getResource("/commons/images.json")).readText()
        val answer = checkNotNull(Moshi.Builder().build().adapter(CommonsImagesAnswer::class.java).fromJson(body))
        checkNotNull(answer.query).pages.associateBy { it.pageId }
    }

    @Test
    fun `a wide original is swapped for the ready 3840 copy, with its credit in plain text`() {
        val picture = checkNotNull(recorded.getValue(203344051).toWallpaper())
        val file = "wikipedia/commons/thumb/3/3f/Hameau_et_Bietschhorn%2C_Weritzstafel%2C_Valais.jpg"

        assertEquals("https://thumb.wikimedia.org/$file/960px-Hameau_et_Bietschhorn%2C_Weritzstafel%2C_Valais.jpg", picture.thumbnailUrl)
        assertEquals("https://thumb.wikimedia.org/$file/3840px-Hameau_et_Bietschhorn%2C_Weritzstafel%2C_Valais.jpg", picture.fullUrl)
        assertEquals(3840 to 2160, picture.width to picture.height)
        assertEquals("the size of a copy isn't known", 0L, picture.fileSize)
        assertEquals("Christian David", picture.uploaderName)
        assertEquals("CC BY-SA 4.0", picture.license)
        assertEquals("Hameau et Bietschhorn, Weritzstafel, Valais", picture.category)
        assertEquals("https://commons.wikimedia.org/wiki/File:Hameau_et_Bietschhorn,_Weritzstafel,_Valais.jpg", picture.sourcePageUrl)
    }

    @Test
    fun `an original no wider than the ready copy is used as it is`() {
        val picture = checkNotNull(recorded.getValue(189750062).toWallpaper())

        assertEquals(2172 to 2189, picture.width to picture.height)
        assertEquals("https://upload.wikimedia.org/wikipedia/commons/d/d7/", picture.fullUrl.substringBefore("Zaj"))
        assertEquals("no tracking query", -1, picture.fullUrl.indexOf('?'))
        assertEquals(5_552_898L, picture.fileSize)
    }

    @Test
    fun `other recorded credits and licenses read as text`() {
        assertEquals("Diego Delso", recorded.getValue(194796404).toWallpaper()?.uploaderName)
        assertEquals("Public domain", recorded.getValue(202664890).toWallpaper()?.license)
        assertNull("Commons marks this one with personality rights", recorded.getValue(202100136).toWallpaper())
    }

    @Test
    fun `files that wouldn't fill a phone are left out`() {
        assertNotNull(page().toWallpaper())
        assertNull("deleted since the list was read", CommonsPage(pageId = 1, title = "File:Gone.jpg").toWallpaper())
        assertNull(page { copy(mimeType = "image/tiff") }.toWallpaper())
        assertNull(page { copy(width = 1079, height = 3000) }.toWallpaper())
        assertNull("a panorama", page { copy(width = 6001, height = 3000) }.toWallpaper())
        assertNotNull(page { copy(width = 6000, height = 3000) }.toWallpaper())
        assertNull("a long strip", page { copy(width = 1200, height = 3601) }.toWallpaper())
        assertNull(page { copy(thumbnailUrl = "") }.toWallpaper())
    }

    @Test
    fun `a file without a title or author falls back to its name and Commons`() {
        val picture = checkNotNull(page().toWallpaper())

        assertEquals("Lake at dawn", picture.category)
        assertEquals("Wikimedia Commons", picture.uploaderName)
        assertEquals("", picture.license)
    }

    @Test
    fun `credit markup becomes one line of text`() {
        assertEquals("Ann & Bob", plainText("Ann &amp; Bob"))
        assertEquals("Name Jane Doe", plainText("<table>\n<tr><td>Name</td><td>Jane&nbsp;Doe</td></tr></table>"))
        assertEquals("O'Neil é 😀", plainText("O&#39;Neil &#xE9; &#128512;"))
        assertEquals("an escaped entity is decoded once", "&lt;b&gt;", plainText("&amp;lt;b&amp;gt;"))
        assertEquals("unknown ones stay", "&bogus; &#1114112;", plainText("&bogus; &#1114112;"))
    }

    private fun page(change: CommonsImage.() -> CommonsImage = { this }) = CommonsPage(
        pageId = 7,
        title = "File:Lake at dawn.jpg",
        images = listOf(
            CommonsImage(
                sizeBytes = 10,
                width = 3000,
                height = 2000,
                thumbnailUrl = "https://thumb.wikimedia.org/commons/thumb/a/Lake.jpg/960px-Lake.jpg",
                url = "https://upload.wikimedia.org/commons/a/Lake.jpg",
                filePageUrl = "https://commons.wikimedia.org/wiki/File:Lake.jpg",
                mimeType = "image/jpeg",
                metadata = mapOf("Restrictions" to CommonsMetadata("")),
            ).change(),
        ),
    )
}
