package com.freevibe.data.repository

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import com.freevibe.data.model.DownloadEntity
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.service.MediaCopyStore
import com.freevibe.service.PreparedMediaCopy
import com.freevibe.service.ScriptedHttp
import com.freevibe.service.answer
import com.freevibe.service.bodyInterruptedBy
import com.freevibe.service.sha256File
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SoundEditorFileRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val server = ScriptedHttp()
    private val copies = mockk<MediaCopyStore>()
    private val cache = File(context.cacheDir, "audio_edit")

    @After
    fun tearDown() {
        cache.deleteRecursively()
    }

    @Test
    fun `a fetched sound is saved whole and reused the next time`(): Unit = runBlocking {
        server.enqueue { it.answer(200, SOUND) }
        val files = repository()

        val path = files.fetchSound(ADDRESS, "clip.mp3")
        val again = files.fetchSound(ADDRESS, "clip.mp3")

        assertEquals(File(cache, "clip.mp3").absolutePath, path)
        assertArrayEquals(SOUND, File(path).readBytes())
        assertEquals(path, again)
        assertEquals(1, server.requests.size)
        assertEquals(RequestPurpose.EDIT, server.requests.single().tag(RequestPurpose::class.java))
    }

    @Test
    fun `a server error names its code and leaves nothing to reuse`(): Unit = runBlocking {
        server.enqueue { it.answer(503) }

        val failure = runCatching { repository().fetchSound(ADDRESS, "clip.mp3") }.exceptionOrNull()

        assertEquals(context.getString(R.string.editor_sound_download_http, 503), failure?.message)
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `an empty answer is an error, not an empty sound`(): Unit = runBlocking {
        server.enqueue { it.answer(200) }

        val failure = runCatching { repository().fetchSound(ADDRESS, "clip.mp3") }.exceptionOrNull()

        assertEquals(context.getString(R.string.editor_sound_download_empty), failure?.message)
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `a sound that says it is over the limit is refused before it is read`(): Unit = runBlocking {
        server.enqueue { it.answer(200, SOUND, declaredLength = 200L * 1024 * 1024) }

        val failure = runCatching { repository().fetchSound(ADDRESS, "clip.mp3") }.exceptionOrNull()

        assertEquals(context.getString(R.string.editor_sound_too_large, 200), failure?.message)
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `leaving the editor closes the download and clears what it had written`(): Unit = runBlocking {
        lateinit var fetching: Job
        var closedAtOnce = false
        val stallingServer = Interceptor { chain ->
            val call = chain.call()
            val body = bodyInterruptedBy(SOUND) {
                fetching.cancel()
                closedAtOnce = call.isCanceled()
                // A socket fails its read once its call is cancelled.
                throw IOException("Canceled")
            }
            chain.request().answer(200, body)
        }
        val files = repository(OkHttpClient.Builder().addInterceptor(stallingServer).build())
        var failure: Throwable? = null

        fetching = launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
            failure = runCatching { files.fetchSound(ADDRESS, "clip.mp3") }.exceptionOrNull()
        }
        fetching.join()

        assertTrue("the request is closed as the editor is left", closedAtOnce)
        assertTrue("$failure", failure is CancellationException)
        assertTrue(cache.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `a sound the app already holds never reaches the web`(): Unit = runBlocking {
        val path = repository().fetchSound("rawresource:///${R.raw.aura_ringtone_crystal_chime}", "crystal_chime.mp3")

        assertEquals("ogg", File(path).extension)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `an imported file is copied in under its real format`(): Unit = runBlocking {
        val picked = File(context.filesDir, "My song!.bin").apply { writeBytes(chime()) }

        val path = repository().importSound(Uri.fromFile(picked))

        assertEquals(cache.absolutePath, File(path).parent)
        assertEquals("ogg", File(path).extension)
        assertArrayEquals(picked.readBytes(), File(path).readBytes())
        picked.delete()
    }

    @Test
    fun `an imported file that isn't audio is refused and leaves nothing behind`(): Unit = runBlocking {
        val picked = File(context.filesDir, "notes.txt").apply { writeText("not a sound") }

        val failure = runCatching { repository().importSound(Uri.fromFile(picked)) }.exceptionOrNull()

        assertNotNull(failure)
        assertTrue(cache.listFiles().orEmpty().isEmpty())
        picked.delete()
    }

    @Test
    fun `an edit of an unsaved sound is a temporary file`(): Unit = runBlocking {
        val input = workingFile("input.ogg")
        val rendered = workingFile("rendered.ogg")
        coEvery { copies.findOriginal(null, "") } returns (null to "")
        coEvery { copies.reusableCopy(null, any()) } returns null
        val files = repository()
        var keyedOn = ""

        val copy = files.prepareEditedCopy(
            inputPath = input.path,
            savedSoundId = null,
            originalLocator = "",
            extension = "ogg",
            optimizationKey = { hash -> "edit-$hash".also { keyedOn = hash } },
            render = { rendered.path },
        )

        assertEquals(EditedSoundCopy(rendered.path, temporary = true), copy)
        assertEquals(sha256File(input), keyedOn)
        files.deleteAfterUse(copy)
        assertFalse(rendered.exists())
    }

    @Test
    fun `an edit already made for a saved sound isn't rendered again`(): Unit = runBlocking {
        val input = workingFile("input.ogg")
        val kept = workingFile("kept.ogg")
        val original = mockk<DownloadEntity> {
            every { id } returns "saved"
            every { originalSha256 } returns sha256File(input)
        }
        coEvery { copies.findOriginal("saved", "") } returns (original to "")
        coEvery { copies.reusableCopy("saved", "edit") } returns PreparedMediaCopy(kept, mockk(), reused = true)
        val files = repository()

        val copy = files.prepareEditedCopy(
            inputPath = input.path,
            savedSoundId = "saved",
            originalLocator = "",
            extension = "ogg",
            optimizationKey = { "edit" },
            render = { error("rendered twice") },
        )

        assertEquals(EditedSoundCopy(kept.absolutePath, temporary = false), copy)
        files.deleteAfterUse(copy)
        assertTrue("a kept edit stays with its original", kept.exists())
        coVerify(exactly = 0) { copies.prepareCopy(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    private fun repository(client: OkHttpClient = server.client()) =
        SoundEditorFileRepository(context, client, copies)

    private fun workingFile(name: String): File {
        cache.mkdirs()
        return File(cache, name).apply { writeBytes(SOUND) }
    }

    private fun chime(): ByteArray =
        context.resources.openRawResource(R.raw.aura_ringtone_crystal_chime).use { it.readBytes() }

    private companion object {
        const val ADDRESS = "https://cdn.example.com/clip.mp3"
        val SOUND = ByteArray(12_000) { (it % 251).toByte() }
    }
}
