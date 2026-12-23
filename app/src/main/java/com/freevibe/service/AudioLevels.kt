package com.freevibe.service

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.freevibe.util.rethrowIfCancelled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

/** What a normalised sound is brought to, measured the way ITU-R BS.1770 does it. */
internal const val LOUDNESS_TARGET_LUFS = -14f

/** A normalised sound's highest sample stays under this, so making it louder can't clip it. */
internal const val LOUDNESS_PEAK_CEILING_DBFS = -1f

private const val SILENCE_PEAK_DBFS = -50f
private const val MIN_SILENCE_MS = 20
private const val STEPS_PER_SECOND = 10
private const val STEPS_PER_LOUDNESS_BLOCK = 4
private const val LOUDNESS_OFFSET_DB = -0.691
private const val ABSOLUTE_GATE_LUFS = -70.0
private const val RELATIVE_GATE_LU = 10.0
private const val CODEC_WAIT_US = 10_000L
private const val MEASURE_LIMIT_MS = 120_000L
private const val TAG = "AudioLevels"

internal fun decibelsToGain(decibels: Float): Float = 10f.pow(decibels / 20f)

/** How far a stretch has to move to reach [LOUDNESS_TARGET_LUFS], or as near as its peaks allow. */
data class LoudnessChange(val gainDb: Float, val reachesTarget: Boolean)

/** One decode of a whole sound, kept as what the editor asks about it: where it's silent and how loud it is. */
class AudioLevels internal constructor(
    /** The highest sample in each slice of the sound, 0 to 1. */
    val waveform: FloatArray,
    private val sampleRate: Int,
    /** Start and end frames of each silent stretch, one pair after another. */
    private val silences: LongArray,
    private val stepEnergy: FloatArray,
    private val stepPeak: FloatArray,
) {
    /** The first millisecond of [startMs]..[endMs] with something to hear, or [startMs] when it's all silent. */
    fun firstAudibleMs(startMs: Long, endMs: Long): Long {
        val startFrame = startMs * sampleRate / 1_000L
        for (index in silences.indices step 2) {
            if (startFrame < silences[index]) break
            if (startFrame < silences[index + 1]) {
                // Rounded down, so the first sound itself is never cut.
                val audibleMs = silences[index + 1] * 1_000L / sampleRate
                return if (audibleMs < endMs) max(audibleMs, startMs) else startMs
            }
        }
        return startMs
    }

    /** Null when the stretch has nothing loud enough to measure. */
    fun loudnessChange(startMs: Long, endMs: Long): LoudnessChange? {
        val steps = stepsBetween(startMs, endMs)
        val loudness = loudnessLufs(steps) ?: return null
        val peakDbfs = 20f * log10(steps.maxOf { stepPeak[it] })
        val wanted = LOUDNESS_TARGET_LUFS - loudness
        val allowed = LOUDNESS_PEAK_CEILING_DBFS - peakDbfs
        return LoudnessChange(gainDb = min(wanted, allowed), reachesTarget = wanted <= allowed)
    }

    private fun stepsBetween(startMs: Long, endMs: Long): IntRange {
        val last = stepEnergy.lastIndex
        val first = (startMs * STEPS_PER_SECOND / 1_000L).toInt().coerceIn(0, last)
        val end = ((endMs * STEPS_PER_SECOND - 1L) / 1_000L).toInt().coerceIn(first, last)
        return first..end
    }

    private fun loudnessLufs(steps: IntRange): Float? {
        val blockSteps = min(STEPS_PER_LOUDNESS_BLOCK, steps.count())
        val blocks = (steps.first..steps.last - blockSteps + 1)
            .map { first -> (first until first + blockSteps).sumOf { stepEnergy[it].toDouble() } / blockSteps }
            .filter { energyToLufs(it) > ABSOLUTE_GATE_LUFS }
        if (blocks.isEmpty()) return null
        val gate = energyToLufs(blocks.average()) - RELATIVE_GATE_LU
        return energyToLufs(blocks.filter { energyToLufs(it) > gate }.average()).toFloat()
    }

    private fun energyToLufs(energy: Double): Double =
        if (energy > 0.0) LOUDNESS_OFFSET_DB + 10.0 * log10(energy) else Double.NEGATIVE_INFINITY
}

/** Builds [AudioLevels] from decoded audio, a buffer at a time. */
internal class AudioLevelMeter(
    private val sampleRate: Int,
    private val channelCount: Int,
    private val expectedFrames: Long,
    waveformSamples: Int,
) {
    private val weighting = KWeighting(sampleRate, channelCount)
    private val waveform = FloatArray(waveformSamples)
    private val silencePeak = decibelsToGain(SILENCE_PEAK_DBFS)
    private val minSilentFrames = sampleRate * MIN_SILENCE_MS / 1_000
    private val framesPerStep = sampleRate / STEPS_PER_SECOND
    private val silences = ArrayList<Long>()
    private val stepEnergy = ArrayList<Float>()
    private val stepPeak = ArrayList<Float>()
    private var frame = 0L
    private var silentSince = 0L
    private var energy = 0.0
    private var peak = 0f
    private var framesInStep = 0

    /** Takes the interleaved frames left in [buffer]. */
    fun add(buffer: ByteBuffer, floatSamples: Boolean) {
        val pcm = buffer.order(ByteOrder.nativeOrder())
        val bytesPerFrame = channelCount * if (floatSamples) Float.SIZE_BYTES else Short.SIZE_BYTES
        repeat(pcm.remaining() / bytesPerFrame) {
            addFrame { if (floatSamples) pcm.getFloat() else pcm.getShort() / PCM16_FULL_SCALE }
        }
    }

    fun addSilence(frames: Long) {
        for (index in 0 until frames) addFrame { 0f }
    }

    /** Null when no audio came through. */
    fun finish(): AudioLevels? {
        if (frame == 0L) return null
        endSilenceAt(frame)
        if (framesInStep > 0) endStep()
        return AudioLevels(waveform, sampleRate, silences.toLongArray(), stepEnergy.toFloatArray(), stepPeak.toFloatArray())
    }

    private inline fun addFrame(nextSample: () -> Float) {
        var framePeak = 0f
        for (channel in 0 until channelCount) {
            val sample = nextSample()
            framePeak = max(framePeak, abs(sample))
            val weighted = weighting.filter(channel, sample.toDouble())
            energy += weighted * weighted
        }
        val slice = (frame * waveform.size / expectedFrames.coerceAtLeast(1L)).toInt().coerceAtMost(waveform.lastIndex)
        waveform[slice] = max(waveform[slice], min(framePeak, 1f))
        peak = max(peak, framePeak)
        if (framePeak >= silencePeak) {
            endSilenceAt(frame)
            silentSince = frame + 1L
        }
        frame++
        if (++framesInStep == framesPerStep) endStep()
    }

    private fun endSilenceAt(end: Long) {
        if (end - silentSince < minSilentFrames) return
        silences += silentSince
        silences += end
    }

    private fun endStep() {
        stepEnergy += (energy / framesInStep).toFloat()
        stepPeak += peak
        energy = 0.0
        peak = 0f
        framesInStep = 0
    }

    private companion object {
        const val PCM16_FULL_SCALE = 32_768f
    }
}

/**
 * BS.1770's two filters, a lift above about 1.7 kHz and a cut below about 40 Hz, which make a level
 * reading follow how loud a sound seems. The published figures are for 48 kHz only, so each is worked
 * out here for the rate at hand.
 */
private class KWeighting(sampleRate: Int, channelCount: Int) {
    private val shelf: Biquad
    private val highPass: Biquad
    private val shelfState = DoubleArray(channelCount * 2)
    private val highPassState = DoubleArray(channelCount * 2)

    init {
        val shelfK = tan(PI * 1_681.974450955533 / sampleRate)
        val shelfQ = 0.7071752369554196
        val high = 10.0.pow(3.999843853973347 / 20.0)
        val band = high.pow(0.4996667741545416)
        val shelfScale = 1.0 + shelfK / shelfQ + shelfK * shelfK
        shelf = Biquad(
            b0 = (high + band * shelfK / shelfQ + shelfK * shelfK) / shelfScale,
            b1 = 2.0 * (shelfK * shelfK - high) / shelfScale,
            b2 = (high - band * shelfK / shelfQ + shelfK * shelfK) / shelfScale,
            a1 = 2.0 * (shelfK * shelfK - 1.0) / shelfScale,
            a2 = (1.0 - shelfK / shelfQ + shelfK * shelfK) / shelfScale,
        )
        val passK = tan(PI * 38.13547087602444 / sampleRate)
        val passQ = 0.5003270373238773
        val passScale = 1.0 + passK / passQ + passK * passK
        highPass = Biquad(
            b0 = 1.0,
            b1 = -2.0,
            b2 = 1.0,
            a1 = 2.0 * (passK * passK - 1.0) / passScale,
            a2 = (1.0 - passK / passQ + passK * passK) / passScale,
        )
    }

    fun filter(channel: Int, sample: Double): Double =
        highPass.filter(highPassState, channel, shelf.filter(shelfState, channel, sample))

    private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        fun filter(state: DoubleArray, channel: Int, input: Double): Double {
            val first = channel * 2
            val output = b0 * input + state[first]
            state[first] = b1 * input - a1 * output + state[first + 1]
            state[first + 1] = b2 * input - a2 * output
            return output
        }
    }
}

@Singleton
class AudioLevelReader @Inject constructor() {
    /** Decodes the sound at [path] from end to end. Null when this phone can't decode it. */
    suspend fun read(path: String, waveformSamples: Int): AudioLevels? = withContext(Dispatchers.Default) {
        try {
            withTimeoutOrNull(MEASURE_LIMIT_MS) { decode(path, waveformSamples) { ensureActive() } }
        } catch (e: Exception) {
            e.rethrowIfCancelled()
            Log.w(TAG, "Levels unavailable: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun decode(path: String, waveformSamples: Int, beforeEachBuffer: () -> Unit): AudioLevels? {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            val mimeType = checkNotNull(input.getString(MediaFormat.KEY_MIME))
            // An export counts an MP3's time from its first frame, encoder delay included.
            if (mimeType == MediaFormat.MIMETYPE_AUDIO_MPEG) input.setInteger(ENCODER_DELAY_KEY, 0)
            val durationUs = if (input.containsKey(MediaFormat.KEY_DURATION)) input.getLong(MediaFormat.KEY_DURATION) else 0L
            val firstSampleUs = extractor.sampleTime.coerceAtLeast(0L)

            val codec = MediaCodec.createDecoderByType(mimeType).also { decoder = it }
            codec.configure(input, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var meter: AudioLevelMeter? = null
            var floatSamples = false
            var inputEnded = false
            var outputEnded = false
            while (!outputEnded) {
                beforeEachBuffer()
                if (!inputEnded) inputEnded = queueNextPacket(extractor, codec)
                val index = codec.dequeueOutputBuffer(info, CODEC_WAIT_US)
                if (index < 0) continue
                if (info.size > 0) {
                    val target = meter ?: codec.outputFormat.let { output ->
                        floatSamples = output.hasFloatSamples()
                        val sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        AudioLevelMeter(
                            sampleRate = sampleRate,
                            channelCount = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                            expectedFrames = durationUs * sampleRate / 1_000_000L,
                            waveformSamples = waveformSamples,
                        ).also {
                            it.addSilence(firstSampleUs * sampleRate / 1_000_000L)
                            meter = it
                        }
                    }
                    val decoded = checkNotNull(codec.getOutputBuffer(index))
                    decoded.position(info.offset).limit(info.offset + info.size)
                    target.add(decoded, floatSamples)
                }
                codec.releaseOutputBuffer(index, false)
                outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            }
            return meter?.finish()
        } finally {
            try { decoder?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
        }
    }

    /** Returns true once the end of the file has been handed over. */
    private fun queueNextPacket(extractor: MediaExtractor, codec: MediaCodec): Boolean {
        val index = codec.dequeueInputBuffer(CODEC_WAIT_US)
        if (index < 0) return false
        val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(index)), 0)
        if (size < 0) {
            codec.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
        extractor.advance()
        return false
    }

    private fun MediaFormat.hasFloatSamples(): Boolean {
        val encoding = if (containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        check(encoding == AudioFormat.ENCODING_PCM_16BIT || encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            "Unsupported PCM encoding"
        }
        return encoding == AudioFormat.ENCODING_PCM_FLOAT
    }
}
