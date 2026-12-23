package com.freevibe.data.repository

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.remote.wikimedia.WikimediaCommonsApi
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** Runs the real client against recorded and made-up answers, so the addresses it asks for count too. */
class CommonsRepositoryTest {

    private val asked = CopyOnWriteArrayList<HttpUrl>()
    private var answer: (HttpUrl) -> Answer = { error("nothing to answer $it with") }
    private var clock = 1_000_000L

    private data class Answer(val body: String, val code: Int = 200, val retryAfter: String? = null)

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url
        asked += url
        val reply = answer(url)
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(reply.code)
            .message("answer")
            .apply { reply.retryAfter?.let { header("Retry-After", it) } }
            .body(reply.body.toResponseBody())
            .build()
    }.build()

    private fun repository(showAdult: Boolean = false): CommonsRepository {
        val api = Retrofit.Builder()
            .baseUrl(WikimediaCommonsApi.BASE_URL)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(WikimediaCommonsApi::class.java)
        val prefs = mockk<PreferencesManager> { every { showNsfwContent } returns flowOf(showAdult) }
        return CommonsRepository(api, prefs).apply { now = { clock } }
    }

    @Test
    fun `recorded answers come back in the category's order without the restricted file`() = runTest {
        answer = { url -> Answer(recorded(if (url.isList) "category_files.json" else "images.json")) }

        val page = repository().getPictures(listOf(FEATURED), page = 1)

        assertEquals(
            listOf("commons_203344051", "commons_202664890", "commons_194796404", "commons_189750062"),
            page.items.map { it.id },
        )
        assertTrue(page.items.all { it.source == ContentSource.WIKIMEDIA })
        assertEquals(FEATURED, asked.first().queryParameter("cmtitle"))
        assertEquals("203344051|202664890|194796404|189750062|202100136", asked.last().queryParameter("pageids"))
    }

    @Test
    fun `each picture comes with the time it joined the category`() = runTest {
        answer = { url -> Answer(recorded(if (url.isList) "category_files.json" else "images.json")) }

        val page = repository().getDatedPictures(listOf(FEATURED), page = 1)

        assertEquals("commons_203344051", page.items.first().wallpaper.id)
        assertTrue(page.items.all { it.addedAt != null })
        assertEquals(page.items.map { it.addedAt }, page.items.map { it.addedAt }.sortedByDescending { it })
    }

    @Test
    fun `paging passes 200 pictures with no repeats and reads the list once`() = runTest {
        answer = { url -> if (url.isList) list(1L..500L, next = "older") else images(url) }
        val repository = repository()

        val pages = (1..8).map { repository.getPictures(listOf(FEATURED), it) }

        assertEquals((1L..240L).map { "commons_$it" }, pages.flatMap { page -> page.items.map { it.id } })
        assertTrue(pages.all { it.hasMore })
        assertEquals(1, asked.count { it.isList })
        assertEquals("a page of details is one request", 8, asked.count { !it.isList })
    }

    @Test
    fun `a list that keeps sending the same page ends instead of being asked for again`() = runTest {
        answer = { url -> if (url.isList) list(1L..5L, next = "same") else images(url) }

        val page = repository().getPictures(listOf(FEATURED), page = 1)

        assertEquals(5, page.items.size)
        assertFalse(page.hasMore)
        assertEquals(2, asked.count { it.isList })
    }

    @Test
    fun `the list grows from where it stopped and ends with the category`() = runTest {
        answer = { url ->
            when {
                !url.isList -> images(url)
                url.queryParameter("cmcontinue") == "older" -> list(41L..50L)
                else -> list(1L..40L, next = "older")
            }
        }
        val repository = repository()

        assertTrue(repository.getPictures(listOf(FEATURED), 1).hasMore)
        val last = repository.getPictures(listOf(FEATURED), 2)

        assertEquals((31L..50L).map { "commons_$it" }, last.items.map { it.id })
        assertFalse(last.hasMore)
        assertTrue(repository.getPictures(listOf(FEATURED), 3).items.isEmpty())
        assertEquals(2, asked.count { it.isList })
    }

    @Test
    fun `new pictures show up on a first page an hour later, not in the middle of scrolling`() = runTest {
        var newest = 40L
        answer = { url -> if (url.isList) list(newest downTo 1L) else images(url) }
        val repository = repository()
        repository.getPictures(listOf(FEATURED), 1)
        newest = 41L

        clock += COMMONS_LIST_MAX_AGE_MS - 1
        assertEquals("commons_40", repository.getPictures(listOf(FEATURED), 1).items.first().id)
        clock += 1
        assertEquals("commons_10", repository.getPictures(listOf(FEATURED), 2).items.first().id)
        assertEquals("commons_41", repository.getPictures(listOf(FEATURED), 1).items.first().id)
    }

    @Test
    fun `several categories read as one feed, newest first, without doubles`() = runTest {
        answer = { url ->
            when {
                !url.isList -> images(url)
                url.queryParameter("cmtitle") == "Category:A" -> Answer(listBody(listOf(1L to "2026-03-01", 2L to "2026-01-01")))
                else -> Answer(listBody(listOf(3L to "2026-02-01", 1L to "2025-12-01")))
            }
        }

        val page = repository().getPictures(listOf("Category:A", "Category:B"), page = 1)

        assertEquals(listOf("commons_1", "commons_3", "commons_2"), page.items.map { it.id })
        assertFalse(page.hasMore)
    }

    @Test
    fun `a busy answer inside a 200 stops the asking for a minute`() = runTest {
        answer = { Answer("""{"error":{"code":"ratelimited","info":"slow down"}}""") }
        val repository = repository()

        assertFailsWithIo { repository.getPictures(listOf(FEATURED), 1) }
        clock += 59_000L
        assertFailsWithIo { repository.getPictures(listOf(FEATURED), 1) }
        assertEquals(1, asked.size)

        clock += 1_000L
        answer = { url -> if (url.isList) list(1L..3L) else images(url) }
        assertEquals(3, repository.getPictures(listOf(FEATURED), 1).items.size)
    }

    @Test
    fun `a 429 is waited out for as long as Commons says`() = runTest {
        answer = { Answer("", code = 429, retryAfter = "120") }
        val repository = repository()

        val refusal = runCatching { repository.getPictures(listOf(FEATURED), 1) }.exceptionOrNull()
        assertTrue(refusal is HttpException)
        clock += 119_000L
        assertFailsWithIo { repository.getPictures(listOf(FEATURED), 1) }
        assertEquals(1, asked.size)
    }

    @Test
    fun `another error doesn't hold anything back`() = runTest {
        answer = { Answer("""{"error":{"code":"invalidcategory","info":"no such thing"}}""") }
        val repository = repository()

        assertFailsWithIo { repository.getPictures(listOf(FEATURED), 1) }
        assertFailsWithIo { repository.getPictures(listOf(FEATURED), 1) }
        assertEquals(2, asked.size)
    }

    @Test
    fun `a picture titled as nude is left out unless adult content is on`() = runTest {
        answer = { url -> if (url.isList) list(1L..2L) else images(url) { id -> if (id == 1L) "File:Nude study.jpg" else "File:Lake.jpg" } }

        assertEquals(listOf("commons_2"), repository().getPictures(listOf(FEATURED), 1).items.map { it.id })
        assertEquals(2, repository(showAdult = true).getPictures(listOf(FEATURED), 1).items.size)
    }

    private suspend fun assertFailsWithIo(block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("expected an IOException, got $error", error is IOException)
    }

    private val HttpUrl.isList get() = queryParameter("list") == "categorymembers"

    private fun recorded(name: String) = checkNotNull(javaClass.getResource("/commons/$name")).readText()

    private fun list(ids: Iterable<Long>, next: String? = null) =
        Answer(listBody(ids.map { it to "2026-01-01" }, next))

    private fun listBody(members: List<Pair<Long, String>>, next: String? = null): String {
        val rows = members.joinToString(",") { (id, day) -> """{"pageid":$id,"timestamp":"${day}T00:00:00Z"}""" }
        val more = next?.let { """"continue":{"cmcontinue":"$it","continue":"-||"},""" }.orEmpty()
        return """{$more"query":{"categorymembers":[$rows]}}"""
    }

    private fun images(url: HttpUrl, titleOf: (Long) -> String = { "File:Picture $it.jpg" }): Answer {
        // Commons answers in page ID order whatever order it was asked in.
        val pages = url.queryParameter("pageids").orEmpty().split('|').map { it.toLong() }.sorted().joinToString(",") { id ->
            """{"pageid":$id,"title":"${titleOf(id)}","imageinfo":[{"size":1000,"width":2000,"height":3000,""" +
                """"thumburl":"https://thumb.wikimedia.org/commons/thumb/a/$id.jpg/960px-$id.jpg",""" +
                """"url":"https://upload.wikimedia.org/commons/a/$id.jpg",""" +
                """"descriptionurl":"https://commons.wikimedia.org/wiki/File:$id.jpg","mime":"image/jpeg",""" +
                """"extmetadata":{"LicenseShortName":{"value":"CC BY-SA 4.0"}}}]}"""
        }
        return Answer("""{"query":{"pages":[$pages]}}""")
    }

    private companion object {
        const val FEATURED = "Category:Featured pictures on Wikimedia Commons"
    }
}
