package com.freevibe.data.remote

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.OwnSource
import com.freevibe.service.ScriptedHttp
import com.freevibe.service.answer
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnSourceAuthInterceptorTest {

    private val prefs = mockk<PreferencesManager>()
    private val server = ScriptedHttp()
    private val matt = Credentials.basic("matt", "p4ss", Charsets.UTF_8)

    @Test
    fun `the login goes along to its own folder and what's below it`() {
        add(OwnSource("a", "https://nas.example.test/walls/", "matt") to "p4ss")

        assertEquals(matt, loginSentTo("https://nas.example.test/walls/"))
        assertEquals(matt, loginSentTo("https://nas.example.test/walls/sea/1.jpg"))
        assertEquals("nothing was asked twice", 2, server.requests.size)
    }

    @Test
    fun `an address without a slash at the end stands for its folder`() {
        add(OwnSource("a", "https://nas.example.test/walls/list.json", "matt") to "p4ss")

        assertEquals(matt, loginSentTo("https://nas.example.test/walls/1.jpg"))
        assertNull(loginSentTo("https://nas.example.test/wallsize/1.jpg"))
    }

    @Test
    fun `elsewhere on its server the login waits until it's asked for`() {
        add(OwnSource("a", "https://nas.example.test/walls/", "matt") to "p4ss")

        assertNull(loginSentTo("https://nas.example.test/other/1.jpg"))
        assertEquals(1, server.requests.size)

        server.enqueue { it.answer(401, extraHeaders = mapOf("WWW-Authenticate" to "basic realm=\"nas\"")) }
        assertEquals(matt, loginSentTo("https://nas.example.test/other/1.jpg"))
        assertEquals(listOf(null, matt), server.requests.drop(1).map { it.header("Authorization") })
    }

    @Test
    fun `a server that wants another kind of login doesn't get this one`() {
        add(OwnSource("a", "https://nas.example.test/walls/", "matt") to "p4ss")

        listOf(emptyMap(), mapOf("WWW-Authenticate" to "Bearer realm=\"nas\"")).forEach { asks ->
            server.requests.clear()
            assertEquals(401, codeFrom("https://nas.example.test/other/1.jpg") { it.answer(401, extraHeaders = asks) })
            assertNull(server.requests.single().header("Authorization"))
        }
    }

    @Test
    fun `another host, port, scheme or a known provider never gets it`() {
        add(OwnSource("a", "https://nas.example.test/walls/", "matt") to "p4ss", OwnSource("b", "https://wallhaven.cc/mine", "matt") to "p4ss")

        assertNull(loginSentTo("https://cdn.example.test/1.jpg"))
        assertNull(loginSentTo("https://nas.example.test.evil.test/1.jpg"))
        assertNull(loginSentTo("https://nas.example.test:8443/1.jpg"))
        assertNull(loginSentTo("http://nas.example.test/1.jpg"))
        assertNull(loginSentTo("https://wallhaven.cc/api/v1/search"))
    }

    @Test
    fun `a source with no user name sends nothing and its password isn't read`() {
        add(OwnSource("a", "https://nas.example.test/walls/") to "p4ss")

        assertNull(loginSentTo("https://nas.example.test/walls/"))
        verify(exactly = 0) { prefs.ownSourcePassword(any()) }
    }

    @Test
    fun `an address with no login doesn't get the one of another on its server`() {
        add(
            OwnSource("a", "https://nas.example.test/family/", "matt") to "p4ss",
            OwnSource("b", "https://nas.example.test/public/") to "",
        )

        val asks = mapOf("WWW-Authenticate" to "Basic realm=\"nas\"")
        assertEquals(401, codeFrom("https://nas.example.test/public/1.jpg") { it.answer(401, extraHeaders = asks) })
        assertNull(server.requests.single().header("Authorization"))
        assertEquals(matt, loginSentTo("https://nas.example.test/family/1.jpg"))
    }

    @Test
    fun `of two on one server, the closer path signs in, and a request's own login stays`() {
        add(
            OwnSource("a", "https://nas.example.test/family/", "anna") to "one",
            OwnSource("b", "https://nas.example.test/work/", "bo") to "two",
        )

        assertEquals(Credentials.basic("bo", "two", Charsets.UTF_8), loginSentTo("https://nas.example.test/work/7.png"))
        assertEquals("Bearer x", loginSentTo("https://nas.example.test/work/7.png", authorization = "Bearer x"))
    }

    private fun add(vararg sources: Pair<OwnSource, String>) {
        every { prefs.ownSources } returns flowOf(sources.map { it.first })
        sources.forEach { (source, password) -> every { prefs.ownSourcePassword(source.id) } returns password }
    }

    private fun loginSentTo(url: String, authorization: String? = null): String? {
        codeFrom(url, authorization) { it.answer(200) }
        return server.requests.last().header("Authorization")
    }

    private fun codeFrom(url: String, authorization: String? = null, answer: (Request) -> Response): Int {
        server.enqueue(answer)
        return OkHttpClient.Builder().addInterceptor(OwnSourceAuthInterceptor(prefs)).addInterceptor(server).build()
            .newCall(Request.Builder().url(url).apply { authorization?.let { header("Authorization", it) } }.build())
            .execute()
            .use { it.code }
    }
}
