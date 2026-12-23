package com.freevibe.data.repository

import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.OwnSource
import com.freevibe.service.ScriptedHttp
import com.freevibe.service.SourceMetrics
import com.freevibe.service.answer
import io.mockk.every
import io.mockk.mockk
import java.net.InetAddress
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OwnSourceRepositoryTest {

    private val server = ScriptedHttp()
    private val sources = MutableStateFlow(emptyList<OwnSource>())
    private val enabled = MutableStateFlow(true)
    private val prefs = mockk<PreferencesManager>()
    private lateinit var repository: OwnSourceRepository

    private val nas = OwnSource("nas", "https://nas.example.test/walls/")
    private val daily = OwnSource("daily", "https://daily.example.test/today")

    @Before
    fun setUp() {
        every { prefs.ownSources } returns sources
        every { prefs.ownSourcesEnabled } returns enabled
        repository = OwnSourceRepository(
            ApplicationProvider.getApplicationContext(),
            server.client(),
            prefs,
            SourceMetrics(),
            Dispatchers.Unconfined,
        )
    }

    @Test
    fun `an address that answers with a picture is that picture, wherever it was sent on to`() = runBlocking {
        sources.value = listOf(daily)
        server.enqueue { request ->
            val landed = request.newBuilder().url("https://daily.example.test/pictures/1222.jpg").build()
            landed.answer(200, "jpeg".toResponseBody("image/jpeg".toMediaType()))
        }

        val picture = repository.getWallpapers().items.single()

        assertEquals("https://daily.example.test/pictures/1222.jpg", picture.fullUrl)
        assertEquals(ContentSource.SELF_HOSTED, picture.source)
        assertEquals("daily.example.test", picture.uploaderName)
        assertEquals(OwnSourceStatus.Ready(1), repository.statuses.value["daily"])
    }

    @Test
    fun `a list gives every picture on it, with the same ids each time`() = runBlocking {
        sources.value = listOf(nas)
        repeat(2) { server.enqueue { it.page("""<a href="1.jpg">1</a><a href="2.png">2</a>""") } }

        val first = repository.getWallpapers()
        val second = repository.getWallpapers()

        assertEquals(
            listOf("https://nas.example.test/walls/1.jpg", "https://nas.example.test/walls/2.png"),
            first.items.map { it.fullUrl },
        )
        assertEquals(first.items, second.items)
        assertFalse(first.hasMore)
        assertEquals(OwnSourceStatus.Ready(2), repository.statuses.value["nas"])
    }

    @Test
    fun `each way an address can fail has its own reason`() = runBlocking {
        val answers = mapOf<OwnSourceProblem, (Request) -> Response>(
            OwnSourceProblem.UNREACHABLE to { throw UnknownHostException("nas.example.test") },
            OwnSourceProblem.CERTIFICATE to { throw SSLHandshakeException("not trusted") },
            OwnSourceProblem.CLEARTEXT to { it.answer(302, extraHeaders = mapOf("Location" to "http://nas.example.test/")) },
            OwnSourceProblem.SIGN_IN to { it.answer(401) },
            OwnSourceProblem.SERVER_ERROR to { it.answer(503) },
            OwnSourceProblem.NO_PICTURES to { it.page("<html><p>Welcome</p></html>") },
        )
        sources.value = listOf(nas)

        answers.forEach { (problem, answer) ->
            server.enqueue(answer)
            try {
                repository.getWallpapers()
                fail("$problem should have failed")
            } catch (e: OwnSourceException) {
                assertEquals(problem, e.problem)
            }
            assertEquals(OwnSourceStatus.Failed(problem), repository.statuses.value["nas"])
        }
    }

    @Test
    fun `a file that isn't a picture is no picture, whatever its size`() = runBlocking {
        sources.value = listOf(daily)
        val movie = ByteArray(OwnSourceRepository.MAX_LIST_BYTES.toInt() + 1_000) { 'x'.code.toByte() }
        server.enqueue { it.answer(200, movie.toResponseBody("video/mp4".toMediaType())) }

        val answer = repository.check(sources.value).single()

        assertEquals(OwnSourceProblem.NO_PICTURES, (answer.exceptionOrNull() as OwnSourceException).problem)
    }

    @Test
    fun `one address that fails doesn't hide the other's pictures`() = runBlocking {
        sources.value = listOf(nas, daily)
        repeat(2) {
            server.enqueue { request ->
                if (request.url.host == "nas.example.test") throw UnknownHostException() else request.page("""["a.jpg"]""")
            }
        }

        assertEquals(listOf("https://daily.example.test/a.jpg"), repository.getWallpapers().items.map { it.fullUrl })
        assertEquals(
            mapOf("nas" to OwnSourceStatus.Failed(OwnSourceProblem.UNREACHABLE), "daily" to OwnSourceStatus.Ready(1)),
            repository.statuses.value,
        )
    }

    @Test
    fun `nothing is asked while it's switched off or no address is added`() = runBlocking {
        assertTrue(repository.getWallpapers().items.isEmpty())
        sources.value = listOf(nas)
        enabled.value = false
        assertTrue(repository.getWallpapers().items.isEmpty())

        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `a host on the phone's own network is told apart from one on the internet`() {
        fun local(host: String, address: String? = null) = isLocalNetworkHost(host) {
            listOf(InetAddress.getByName(address ?: throw UnknownHostException(host)))
        }

        listOf("192.168.1.20", "10.0.0.5", "172.16.4.4", "100.64.0.9", "169.254.3.3", "fd00::12", "fe80::1").forEach {
            assertTrue(it, local("nas.example.test", it))
        }
        listOf("203.0.113.9", "172.32.0.1", "100.128.0.1", "127.0.0.1", "2001:db8::1").forEach {
            assertFalse(it, local("nas.example.test", it))
        }
        assertTrue("a bare name is only known at home", local("nas"))
        assertTrue(local("nas.local"))
        assertFalse(local("localhost", "127.0.0.1"))
        assertFalse("a name nobody knows isn't a permission problem", local("nas.example.test"))
    }

    private fun Request.page(body: String) = answer(200, body.toResponseBody("text/html; charset=utf-8".toMediaType()))
}
