package com.freevibe.ui.screens.sounds

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Sound
import com.freevibe.data.model.stableKey
import com.freevibe.service.AudioPlaybackManager
import com.freevibe.service.DeviceSound
import com.freevibe.service.DeviceSoundCatalog
import com.freevibe.service.SoundVibration
import com.freevibe.service.SoundVibrations
import com.freevibe.service.SystemSoundWriter
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceSoundsVibrationTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a sound's own pattern plays for as long as its preview does`() {
        val playingId = MutableStateFlow<String?>(null)
        val isPlaying = MutableStateFlow(false)
        val playback = mockk<AudioPlaybackManager>()
        every { playback.currentSoundId } returns playingId
        every { playback.isPlaying } returns isPlaying
        val catalog = mockk<DeviceSoundCatalog>()
        coEvery { catalog.list(any()) } returns Result.success(listOf(DeviceSound("Bell", BELL, builtIn = false)))
        val systemSounds = mockk<SystemSoundWriter>()
        every { systemSounds.current(any()) } returns null
        val prefs = mockk<PreferencesManager>()
        every { prefs.systemSoundOriginal(any()) } returns flowOf("")
        val vibrations = mockk<SoundVibrations>(relaxUnitFun = true)
        coEvery { vibrations.patternFor(BELL) } returns SoundVibration.HEARTBEAT
        DeviceSoundsViewModel(catalog, systemSounds, mockk(), playback, prefs, mockk(), vibrations)

        playingId.value =
            Sound(id = BELL, source = ContentSource.LOCAL, name = "Bell", previewUrl = BELL, downloadUrl = BELL).stableKey()
        isPlaying.value = true

        verify(exactly = 1) { vibrations.play(SoundVibration.HEARTBEAT, repeating = true) }

        isPlaying.value = false

        verify(exactly = 2) { vibrations.play(null, repeating = true) }
    }

    private companion object {
        const val BELL = "content://media/external/audio/media/42"
    }
}
