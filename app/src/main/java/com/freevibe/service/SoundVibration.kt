package com.freevibe.service

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.RequiresApi
import com.freevibe.data.local.PreferencesManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

/** Reach [intensity] and [sharpness], both 0 to 1, over [durationMs]. */
internal data class VibrationPoint(val intensity: Float, val sharpness: Float, val durationMs: Long)

/**
 * The patterns the sound editor offers. [id] is stored with a sound and travels in theme packs, so it never changes.
 *
 * Android gives an app no way to choose how the phone vibrates for a call, an alarm or another app's
 * notification, so Aura plays these itself while a sound previews.
 *
 * Each pattern ends still, so it can repeat, and no point is shorter than the 20 ms a phone may insist on.
 */
enum class SoundVibration(val id: String, internal val points: List<VibrationPoint>) {
    PULSE(
        "pulse",
        listOf(
            VibrationPoint(0.8f, 0.3f, 80),
            VibrationPoint(0.8f, 0.3f, 240),
            VibrationPoint(0f, 0.3f, 120),
            VibrationPoint(0f, 0.3f, 400),
        ),
    ),
    HEARTBEAT(
        "heartbeat",
        listOf(
            VibrationPoint(0.7f, 0.2f, 40),
            VibrationPoint(0f, 0.2f, 90),
            VibrationPoint(0f, 0.2f, 90),
            VibrationPoint(1f, 0.3f, 40),
            VibrationPoint(0f, 0.3f, 140),
            VibrationPoint(0f, 0.2f, 600),
        ),
    ),
    RISING(
        "rising",
        listOf(
            VibrationPoint(0.3f, 0.2f, 300),
            VibrationPoint(0.6f, 0.5f, 400),
            VibrationPoint(1f, 0.9f, 400),
            VibrationPoint(0f, 0.9f, 60),
            VibrationPoint(0f, 0.2f, 500),
        ),
    ),
    TRIPLE_TAP(
        "triple_tap",
        listOf(
            VibrationPoint(1f, 1f, 30),
            VibrationPoint(0f, 1f, 40),
            VibrationPoint(0f, 1f, 80),
            VibrationPoint(1f, 1f, 30),
            VibrationPoint(0f, 1f, 40),
            VibrationPoint(0f, 1f, 80),
            VibrationPoint(1f, 1f, 30),
            VibrationPoint(0f, 1f, 40),
            VibrationPoint(0f, 1f, 500),
        ),
    ),
    ;

    companion object {
        fun byId(id: String?): SoundVibration? = entries.firstOrNull { it.id == id }
    }
}

/** What this phone's motor can do with a [SoundVibration]. */
enum class VibrationSupport {
    /** Plays the pattern's own curve. */
    SMOOTH,

    /** Plays the pattern as a row of steps, see [vibrationSteps]. */
    STEPPED,
    NONE,
}

/** One stretch of a stepped waveform. [amplitude] runs from 0 (still) to 255. */
internal data class VibrationStep(val durationMs: Long, val amplitude: Int)

/** [points] as steps of at most [VIBRATION_STEP_MS], each at the strength halfway along the stretch it stands for. */
internal fun vibrationSteps(points: List<VibrationPoint>): List<VibrationStep> {
    var from = 0f
    return points.flatMap { point ->
        val start = from
        from = point.intensity
        val count = if (start == point.intensity) 1 else ((point.durationMs - 1) / VIBRATION_STEP_MS + 1).toInt()
        List(count) { index ->
            val halfway = (index + 0.5f) / count
            val stepStart = point.durationMs * index / count
            val stepEnd = point.durationMs * (index + 1) / count
            VibrationStep(
                durationMs = stepEnd - stepStart,
                amplitude = ((start + (point.intensity - start) * halfway) * 255f).roundToInt().coerceIn(0, 255),
            )
        }
    }
}

/** The key a sound's pattern is stored under. Android hands back one media sound under several spellings. */
internal fun soundVibrationKey(locator: String): String =
    if (locator.startsWith("content://")) canonicalSoundUri(locator) else locator

/** Pattern ids by [soundVibrationKey], oldest first. A list that can't be read counts as empty. */
internal fun parseSoundVibrations(json: String): Map<String, String> =
    if (json.isBlank()) {
        emptyMap()
    } else {
        runCatching { Json.decodeFromString<Map<String, String>>(json) }.getOrDefault(emptyMap())
    }

/** [json] with [patterns] stored by locator, dropping the oldest past [MAX_SOUND_VIBRATIONS]. A null id removes that sound's pattern. */
internal fun withSoundVibrations(json: String, patterns: Map<String, String?>): String {
    val stored = LinkedHashMap(parseSoundVibrations(json))
    patterns.forEach { (locator, id) ->
        val key = soundVibrationKey(locator)
        stored.remove(key)
        if (id != null && key.isNotBlank()) stored[key] = id
    }
    val kept = stored.entries.toList().takeLast(MAX_SOUND_VIBRATIONS).associate { it.key to it.value }
    return if (kept.isEmpty()) "" else Json.encodeToString(kept)
}

/** Remembers the vibration pattern picked for a sound, and plays it. */
@Singleton
class SoundVibrations @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: PreferencesManager,
) {
    private val vibrator: Vibrator? by lazy { context.getSystemService(Vibrator::class.java) }

    val support: VibrationSupport by lazy {
        val motor = vibrator
        when {
            motor == null || !motor.hasVibrator() -> VibrationSupport.NONE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && motor.areEnvelopeEffectsSupported() ->
                VibrationSupport.SMOOTH
            else -> VibrationSupport.STEPPED
        }
    }

    suspend fun patternFor(locator: String): SoundVibration? =
        SoundVibration.byId(parseSoundVibrations(prefs.soundVibrationsJson.first())[soundVibrationKey(locator)])

    suspend fun save(locator: String, vibration: SoundVibration?) =
        prefs.updateSoundVibrationsJson { withSoundVibrations(it, mapOf(locator to vibration?.id)) }

    /** Plays [vibration] in place of whatever is playing, until [stop] when [repeating]. */
    fun play(vibration: SoundVibration?, repeating: Boolean) {
        stop()
        if (vibration == null || support == VibrationSupport.NONE) return
        val effect = smoothEffect(vibration, repeating) ?: steppedEffect(vibration, repeating)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA))
        } else {
            vibrator?.vibrate(effect)
        }
    }

    fun stop() {
        if (support != VibrationSupport.NONE) vibrator?.cancel()
    }

    /** Null when the phone can't play curves, or its limits on them don't fit this one. */
    private fun smoothEffect(vibration: SoundVibration, repeating: Boolean): VibrationEffect? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && support == VibrationSupport.SMOOTH) {
            runCatching { envelopeEffect(vibration, repeating) }.getOrNull()
        } else {
            null
        }

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun envelopeEffect(vibration: SoundVibration, repeating: Boolean): VibrationEffect {
        val builder = VibrationEffect.BasicEnvelopeBuilder().setInitialSharpness(vibration.points.first().sharpness)
        vibration.points.forEach { builder.addControlPoint(it.intensity, it.sharpness, it.durationMs) }
        val effect = builder.build()
        return if (repeating) VibrationEffect.createRepeatingEffect(effect) else effect
    }

    private fun steppedEffect(vibration: SoundVibration, repeating: Boolean): VibrationEffect {
        val steps = vibrationSteps(vibration.points)
        return VibrationEffect.createWaveform(
            steps.map { it.durationMs }.toLongArray(),
            steps.map { it.amplitude }.toIntArray(),
            if (repeating) 0 else -1,
        )
    }
}

private const val VIBRATION_STEP_MS = 50L
private const val MAX_SOUND_VIBRATIONS = 500
