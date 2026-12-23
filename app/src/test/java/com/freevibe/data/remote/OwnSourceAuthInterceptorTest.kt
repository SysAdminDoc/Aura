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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OwnSourceAuthInterceptorTest {

    private val prefs = mockk<PreferencesManager>()
    private val server = ScriptedHttp()

    @Test
    fun `the login goes to its own server for the list and for the pictures`() {
        add(OwnSource("a", "https://nas.example.test/walls/", "matt") to "p4ss")

        assertEquals(Credentials.basic("matt", "p4ss", Charsets.UTF_8), loginSentTo("https://nas.example.test/walls/"))
        assertEquals(Credentials.basic("matt", "p4ss", Charsets.UTF_8), loginSentTo("https://nas.example.test/other/1.jpg"))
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
        server.enqueue { it.answer(200) }
        OkHttpClient.Builder().addInterceptor(OwnSourceAuthInterceptor(prefs)).addInterceptor(server).build()
            .newCall(Request.Builder().url(url).apply { authorization?.let { header("Authorization", it) } }.build())
            .execute()
            .close()
        return server.requests.last().header("Authorization")
    }
}
