package com.freevibe.service

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.os.bundleOf
import com.freevibe.data.model.WallpaperTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What another app can and can't say to Aura through the versioned automation action. */
@RunWith(RobolectricTestRunner::class)
class ExternalAutomationRequestTest {

    @Test
    fun `every command in version 1 is understood`() {
        assertEquals(AutomationRequest.Rotate("next"), read("next"))
        assertEquals(AutomationRequest.Rotate("next", target = WallpaperTarget.HOME), read("next", TARGET to "home"))
        assertEquals(AutomationRequest.Rotate("next", target = WallpaperTarget.BOTH), read("next", TARGET to "both"))
        assertEquals(
            AutomationRequest.Rotate("collection", target = WallpaperTarget.LOCK, collectionId = 12L),
            read("collection", COLLECTION to 12L, TARGET to "lock"),
        )
        assertEquals(
            AutomationRequest.Rotate("reddit_preset", redditPresetId = "wallpaper-popular"),
            read("reddit_preset", PRESET to "wallpaper-popular"),
        )
        assertEquals(AutomationRequest.Pause, read("pause"))
        assertEquals(AutomationRequest.Resume, read("resume"))
    }

    @Test
    fun `numbers sent as text count, since that's all some automation apps can send`() {
        assertEquals(
            AutomationRequest.Rotate("collection", collectionId = 12L),
            parse(bundleOf(VERSION to "1", COMMAND to "collection", COLLECTION to "12")).request,
        )
        assertEquals(AutomationRequest.Rotate("collection", collectionId = 12L), read("collection", COLLECTION to 12))
    }

    @Test
    fun `an address, a path or anything else it doesn't know refuses the whole call`() {
        listOf(
            "url" to "https://example.test/a.jpg",
            "path" to "/sdcard/a.jpg",
            "com.freevibe.extra.API_KEY" to "secret",
            Intent.EXTRA_STREAM to Uri.parse("content://media/1"),
        ).forEach { assertInvalid(read("next", it, expectProblem = true)) }

        val versioned = Intent(TaskerActionReceiver.ACTION_AUTOMATION).putExtras(bundleOf(VERSION to 1, COMMAND to "next"))
        listOf(
            Intent(versioned).setData(Uri.parse("https://example.test/a.jpg")),
            Intent(versioned).setType("image/jpeg"),
            Intent(versioned).apply { clipData = ClipData.newPlainText("a", "https://example.test/a.jpg") },
        ).forEach { assertEquals("invalid_request", parseAutomationRequest(it).problem) }
    }

    @Test
    fun `an ID has one shape and one type`() {
        listOf<Any>(
            0L, -4L, 7.5f, true, "", "seven", "7 OR 1=1", "../7", "007", "99999999999999999999", "9".repeat(5_000), longArrayOf(7L),
        ).forEach { assertInvalid(read("collection", COLLECTION to it, expectProblem = true), it) }
        listOf<Any>("", "a b", "r/wallpapers", "https://reddit.com/r/a", "a".repeat(65), 1.5, arrayListOf("a")).forEach {
            assertInvalid(read("reddit_preset", PRESET to it, expectProblem = true), it)
        }
        listOf<Any>("", "HOME", "home,lock", 1).forEach { assertInvalid(read("next", TARGET to it, expectProblem = true), it) }
    }

    @Test
    fun `a command takes its own extras and no others`() {
        assertInvalid(read("collection", expectProblem = true))
        assertInvalid(read("reddit_preset", expectProblem = true))
        assertInvalid(read("next", COLLECTION to 7L, expectProblem = true))
        assertInvalid(read("collection", COLLECTION to 7L, PRESET to "a", expectProblem = true))
        assertInvalid(read("pause", TARGET to "home", expectProblem = true))
        assertInvalid(read("NEXT", expectProblem = true))
        assertInvalid(read("", expectProblem = true))
        assertEquals("invalid_request", parse(bundleOf(VERSION to 1)).problem)
        assertEquals("invalid_request", parseAutomationRequest(Intent(TaskerActionReceiver.ACTION_AUTOMATION)).problem)
    }

    @Test
    fun `a call for another version says so, whatever else it carries`() {
        listOf<Any>(0, 2, "2", "v1", 1.0).forEach {
            val parsed = parse(bundleOf(VERSION to it, COMMAND to "next", "com.freevibe.extra.FROM_V2" to true))
            assertNull(parsed.request)
            assertEquals("unsupported_version", parsed.problem)
        }
        assertEquals("unsupported_version", parse(bundleOf(COMMAND to "next")).problem)
    }

    @Test
    fun `the two older actions still mean the next wallpaper and read no extras`() {
        listOf(TaskerActionReceiver.ACTION_ROTATE_NOW, TaskerActionReceiver.ACTION_SHUFFLE_NOW).forEach { action ->
            val intent = Intent(action).putExtras(bundleOf(COLLECTION to 7L, TARGET to "home", "url" to "https://example.test"))
            assertEquals(AutomationRequest.Rotate(action), parseAutomationRequest(intent).request)
        }
    }

    private fun parse(extras: Bundle) =
        parseAutomationRequest(Intent(TaskerActionReceiver.ACTION_AUTOMATION).putExtras(extras))

    /** The request, or the problem's name when [expectProblem] is set. */
    private fun read(command: String, vararg extras: Pair<String, Any>, expectProblem: Boolean = false): Any? {
        val parsed = parse(bundleOf(VERSION to 1, COMMAND to command, *extras))
        return if (expectProblem) parsed.problem.also { assertNull(parsed.request) } else parsed.request
    }

    private fun assertInvalid(problem: Any?, value: Any? = null) =
        assertEquals("for $value", "invalid_request", problem)

    private companion object {
        const val VERSION = TaskerActionReceiver.EXTRA_API_VERSION
        const val COMMAND = TaskerActionReceiver.EXTRA_COMMAND
        const val TARGET = TaskerActionReceiver.EXTRA_TARGET
        const val COLLECTION = TaskerActionReceiver.EXTRA_COLLECTION_ID
        const val PRESET = TaskerActionReceiver.EXTRA_REDDIT_PRESET_ID
    }
}
