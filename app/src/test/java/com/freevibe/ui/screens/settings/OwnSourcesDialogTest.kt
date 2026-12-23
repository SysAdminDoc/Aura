package com.freevibe.ui.screens.settings

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.OwnSourceAddress
import com.freevibe.data.repository.OwnSourceProblem
import com.freevibe.data.repository.OwnSourceStatus
import com.freevibe.ui.theme.FreeVibeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OwnSourcesDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val calls = mutableListOf<Any>()
    private val nas = OwnSource("nas", "https://nas.example.test/walls/", "matt")
    private val web = OwnSource("web", "https://web.example.test/list.json?key=1")

    @Test
    fun `each address shows its own last answer`() {
        show(
            listOf(nas, web),
            statuses = mapOf("nas" to OwnSourceStatus.Failed(OwnSourceProblem.SIGN_IN), "web" to OwnSourceStatus.Ready(12)),
        )

        composeRule.onNodeWithText("nas.example.test/walls").assertExists()
        composeRule.onNodeWithText("The server refused the login. Add the address again with the right user name and password.").assertExists()
        composeRule.onNodeWithText("web.example.test/list.json").assertExists()
        composeRule.onNodeWithText("12 pictures").assertExists()
        composeRule.onNode(isToggleable()).assertIsOn()
        composeRule.onNodeWithText("Check again").performClick()
        composeRule.onNodeWithContentDescription("Remove nas.example.test/walls").performScrollTo().performClick()

        assertEquals(listOf<Any>("check", nas), calls)
    }

    @Test
    fun `a paused list says so and offers no check`() {
        show(listOf(web), switchedOn = false, statuses = mapOf("web" to OwnSourceStatus.Ready(12)))

        composeRule.onNode(isToggleable()).assertIsOff().performClick()
        composeRule.onNodeWithText("Not checked while this is off").assertExists()
        composeRule.onNodeWithText("12 pictures").assertDoesNotExist()
        composeRule.onNodeWithText("Check again").assertDoesNotExist()
        assertEquals(listOf<Any>(true), calls)
    }

    @Test
    fun `an address Android keeps Aura from has an Allow button`() {
        show(listOf(nas), statuses = mapOf("nas" to OwnSourceStatus.Failed(OwnSourceProblem.LOCAL_NETWORK)))

        composeRule.onNodeWithText("Allow").performScrollTo().performClick()
        assertEquals(listOf<Any>("allow"), calls)
    }

    @Test
    fun `an http address is refused with the reason, and fixing it adds the login apart from the address`() {
        show(emptyList())
        composeRule.onNodeWithText("Add").assertIsNotEnabled()

        composeRule.onNodeWithText("Address").performTextInput("http://nas.example.test/")
        composeRule.onNodeWithText("Add").performScrollTo().performClick()
        composeRule.onNodeWithText("Aura only uses https addresses, so nobody on the way can read your login or pictures.").assertExists()
        assertTrue(calls.isEmpty())

        composeRule.onNodeWithText("http://nas.example.test/").performTextReplacement("https://matt:p4ss@nas.example.test/")
        composeRule.onNodeWithText("Add").performScrollTo().performClick()
        assertEquals(listOf<Any>(OwnSourceAddress.Usable("https://nas.example.test/", "matt", "p4ss")), calls)
    }

    @Test
    fun `a removed address can be brought back, and a password that wasn't kept is said by its field`() {
        show(emptyList(), removed = nas, saveFailed = true)

        composeRule.onNodeWithText("Your phone couldn't store the password safely, so the address wasn't added. Try again.").assertExists()
        composeRule.onNodeWithText("Removed nas.example.test/walls").assertExists()
        composeRule.onNodeWithText("Undo").performScrollTo().performClick()
        assertEquals(listOf<Any>("undo"), calls)
    }

    private fun show(
        sources: List<OwnSource>,
        switchedOn: Boolean = true,
        statuses: Map<String, OwnSourceStatus> = emptyMap(),
        removed: OwnSource? = null,
        saveFailed: Boolean = false,
    ) = composeRule.setContent {
        FreeVibeTheme(darkTheme = true) {
            OwnSourcesDialogContent(
                sources = sources,
                switchedOn = switchedOn,
                statuses = statuses,
                removedSource = removed,
                saveFailed = saveFailed,
                onSwitch = { calls += it },
                onAdd = { calls += it },
                onRemove = { calls += it },
                onUndo = { calls += "undo" },
                onCheck = { calls += "check" },
                onAllowLocalNetwork = { calls += "allow" },
                onDismiss = { calls += "close" },
            )
        }
    }
}
