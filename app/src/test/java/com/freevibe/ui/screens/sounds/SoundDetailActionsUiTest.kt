package com.freevibe.ui.screens.sounds

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.freevibe.R
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Sound
import com.freevibe.ui.LargeTextHost
import com.freevibe.ui.clippingProblem
import com.freevibe.ui.hasTextLayout
import com.freevibe.ui.textLayoutOrNull
import com.freevibe.ui.unclippedBounds
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Trim, Contact, Save and Share on the sound detail screen, at the widths where they stop fitting one row. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class SoundDetailActionsUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val labels: List<String>
        get() = listOf(
            R.string.sound_detail_trim,
            R.string.sound_detail_contact,
            R.string.sound_detail_save,
            R.string.common_share,
        ).map(context::getString)

    @Test
    @Config(sdk = [35], qualifiers = "w600dp-h960dp-xhdpi")
    fun `a wide window keeps the four actions in one row`() {
        showDetail(width = 600.dp, fontScale = 1f)

        assertEquals("tops of $labels", 1, rowTops().size)
        assertLabelsAreWhole()
    }

    @Test
    fun `the actions stack at 320 dp`() {
        showDetail(width = 320.dp, fontScale = 1f)

        assertTrue("tops of $labels are ${rowTops()}", rowTops().size > 1)
        assertLabelsAreWhole()
    }

    @Test
    fun `the actions stack at 200 percent text`() {
        showDetail(width = 411.dp, fontScale = 2f)

        assertTrue("tops of $labels are ${rowTops()}", rowTops().size > 1)
        assertLabelsAreWhole()
    }

    @Test
    fun `200 percent text at 320 dp gives every action its own row`() {
        showDetail(width = 320.dp, fontScale = 2f)

        assertEquals("tops of $labels", labels.size, rowTops().size)
        assertLabelsAreWhole()
    }

    private fun showDetail(width: Dp, fontScale: Float) {
        val sound = Sound(
            id = "sound_1",
            source = ContentSource.FREESOUND,
            name = "Morning bell",
            previewUrl = "https://example.com/preview.mp3",
            downloadUrl = "https://example.com/download.mp3",
            license = "CC0",
            sourcePageUrl = "https://example.com/source",
            uploaderName = "uploader",
        )
        val viewModel = mockk<SoundsViewModel>(relaxed = true)
        every { viewModel.state } returns MutableStateFlow(SoundsUiState())
        every { viewModel.selectedSound } returns MutableStateFlow(sound)
        every { viewModel.autoPreview } returns MutableStateFlow(false)
        every { viewModel.playbackProgress } returns MutableStateFlow(0f)
        every { viewModel.isFavorite(any()) } returns flowOf(false)
        every { viewModel.canWriteSettings() } returns true
        coEvery { viewModel.loadSimilar(any()) } returns emptyList()
        composeRule.setContent {
            LargeTextHost(fontScale = fontScale, width = width, height = 2_000.dp) {
                SoundDetailScreen(soundId = sound.id, onBack = {}, viewModel = viewModel)
            }
        }
        composeRule.waitForIdle()
    }

    private fun action(label: String): SemanticsNode =
        composeRule.onNode(hasText(label) and hasClickAction()).fetchSemanticsNode("no $label action")

    private fun rowTops(): Set<Float> = labels.map { action(it).unclippedBounds().top }.toSet()

    private fun assertLabelsAreWhole() = labels.forEach { label ->
        val text = composeRule.onNode(hasText(label) and hasTextLayout, useUnmergedTree = true).fetchSemanticsNode("no $label text")
        assertNull(label, text.textLayoutOrNull()!!.clippingProblem())
    }
}
