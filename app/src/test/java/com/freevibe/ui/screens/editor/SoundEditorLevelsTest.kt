package com.freevibe.ui.screens.editor

import android.app.Application
import android.content.Context
import android.media.MediaFormat
import android.net.Uri
import android.os.Looper
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.repository.EditedSoundCopy
import com.freevibe.data.repository.SoundEditorFileRepository
import com.freevibe.service.AudioExportFormat
import com.freevibe.service.AudioLevelMeter
import com.freevibe.service.AudioLevelReader
import com.freevibe.service.AudioLevels
import com.freevibe.service.AudioTrimmer
import com.freevibe.service.LOUDNESS_TARGET_LUFS
import com.freevibe.service.SoundApplier
import com.freevibe.service.SoundVibration
import com.freevibe.service.SoundVibrations
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** A quiet tone that starts after two seconds of digital silence, the way the editor and its export see it. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SoundEditorLevelsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sound = quietToneAfterSilence()
    private val state = SoundEditorState(
        localFilePath = PATH,
        durationMs = LENGTH_MS,
        trimEndMs = LENGTH_MS,
        levels = levelsOf(sound),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ShadowMediaExtractor.addTrack(
            DataSource.toDataSource(PATH),
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_RAW, RATE, 1).apply {
                setLong(MediaFormat.KEY_DURATION, LENGTH_MS * 1_000L)
            },
            sound.array(),
        )
        ShadowMediaCodec.addDecoder(
            MediaFormat.MIMETYPE_AUDIO_RAW,
            ShadowMediaCodec.CodecConfig(BUFFER_BYTES, BUFFER_BYTES) { input, output -> output.put(input) },
        )
    }

    @After
    fun tearDown() {
        ShadowMediaCodec.clearCodecs()
        ShadowMediaExtractor.reset()
        Dispatchers.resetMain()
    }

    @Test
    fun `both changes are off until someone turns them on`() {
        assertFalse(state.trimLeadingSilence)
        assertFalse(state.normalizeLoudness)
        assertEquals(0L, state.exportStartMs)
        assertNull(state.loudnessChange)
    }

    @Test
    fun `the length and the start shown are the ones the export gets`() {
        val trimmed = state.copy(trimLeadingSilence = true)

        assertTrue("starts at ${trimmed.exportStartMs}", trimmed.exportStartMs in 2_000L..2_001L)
        assertEquals(trimmed.trimEndMs - trimmed.exportStartMs, trimmed.trimDurationMs)
        assertEquals(trimmed.exportStartMs / LENGTH_MS.toFloat(), trimmed.exportStartFraction, 0.0001f)
    }

    @Test
    fun `skipping the silence shortens fades that no longer fit`() {
        val fades = state.copy(fadeInMs = 2_400L, fadeOutMs = 2_400L, trimLeadingSilence = true).withFadesThatFit()

        assertTrue("${fades.fadeInMs}", fades.fadeInMs in 1_499L..1_500L)
        assertEquals(fades.fadeInMs, fades.fadeOutMs)
    }

    @Test
    fun `a lossless cut leaves the silence and the level alone`() {
        val lossless = state.copy(losslessCut = true, trimLeadingSilence = true, normalizeLoudness = true)

        assertEquals(0L, lossless.exportStartMs)
        assertNull(lossless.loudnessChange)
        assertTrue(state.canUseLosslessCut)
        assertFalse(state.copy(trimLeadingSilence = true).canUseLosslessCut)
        assertFalse(state.copy(normalizeLoudness = true).canUseLosslessCut)
    }

    @Test
    fun `undo turns a lossless cut off only when what it brings back needs a new encode`() = runBlocking {
        val editorFiles = mockk<SoundEditorFileRepository>(relaxUnitFun = true)
        coEvery { editorFiles.importSound(any()) } returns PATH
        val trimmer = mockk<AudioTrimmer>()
        every { trimmer.availableExportFormats() } returns AudioExportFormat.entries.toList()
        val vibrations = SoundVibrations(context, PreferencesManager(context))
        val viewModel = SoundEditorViewModel(context, editorFiles, mockk(), trimmer, AudioLevelReader(), mockk(), vibrations)
        viewModel.loadFromLocalUri(Uri.parse("content://sounds/quiet"))
        viewModel.awaitState { it.levels != null }

        listOf<Pair<String, (Boolean) -> Unit>>(
            "skip silence" to viewModel::setTrimLeadingSilence,
            "even loudness" to viewModel::setNormalizeLoudness,
            "fade in" to { on -> viewModel.setFadeIn(if (on) 500L else 0L) },
        ).forEach { (name, change) ->
            change(true)
            viewModel.saveUndo()
            change(false)
            viewModel.setLosslessCut(true)
            assertTrue(name, viewModel.state.value.losslessCut)

            viewModel.undo()

            assertFalse("$name is back, so the export has to encode", viewModel.state.value.losslessCut)
            change(false)
        }

        viewModel.setLosslessCut(true)
        viewModel.saveUndo()
        viewModel.setTrimEndMs(3_000L)
        viewModel.undo()
        assertEquals(LENGTH_MS, viewModel.state.value.trimEndMs)
        assertTrue("moving the end back changes nothing about it", viewModel.state.value.losslessCut)
    }

    @Test
    fun `the reader measures the decoded sound`() = runBlocking {
        val levels = AudioLevelReader().read(PATH, waveformSamples = 200)!!

        assertTrue(levels.firstAudibleMs(0L, LENGTH_MS) in 2_000L..2_001L)
        assertEquals(state.levels!!.loudnessChange(0L, LENGTH_MS)!!.gainDb, levels.loudnessChange(0L, LENGTH_MS)!!.gainDb, 0.01f)
        assertTrue(levels.waveform.take(80).all { it == 0f })
        assertTrue(levels.waveform.drop(81).all { it > 0f })
    }

    @Test
    fun `a file this phone can't decode has no levels`() = runBlocking {
        assertNull(AudioLevelReader().read("C:/cache/missing.wav", waveformSamples = 200))
    }

    @Test
    fun `the export is asked for exactly what the editor shows`() = runBlocking {
        val editorFiles = mockk<SoundEditorFileRepository>(relaxUnitFun = true)
        coEvery { editorFiles.importSound(any()) } returns PATH
        coEvery { editorFiles.prepareEditedCopy(any(), any(), any(), any(), any(), any()) } coAnswers {
            EditedSoundCopy(arg<suspend () -> String>(5).invoke(), temporary = true)
        }
        val trimmer = mockk<AudioTrimmer>()
        every { trimmer.availableExportFormats() } returns AudioExportFormat.entries.toList()
        val startMs = slot<Long>()
        val gainDb = slot<Float>()
        coEvery {
            trimmer.trim(
                any(), capture(startMs), any(), any(), any(), any(), any(), any(), capture(gainDb), any(), any(), any(),
            )
        } returns Result.success("C:/cache/out.m4a")
        val applier = mockk<SoundApplier>()
        coEvery { applier.exportFromLocalFile(any(), any()) } returns Result.success(Uri.parse(EXPORTED))
        val vibrations = SoundVibrations(context, PreferencesManager(context))
        val viewModel = SoundEditorViewModel(context, editorFiles, applier, trimmer, AudioLevelReader(), mockk(), vibrations)
        viewModel.loadFromLocalUri(Uri.parse("content://sounds/quiet"))
        viewModel.awaitState { it.levels != null }

        viewModel.setTrimLeadingSilence(true)
        viewModel.setNormalizeLoudness(true)
        viewModel.setVibration(SoundVibration.RISING)
        viewModel.exportTrimmed()
        val shown = viewModel.awaitState { it.success != null }

        assertEquals(shown.exportStartMs, startMs.captured)
        assertTrue("${startMs.captured}", startMs.captured in 2_000L..2_001L)
        assertEquals(shown.loudnessChange!!.gainDb, gainDb.captured, 0f)
        assertEquals("a -40 dBFS tone reads -43 LUFS", LOUDNESS_TARGET_LUFS + 43f, gainDb.captured, 0.2f)
        coVerify(exactly = 1) { applier.exportFromLocalFile("C:/cache/out.m4a", any()) }
        assertEquals("the export keeps the pattern", SoundVibration.RISING, vibrations.patternFor(EXPORTED))
    }

    @Test
    fun `a pattern stays with its sound and plays while the preview does`() = runBlocking {
        val editorFiles = mockk<SoundEditorFileRepository>(relaxUnitFun = true)
        coEvery { editorFiles.importSound(any()) } returns PATH
        val trimmer = mockk<AudioTrimmer>()
        every { trimmer.availableExportFormats() } returns AudioExportFormat.entries.toList()
        val vibrations = SoundVibrations(context, PreferencesManager(context))
        vibrations.save("content://sounds/other", null)
        vibrations.save("content://sounds/quiet", null)
        val motor = shadowOf(context.getSystemService(Vibrator::class.java))
        motor.setHasVibrator(true)
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(PATH), ShadowMediaPlayer.MediaInfo(LENGTH_MS.toInt(), 0))
        fun editor() = SoundEditorViewModel(context, editorFiles, mockk(), trimmer, AudioLevelReader(), mockk(), vibrations)
        val viewModel = editor()
        viewModel.loadFromLocalUri(Uri.parse("content://sounds/quiet"))
        assertNull(viewModel.awaitState { it.levels != null }.vibration)

        viewModel.setVibration(SoundVibration.HEARTBEAT)

        assertTrue("picking one plays it", motor.isVibrating)
        assertEquals("but only once", -1, motor.repeat)

        viewModel.togglePlayback()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(viewModel.state.value.isPlaying)
        assertEquals("it repeats under the preview", 0, motor.repeat)

        viewModel.togglePlayback()

        assertFalse(motor.isVibrating)
        withTimeout(30_000L) { while (vibrations.patternFor("content://sounds/quiet") == null) delay(10) }
        viewModel.loadFromLocalUri(Uri.parse("content://sounds/other"))
        assertNull(viewModel.awaitState { it.levels != null }.vibration)
        val reopened = editor()
        reopened.loadFromLocalUri(Uri.parse("content://sounds/quiet"))
        assertEquals(SoundVibration.HEARTBEAT, reopened.awaitState { it.levels != null }.vibration)
    }

    private suspend fun SoundEditorViewModel.awaitState(wanted: (SoundEditorState) -> Boolean): SoundEditorState =
        withTimeout(30_000L) { state.first { wanted(it) || it.error != null } }.also { assertNull(it.error) }

    private fun levelsOf(pcm: ByteBuffer): AudioLevels =
        AudioLevelMeter(RATE, 1, LENGTH_MS * RATE / 1_000L, waveformSamples = 200)
            .apply { add(pcm.duplicate(), floatSamples = false) }
            .finish()!!

    private fun quietToneAfterSilence(): ByteBuffer {
        val frames = (LENGTH_MS * RATE / 1_000L).toInt()
        val pcm = ByteBuffer.allocate(frames * Short.SIZE_BYTES).order(ByteOrder.nativeOrder())
        for (index in 0 until frames) {
            val level = if (index < 2 * RATE) 0.0 else sin(2.0 * PI * 997.0 * index / RATE) * 0.01
            pcm.putShort((level * Short.MAX_VALUE).roundToInt().toShort())
        }
        pcm.flip()
        return pcm
    }

    private companion object {
        const val PATH = "C:/cache/quiet.wav"
        const val EXPORTED = "content://media/external/audio/media/77"
        const val RATE = 44_100
        const val LENGTH_MS = 5_000L
        const val BUFFER_BYTES = 1 shl 16
    }
}
