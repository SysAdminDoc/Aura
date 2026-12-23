package com.freevibe.service

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Vibrator
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentType
import com.freevibe.data.model.DownloadEntity
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SoundVibrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val motor = shadowOf(context.getSystemService(Vibrator::class.java))
    private val prefs = PreferencesManager(context)

    @Before
    fun noPatternsYet() = runTest { prefs.updateSoundVibrationsJson { "" } }

    @Test
    fun `every pattern is one Android's envelope builder takes and can repeat`() {
        assertEquals(SoundVibration.entries.size, SoundVibration.entries.map { it.id }.toSet().size)
        SoundVibration.entries.forEach { vibration ->
            assertEquals(vibration, SoundVibration.byId(vibration.id))
            assertTrue(vibration.id, vibration.points.all { it.intensity in 0f..1f && it.sharpness in 0f..1f })
            assertTrue(vibration.id, vibration.points.all { it.durationMs in 20L..1_000L })
            assertTrue(vibration.id, vibration.points.size <= 16)
            assertEquals(vibration.id, listOf(0f, 0f), vibration.points.takeLast(2).map { it.intensity })
            assertTrue(vibration.id, vibration.points.any { it.intensity >= 0.8f })
        }
        assertNull(SoundVibration.byId("from a newer Aura"))
    }

    @Test
    fun `steps follow the curve and take as long as it does`() {
        val steps = vibrationSteps(
            listOf(VibrationPoint(1f, 0f, 200), VibrationPoint(1f, 0f, 300), VibrationPoint(0f, 0f, 70), VibrationPoint(0f, 0f, 90)),
        )

        assertEquals(listOf(50L, 50L, 50L, 50L, 300L, 35L, 35L, 90L), steps.map { it.durationMs })
        assertEquals(listOf(32, 96, 159, 223, 255, 191, 64, 0), steps.map { it.amplitude })
        SoundVibration.entries.forEach { vibration ->
            assertEquals(vibration.id, vibration.points.sumOf { it.durationMs }, vibrationSteps(vibration.points).sumOf { it.durationMs })
        }
    }

    @Test
    fun `a sound's pattern is found again however Android spells its address`() = runTest {
        val vibrations = SoundVibrations(context, prefs)
        vibrations.save("content://media/external_primary/audio/media/7?title=Bell&canonical=1", SoundVibration.PULSE)
        vibrations.save("https://sounds.example/play?id=1", SoundVibration.RISING)

        assertEquals(SoundVibration.PULSE, vibrations.patternFor("content://media/external/audio/media/7"))
        assertEquals(SoundVibration.RISING, vibrations.patternFor("https://sounds.example/play?id=1"))
        // On the web the query can be the only thing that tells two sounds apart.
        assertNull(vibrations.patternFor("https://sounds.example/play?id=2"))

        vibrations.save("content://media/external/audio/media/7", null)

        assertNull(vibrations.patternFor("content://media/external_primary/audio/media/7"))
    }

    @Test
    fun `the list keeps the newest patterns and starts over when it can't be read`() {
        val full = withSoundVibrations("", (1..600).associate { "https://sounds.example/$it" to "pulse" })
        val again = withSoundVibrations(full, mapOf("https://sounds.example/101" to "rising"))

        assertEquals(500, parseSoundVibrations(full).size)
        assertEquals("https://sounds.example/101", parseSoundVibrations(full).keys.first())
        assertEquals("https://sounds.example/101", parseSoundVibrations(again).keys.last())
        assertEquals("""{"a":"pulse"}""", withSoundVibrations("[not a map", mapOf("a" to "pulse")))
        assertEquals("", withSoundVibrations("""{"a":"pulse"}""", mapOf("a" to null)))
    }

    @Test
    fun `a phone without smooth vibration gets the stepped pattern`() {
        motor.setHasVibrator(true)
        val vibrations = SoundVibrations(context, prefs)

        assertEquals(VibrationSupport.STEPPED, vibrations.support)
        vibrations.play(SoundVibration.HEARTBEAT, repeating = true)

        assertTrue(motor.isVibrating)
        assertEquals(0, motor.repeat)
        assertArrayEquals(vibrationSteps(SoundVibration.HEARTBEAT.points).map { it.durationMs }.toLongArray(), motor.pattern)

        vibrations.play(null, repeating = true)

        assertFalse(motor.isVibrating)
    }

    @Test
    fun `a phone without a motor is left alone`() {
        motor.setHasVibrator(false)
        val vibrations = SoundVibrations(context, prefs)

        assertEquals(VibrationSupport.NONE, vibrations.support)
        vibrations.play(SoundVibration.PULSE, repeating = false)

        assertFalse(motor.isVibrating)
    }

    @Test
    fun `setting a saved sound carries its pattern to the file the phone will use`() = runTest {
        val vibrations = SoundVibrations(context, prefs)
        vibrations.save("saved-7", SoundVibration.TRIPLE_TAP)
        val mediaCopyStore = mockk<MediaCopyStore>()
        coEvery { mediaCopyStore.findOriginal("saved-7", any()) } returns Pair(
            DownloadEntity(id = "saved-7", source = "LOCAL", type = "SOUND", localPath = PUBLISHED, originalMimeType = "audio/mpeg"),
            PUBLISHED,
        )
        val systemSounds = mockk<SystemSoundWriter>(relaxUnitFun = true)
        val applier = spyk(SoundApplier(context, mockk(), prefs, mediaCopyStore, mockk(), systemSounds))
        every { applier.canWriteSettings() } returns true

        val applied = applier.downloadAndApply("https://sounds.example/bell.mp3", "Bell", ContentType.RINGTONE, "saved-7")

        assertEquals(Uri.parse(PUBLISHED), applied.getOrThrow())
        assertEquals(SoundVibration.TRIPLE_TAP, vibrations.patternFor(PUBLISHED))
    }

    @Test
    fun `a sound saved for a contact carries its pattern to the new file`() = runTest {
        val vibrations = SoundVibrations(context, prefs)
        vibrations.save("saved-7", SoundVibration.TRIPLE_TAP)
        val media = Robolectric.setupContentProvider(DownloadManagerActiveTest.FakeMediaProvider::class.java, "media")
        val http = ScriptedHttp()
        http.enqueue { it.answer(200, "OggS".toByteArray() + ByteArray(60)) }
        val applier = SoundApplier(context, http.client(), prefs, mockk(), mockk(), mockk())

        val saved = applier.downloadOnly(
            "https://sounds.example/bell.ogg",
            "Bell",
            ContentType.RINGTONE,
            savedOriginalId = "saved-7",
        ).getOrThrow()

        assertEquals(setOf(saved), media.rows.keys.toSet())
        assertEquals(SoundVibration.TRIPLE_TAP, vibrations.patternFor(saved.toString()))
    }

    private companion object {
        const val PUBLISHED = "content://media/external/audio/media/42"
    }
}
