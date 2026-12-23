package com.freevibe.ui.screens.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import com.freevibe.service.SoundProfile
import com.freevibe.service.serializeProfiles
import com.freevibe.ui.theme.FreeVibeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A restored profile that lost a sound says so in the list and in its editor. The editor is shown on
 * its own: a text field inside a dialog window never comes to rest under Robolectric.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class SoundProfilesDialogUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val restored = SoundProfile(
        id = "night",
        name = "Night",
        notificationUri = "content://media/internal/audio/media/12",
        repick = setOf("RINGTONE"),
    )

    @Test
    fun `the list names the sound to pick again`() {
        var json by mutableStateOf(serializeProfiles(listOf(restored)))
        composeRule.setContent {
            FreeVibeTheme { SoundProfilesDialog(json, profilesEnabled = true, onSave = {}, onDismiss = {}, onFeedback = {}) }
        }
        val pickAgain = text(R.string.sound_profiles_row_repick, ringtone)
        composeRule.onNodeWithText(pickAgain).assertExists()

        json = serializeProfiles(listOf(restored.copy(repick = emptySet())))
        composeRule.onNodeWithText("Night").assertExists()
        composeRule.onNodeWithText(pickAgain).assertDoesNotExist()
    }

    @Test
    fun `the editor asks for another sound until it's cleared`() {
        var draft by mutableStateOf(restored)
        composeRule.setContent {
            FreeVibeTheme {
                SoundProfileEditor(
                    draft = draft,
                    isNew = false,
                    overlapping = emptyList(),
                    onChange = { draft = it },
                    onPickSound = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onNodeWithText(text(R.string.sound_profiles_sound_repick)).assertExists()

        composeRule.onNodeWithContentDescription(text(R.string.sound_profiles_clear_sound, ringtone)).performScrollTo().performClick()

        composeRule.onNodeWithText(text(R.string.sound_profiles_sound_repick)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.common_save)).assertIsEnabled()
        assertEquals(restored.copy(repick = emptySet()), draft)
    }

    private val ringtone: String get() = text(R.string.sound_shuffle_target_ringtone)

    private fun text(@StringRes id: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<Context>().getString(id, *args)
}
