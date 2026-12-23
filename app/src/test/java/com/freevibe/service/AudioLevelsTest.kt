package com.freevibe.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

class AudioLevelsTest {

    @Test
    fun `two seconds of digital silence end where the sound starts`() {
        val levels = measure(ShortArray(2 * RATE) + tone(seconds = 3, peak = 0.5f))

        val start = levels.firstAudibleMs(0L, 5_000L)

        // The tone's own first samples are under the silence level for a fraction of a millisecond.
        assertTrue("starts at $start", start in 2_000L..2_001L)
        assertTrue(levels.waveform.take(WAVEFORM / 5).all { it == 0f })
    }

    @Test
    fun `the start only moves out of a silence it's in`() {
        val levels = measure(tone(seconds = 1, peak = 0.5f) + ShortArray(RATE) + tone(seconds = 1, peak = 0.5f))

        assertEquals("a sound that starts at once stays put", 0L, levels.firstAudibleMs(0L, 3_000L))
        assertTrue(levels.firstAudibleMs(1_500L, 3_000L) in 2_000L..2_001L)
        assertEquals("a selection that is all silence is left alone", 1_200L, levels.firstAudibleMs(1_200L, 1_900L))
    }

    @Test
    fun `noise under the silence level counts as silence and a quiet sound doesn't`() {
        val hiss = noise(seconds = 1, peak = decibelsToGain(-56f))
        val whisper = tone(seconds = 1, peak = decibelsToGain(-40f))

        assertTrue(measure(hiss + whisper).firstAudibleMs(0L, 2_000L) in 999L..1_001L)
        assertEquals(0L, measure(whisper).firstAudibleMs(0L, 1_000L))
    }

    /** BS.1770's own check: a full scale 997 Hz tone in one channel reads -3.01 LUFS. */
    @Test
    fun `loudness reads what the standard says it should at every common rate`() {
        for (rate in listOf(22_050, 44_100, 48_000)) {
            val levels = measure(tone(seconds = 5, peak = 0.1f, rate = rate, hertz = 997.0), rate = rate)

            val change = levels.loudnessChange(0L, 5_000L)!!

            // -3.01 - 20 dB for the peak, brought to the target.
            assertEquals("$rate Hz", LOUDNESS_TARGET_LUFS + 23.01f, change.gainDb, 0.1f)
            assertTrue("$rate Hz", change.reachesTarget)
        }
    }

    @Test
    fun `silence around a sound doesn't make it read quieter`() {
        val sound = noise(seconds = 4, peak = 0.1f)

        val alone = measure(sound).loudnessChange(0L, 4_000L)!!
        val padded = measure(ShortArray(4 * RATE) + sound).loudnessChange(0L, 8_000L)!!

        assertEquals(alone.gainDb, padded.gainDb, 0.5f)
    }

    @Test
    fun `a quiet sound lands on the target`() {
        val quiet = tone(seconds = 4, peak = 0.05f)
        val change = measure(quiet).loudnessChange(0L, 4_000L)!!

        val exported = export(quiet, change.gainDb)

        assertTrue(change.reachesTarget)
        val left = measure(exported).loudnessChange(0L, 4_000L)!!.gainDb
        assertEquals("the export is within 0.5 LU of the target", 0f, left, 0.5f)
    }

    @Test
    fun `a sound with sharp peaks stops short of the target rather than clip`() {
        val spiky = tone(seconds = 4, peak = 0.02f).also { samples ->
            for (index in samples.indices step RATE / 4) samples[index] = (0.6f * Short.MAX_VALUE).roundToInt().toShort()
        }
        val change = measure(spiky).loudnessChange(0L, 4_000L)!!

        val exported = export(spiky, change.gainDb)

        assertFalse(change.reachesTarget)
        val peakDbfs = 20f * log10(exported.maxOf { abs(it.toInt()) } / 32_768f)
        assertEquals("the peak ends just under the ceiling", LOUDNESS_PEAK_CEILING_DBFS, peakDbfs, 0.05f)
    }

    @Test
    fun `a sound already louder than the target is turned down to it`() {
        val change = measure(tone(seconds = 4, peak = 0.9f)).loudnessChange(0L, 4_000L)!!

        assertTrue(change.reachesTarget)
        assertTrue("${change.gainDb}", change.gainDb < -5f)
    }

    @Test
    fun `silence has no loudness to change`() {
        assertNull(measure(ShortArray(RATE)).loudnessChange(0L, 1_000L))
        assertNull(AudioLevelMeter(RATE, 1, 0L, WAVEFORM).finish())
    }

    @Test
    fun `float and stereo audio read the same as 16-bit mono`() {
        val samples = tone(seconds = 2, peak = 0.25f)
        val stereo = ByteBuffer.allocate(samples.size * 2 * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
        samples.forEach { sample -> repeat(2) { stereo.putFloat(sample / 32_768f) } }
        stereo.flip()

        val levels = AudioLevelMeter(RATE, 2, samples.size.toLong(), WAVEFORM)
            .apply { add(stereo, floatSamples = true) }
            .finish()!!

        val mono = measure(samples)
        assertTrue(mono.waveform.indices.all { abs(mono.waveform[it] - levels.waveform[it]) < 0.0001f })
        // Two channels playing the same thing carry twice the energy.
        assertEquals(
            mono.loudnessChange(0L, 2_000L)!!.gainDb - 3.01f,
            levels.loudnessChange(0L, 2_000L)!!.gainDb,
            0.05f,
        )
    }

    private fun measure(samples: ShortArray, rate: Int = RATE): AudioLevels {
        val meter = AudioLevelMeter(rate, 1, samples.size.toLong(), WAVEFORM)
        // Buffers arrive in odd sizes, so nothing may depend on where one ends.
        samples.toList().chunked(1_153).forEach { meter.add(pcm(it.toShortArray()), floatSamples = false) }
        return meter.finish()!!
    }

    private fun export(samples: ShortArray, gainDb: Float): ShortArray {
        val processor = PcmFadeAudioProcessor(
            durationMs = samples.size * 1_000L / RATE,
            fadeInMs = 0L,
            fadeOutMs = 0L,
            fadeCurve = AudioFadeCurve.LINEAR,
            level = decibelsToGain(gainDb),
        )
        processor.configure(AudioProcessor.AudioFormat(RATE, 1, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertTrue("a level change alone has to switch the processor on", processor.isActive)
        processor.queueInput(pcm(samples))
        val output = processor.output.order(ByteOrder.nativeOrder()).asShortBuffer()
        return ShortArray(output.remaining()).also(output::get)
    }

    private fun pcm(samples: ShortArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * Short.SIZE_BYTES).order(ByteOrder.nativeOrder()).apply {
            asShortBuffer().put(samples)
        }

    private fun tone(seconds: Int, peak: Float, rate: Int = RATE, hertz: Double = 997.0) =
        ShortArray(seconds * rate) { index ->
            (sin(2.0 * PI * hertz * index / rate) * peak * Short.MAX_VALUE).roundToInt().toShort()
        }

    private fun noise(seconds: Int, peak: Float): ShortArray {
        val random = Random(7)
        return ShortArray(seconds * RATE) { ((random.nextFloat() * 2f - 1f) * peak * Short.MAX_VALUE).roundToInt().toShort() }
    }

    private companion object {
        const val RATE = 44_100
        const val WAVEFORM = 200
    }
}
