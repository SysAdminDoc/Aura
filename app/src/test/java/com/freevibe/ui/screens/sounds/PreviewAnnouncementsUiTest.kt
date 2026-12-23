package com.freevibe.ui.screens.sounds

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import com.freevibe.service.AudioExportFormat
import com.freevibe.service.DeviceSound
import com.freevibe.ui.components.FEED_STATUS_TAG
import com.freevibe.ui.components.PREVIEW_STATUS_TAG
import com.freevibe.ui.components.STATUS_LINGER_MS
import com.freevibe.ui.qa.ProductionRouteScenario
import com.freevibe.ui.qa.ProductionRouteState
import com.freevibe.ui.screens.editor.SoundEditorScreen
import com.freevibe.ui.screens.editor.SoundEditorState
import com.freevibe.ui.screens.editor.SoundEditorViewModel
import com.freevibe.ui.theme.FreeVibeTheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the screens that play a preview tell TalkBack when one starts and stops. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PreviewAnnouncementsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val polite = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)
    private val nothingToSay = SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription)

    @Test
    fun `device sounds says which sound is playing and when it stops`() {
        val bell = DeviceSound(title = "Evening bell", uri = "content://media/internal/audio/media/7", builtIn = true)
        var previewing by mutableStateOf<String?>(null)
        show {
            DeviceSoundsContent(
                state = DeviceSoundsState(sounds = listOf(bell), loading = false),
                previewingUri = previewing,
                onSelect = {},
                onTogglePreview = {},
                onApply = {},
                onRestore = {},
                onRetry = {},
                onBack = {},
            )
        }

        assertReadsPlayback("Evening bell") { playing -> previewing = bell.uri.takeIf { playing } }
    }

    @Test
    fun `the sound editor says the sound is playing and when it stops`() {
        val state = MutableStateFlow(
            SoundEditorState(
                fileName = "Rain on glass",
                localFilePath = "file:///rain.wav",
                durationMs = 4_000,
                waveform = FloatArray(40) { 0.5f },
            ),
        )
        val editor = mockk<SoundEditorViewModel>(relaxed = true)
        every { editor.state } returns state
        every { editor.exportFormats } returns MutableStateFlow(AudioExportFormat.entries.toList())
        every { editor.canWriteSettings() } returns true
        val sounds = mockk<SoundsViewModel>(relaxed = true)
        every { sounds.selectedSound } returns MutableStateFlow(null)
        show { SoundEditorScreen(onBack = {}, recoveryViewModel = sounds, viewModel = editor) }

        assertReadsPlayback("Rain on glass") { playing -> state.value = state.value.copy(isPlaying = playing) }
    }

    @Test
    fun `the sounds feed says it has loaded, then has nothing more to say`() {
        show { ProductionRouteState(ProductionRouteScenario.SoundsFeedSuccess) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(FEED_STATUS_TAG).assert(polite)
            .assertContentDescriptionEquals(context.getString(R.string.a11y_sounds_loaded))
        composeRule.onNodeWithTag(PREVIEW_STATUS_TAG).assert(polite)
            .assertContentDescriptionEquals(context.getString(R.string.a11y_preview_playing_named, "Morning Melody Ringtone"))

        composeRule.mainClock.advanceTimeBy(STATUS_LINGER_MS + 100)

        composeRule.onNodeWithTag(FEED_STATUS_TAG).assert(polite).assert(nothingToSay)
    }

    private fun show(content: @Composable () -> Unit) {
        composeRule.setContent { FreeVibeTheme(darkTheme = true, dynamicColor = false) { content() } }
        composeRule.waitForIdle()
    }

    private fun assertReadsPlayback(name: String, setPlaying: (Boolean) -> Unit) {
        val status = composeRule.onNodeWithTag(PREVIEW_STATUS_TAG)
        status.assert(polite).assert(nothingToSay)
        // Under the top bar it would be covered, and Compose hides a covered node from TalkBack.
        val barBottom = composeRule.onNodeWithContentDescription(context.getString(R.string.common_back))
            .getUnclippedBoundsInRoot().bottom
        assertTrue("status at ${status.getUnclippedBoundsInRoot()}", status.getUnclippedBoundsInRoot().top >= barBottom)

        composeRule.runOnIdle { setPlaying(true) }
        status.assertContentDescriptionEquals(context.getString(R.string.a11y_preview_playing_named, name))

        composeRule.runOnIdle { setPlaying(false) }
        status.assertContentDescriptionEquals(context.getString(R.string.a11y_preview_stopped))

        composeRule.mainClock.advanceTimeBy(STATUS_LINGER_MS + 100)
        status.assert(nothingToSay)
    }
}
