package com.freevibe.service

import android.content.Context
import com.freevibe.R
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Sound
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** What happens when YouTube stops serving a link it handed out. */
class RefusedStreamTest {

    private val context = mockk<Context> { every { getString(R.string.youtube_stream_refused) } returns HINT }
    private val asked = mutableListOf<String>()
    private var newLinks = 0

    private suspend fun fetch(another: String?, vararg answers: Pair<String, Result<String>>) =
        fetchYouTubeStream(context, FIRST, { newLinks++; another }) { url ->
            asked += url
            answers.toMap().getValue(url)
        }

    @Test
    fun `a refused link is replaced once and the new one is used`() = runTest {
        for (status in listOf(403, 410)) {
            asked.clear()
            newLinks = 0

            val result = fetch(SECOND, FIRST to refused(status), SECOND to Result.success("saved"))

            assertEquals("HTTP $status", "saved", result.getOrThrow())
            assertEquals(listOf(FIRST, SECOND), asked)
            assertEquals(1, newLinks)
        }
    }

    @Test
    fun `a second refusal points at the extractor instead of asking again`() = runTest {
        val result = fetch(SECOND, FIRST to refused(403), SECOND to refused(403))

        assertTrue(result.exceptionOrNull() is YouTubeStreamRefusedException)
        assertEquals(HINT, result.exceptionOrNull()?.message)
        assertEquals(listOf(FIRST, SECOND), asked)
        assertEquals(1, newLinks)
    }

    @Test
    fun `no new link points at the extractor too`() = runTest {
        for (none in listOf(null, "")) {
            assertEquals(HINT, fetch(none, FIRST to refused(403)).exceptionOrNull()?.message)
        }
        assertEquals(listOf(FIRST, FIRST), asked)
    }

    @Test
    fun `any other failure is passed on as it was, before and after a new link`() = runTest {
        val offline = IOException("offline")
        assertSame(offline, fetch(SECOND, FIRST to Result.failure(offline)).exceptionOrNull())
        assertEquals("another link can't help with that", 0, newLinks)

        assertSame(offline, fetch(SECOND, FIRST to refused(403), SECOND to Result.failure(offline)).exceptionOrNull())
    }

    @Test
    fun `only a refusal counts as one, however deep it sits`() {
        assertTrue(HttpStatusException(403).isRefusedLink())
        assertTrue(IOException("wrapped", RuntimeException(HttpStatusException(410, "Gone"))).isRefusedLink())
        assertFalse(HttpStatusException(404).isRefusedLink())
        assertFalse(HttpStatusException(503).isRefusedLink())
        assertFalse(IOException("Download failed: HTTP 403").isRefusedLink())
    }

    @Test
    fun `only a YouTube sound asks for another link`() = runTest {
        val resolver = mockk<SoundUrlResolver>()
        coEvery { resolver.resolve(any(), linkRefused = true) } returns SECOND
        val refusal = HttpStatusException(403)
        val answers: suspend (String) -> Result<String> = {
            if (it == FIRST) Result.failure(refusal) else Result.success(it)
        }

        assertEquals(SECOND, resolver.fetch(context, sound(ContentSource.YOUTUBE), FIRST, answers).getOrThrow())
        assertSame(refusal, resolver.fetch(context, sound(ContentSource.FREESOUND), FIRST, answers).exceptionOrNull())
        coVerify(exactly = 1) { resolver.resolve(any(), any()) }
    }

    private fun refused(status: Int) = Result.failure<String>(HttpStatusException(status))

    private fun sound(source: ContentSource) = Sound(
        id = "s1",
        source = source,
        name = "Focus Loop",
        previewUrl = "",
        downloadUrl = "",
    )

    private companion object {
        const val FIRST = "https://rr1.example.test/videoplayback?itag=140"
        const val SECOND = "https://rr2.example.test/videoplayback?itag=251"
        const val HINT = "Try updating the YouTube extractor"
    }
}
