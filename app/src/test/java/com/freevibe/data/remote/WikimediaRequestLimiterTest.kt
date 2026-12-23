package com.freevibe.data.remote

import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class WikimediaRequestLimiterTest {

    private val slots = Semaphore(MAX_WIKIMEDIA_REQUESTS, true)
    private val sent = CopyOnWriteArrayList<String>()
    private val client = OkHttpClient.Builder()
        .addInterceptor(WikimediaRequestLimiter(slots))
        .addInterceptor { chain ->
            val url = chain.request().url
            sent += url.encodedPath
            if (url.encodedPath == "/broken") throw IOException("no route")
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body("picture".toResponseBody())
                .build()
        }
        .build()

    private fun call(url: String): Call = client.newCall(Request.Builder().url(url).build())

    @Test
    fun `a fourth request waits until one of three has been read`() {
        val open = (1..3).map { call("https://upload.wikimedia.org/$it").execute() }
        val answered = CountDownLatch(1)
        call("https://commons.wikimedia.org/4").enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.use { answered.countDown() }
        })

        assertEquals("held back", false, answered.await(300, TimeUnit.MILLISECONDS))
        assertEquals(listOf("/1", "/2", "/3"), sent.toList())

        assertEquals("picture", open.first().body.string())
        assertTrue(answered.await(5, TimeUnit.SECONDS))
        open.forEach { it.close() }
        waitForAllSlots()
    }

    @Test
    fun `a slot comes back once, whether the answer is read, dropped or never comes`() {
        val read = call("https://upload.wikimedia.org/read").execute()
        assertEquals(MAX_WIKIMEDIA_REQUESTS - 1, slots.availablePermits())
        read.body.string()
        read.close()
        assertEquals(MAX_WIKIMEDIA_REQUESTS, slots.availablePermits())

        call("https://upload.wikimedia.org/dropped").execute().close()
        assertEquals(MAX_WIKIMEDIA_REQUESTS, slots.availablePermits())

        assertTrue(runCatching { call("https://upload.wikimedia.org/broken").execute() }.exceptionOrNull() is IOException)
        assertEquals(MAX_WIKIMEDIA_REQUESTS, slots.availablePermits())
    }

    @Test
    fun `a cancelled request gives up its place in line`() {
        slots.acquire(MAX_WIKIMEDIA_REQUESTS)
        val failure = AtomicReference<IOException>()
        val failed = CountDownLatch(1)
        val waiting = call("https://upload.wikimedia.org/scrolled-past")
        waiting.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                failure.set(e)
                failed.countDown()
            }

            override fun onResponse(call: Call, response: Response) = response.close()
        })
        waiting.cancel()

        assertTrue(failed.await(5, TimeUnit.SECONDS))
        assertTrue(sent.isEmpty())
        slots.release(MAX_WIKIMEDIA_REQUESTS)
        assertEquals(MAX_WIKIMEDIA_REQUESTS, slots.availablePermits())
    }

    @Test
    fun `other hosts aren't counted`() {
        slots.acquire(MAX_WIKIMEDIA_REQUESTS)

        call("https://wallhaven.cc/api").execute().use { assertEquals(200, it.code) }
        call("https://notwikimedia.org/api").execute().use { assertEquals(200, it.code) }
    }

    private fun waitForAllSlots() {
        assertTrue(slots.tryAcquire(MAX_WIKIMEDIA_REQUESTS, 5, TimeUnit.SECONDS))
        slots.release(MAX_WIKIMEDIA_REQUESTS)
    }
}
