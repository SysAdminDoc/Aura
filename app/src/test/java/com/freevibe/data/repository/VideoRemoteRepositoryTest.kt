package com.freevibe.data.repository

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Videos tab's own requests against a client that answers from memory, or never answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VideoRemoteRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val requests = mutableListOf<Request>()

    /** Completed with the call a silent server is holding up. */
    private val waiting = CompletableDeferred<Call>()

    // Requests run outside the test's own coroutine, so a test that fails isn't left waiting on one.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() = scope.cancel()

    private fun repository(answer: Interceptor) =
        VideoRemoteRepository(context, OkHttpClient.Builder().addInterceptor(answer).build())

    private fun answering(code: Int, body: ByteArray, headers: Map<String, String> = emptyMap()) = repository { chain ->
        requests += chain.request()
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .body(body.toResponseBody(null))
            .build()
    }

    /** Like a socket, it fails the read it's holding up as soon as the call is cancelled. */
    private val silent get() = repository { chain ->
        waiting.complete(chain.call())
        val giveUpAt = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (System.nanoTime() < giveUpAt) {
            if (chain.call().isCanceled()) throw IOException("Canceled")
            Thread.sleep(5)
        }
        throw IOException("timed out")
    }

    /** Cancels [request] while the server is silent, and checks that the call goes with it. */
    private fun assertStopsWithItsCaller(request: suspend VideoRemoteRepository.() -> Any?) = runBlocking {
        val repository = silent
        val running = scope.async { repository.request() }
        val call = withTimeout(10_000) { waiting.await() }
        running.cancel()
        val outcome = withTimeoutOrNull(5_000) { runCatching { running.await() }.also { running.join() } }
        assertTrue("$outcome", outcome?.exceptionOrNull() is CancellationException)
        assertTrue("the request goes on after its caller has left", call.isCanceled())
    }

    @Test
    fun `a video is saved where it was asked for`() = runBlocking {
        val clip = ByteArray(200_000) { (it % 251).toByte() }
        val destination = File(folder.root, "videos/clip.mp4")

        answering(200, clip).downloadVideo(CLIP, destination)

        assertArrayEquals(clip, destination.readBytes())
    }

    @Test
    fun `a video the server won't give says which error it was and saves nothing`() = runBlocking {
        val destination = File(folder.root, "clip.mp4")

        val failure = runCatching { answering(404, ByteArray(10)).downloadVideo(CLIP, destination) }.exceptionOrNull()

        assertEquals(context.getString(R.string.download_failed_http, 404), failure?.message)
        assertFalse(destination.exists())
    }

    @Test
    fun `a download stops with its caller`() {
        val destination = File(folder.root, "clip.mp4")
        assertStopsWithItsCaller { downloadVideo(CLIP, destination) }
        assertFalse(destination.exists())
    }

    private companion object {
        const val CLIP = "https://videos.pexels.com/video-files/9/9-hd.mp4"
    }
}
