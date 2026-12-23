package com.freevibe.data.repository

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.OwnSource
import com.freevibe.data.remote.OwnSourceAuthInterceptor
import com.freevibe.service.SourceMetrics
import io.mockk.every
import io.mockk.mockk
import java.net.InetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Where an added address sends Aura on to, over real connections. OkHttp follows redirects below its interceptors. */
class OwnSourceRedirectTest {

    private val secure = MockWebServer()
    private val plain = MockWebServer()
    private val login = Credentials.basic("matt", "p4ss", Charsets.UTF_8)
    private lateinit var source: OwnSource
    private lateinit var repository: OwnSourceRepository

    @Before
    fun setUp() {
        val certificate = HeldCertificate.Builder()
            .addSubjectAlternativeName(NAS)
            .addSubjectAlternativeName(ELSEWHERE)
            .build()
        val loopback = InetAddress.getLoopbackAddress()
        // So every request names its host in a header.
        secure.protocols = listOf(Protocol.HTTP_1_1)
        secure.useHttps(HandshakeCertificates.Builder().heldCertificate(certificate).build().sslSocketFactory())
        secure.start(loopback, 0)
        plain.start(loopback, 0)

        source = OwnSource("nas", "https://$NAS:${secure.port}/walls/", "matt")
        val prefs = mockk<PreferencesManager> {
            every { ownSources } returns flowOf(listOf(source))
            every { ownSourcesEnabled } returns flowOf(true)
            every { ownSourcePassword("nas") } returns "p4ss"
        }
        val trusted = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        val client = OkHttpClient.Builder()
            .dns(object : Dns {
                override fun lookup(hostname: String) = listOf(loopback)
            })
            .sslSocketFactory(trusted.sslSocketFactory(), trusted.trustManager)
            .addInterceptor(OwnSourceAuthInterceptor(prefs))
            .build()
        repository = OwnSourceRepository(mockk(), client, prefs, SourceMetrics(), Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        secure.close()
        plain.close()
    }

    @Test
    fun `an https address that sends Aura on to http stops there`() = runBlocking {
        secure.enqueue(sendOnTo("http://$NAS:${plain.port}/walls/"))
        plain.enqueue(picture())

        val answer = repository.check(listOf(source)).single()

        assertEquals(OwnSourceProblem.CLEARTEXT, (answer.exceptionOrNull() as OwnSourceException).problem)
        assertEquals(0, plain.requestCount)
    }

    @Test
    fun `the login stays behind when an address sends Aura on to another host`() = runBlocking {
        val elsewhere = "https://$ELSEWHERE:${secure.port}/1.jpg"
        secure.enqueue(sendOnTo(elsewhere))
        secure.enqueue(picture())

        assertEquals(elsewhere, repository.getWallpapers().items.single().fullUrl)

        assertEquals(login, secure.takeRequest().headers["Authorization"])
        val second = secure.takeRequest()
        assertEquals(ELSEWHERE, second.headers["Host"]?.substringBefore(':'))
        assertNull(second.headers["Authorization"])
    }

    @Test
    fun `the login goes along to another page of the same server`() = runBlocking {
        secure.enqueue(sendOnTo("/pictures/today.jpg"))
        secure.enqueue(picture())

        assertEquals(
            "https://$NAS:${secure.port}/pictures/today.jpg",
            repository.getWallpapers().items.single().fullUrl,
        )

        assertEquals(listOf(login, login), List(2) { secure.takeRequest().headers["Authorization"] })
    }

    private fun sendOnTo(address: String) = MockResponse.Builder().code(302).addHeader("Location", address).build()

    private fun picture() = MockResponse.Builder().addHeader("Content-Type", "image/jpeg").body("jpeg").build()

    private companion object {
        const val NAS = "nas.example.test"
        const val ELSEWHERE = "cdn.example.test"
    }
}
