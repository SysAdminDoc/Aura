package com.freevibe.service

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Calls Aura from outside: `am broadcast` runs as the shell user, which holds none of Aura's
 * permissions and shares nothing with it, the same footing as any other app on the phone. Only
 * pause and resume go through, so no wallpaper changes.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class ExternalAutomationInstrumentedTest {

    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var wasEnabled = false
    private var wasPaused = false

    @Before
    fun setUp() {
        val before = ExternalAutomationGate.readDiagnostics(context)
        wasEnabled = before.enabled
        wasPaused = before.rotationPaused
        ExternalAutomationGate.setRotationPaused(context, false)
    }

    @After
    fun tearDown() {
        ExternalAutomationGate.setEnabled(context, wasEnabled)
        ExternalAutomationGate.setRotationPaused(context, wasPaused)
    }

    @Test
    fun anotherAppChangesNothingWhileAutomationIsOff() {
        ExternalAutomationGate.setEnabled(context, false)

        assertAnswer(TaskerActionReceiver.RESULT_DISABLED, "disabled", send("pause"))

        assertFalse(ExternalAutomationGate.isRotationPaused(context))
    }

    @Test
    fun anotherAppIsRefusedAnythingOutsideTheContract() {
        ExternalAutomationGate.setEnabled(context, true)

        listOf(
            "--es com.freevibe.extra.URL https://example.test/a.jpg",
            "--es ${TaskerActionReceiver.EXTRA_TARGET} /sdcard/a.jpg",
            "-d https://example.test/a.jpg",
        ).forEach { assertAnswer(TaskerActionReceiver.RESULT_INVALID_REQUEST, "invalid_request", send("next", it)) }
        assertAnswer(TaskerActionReceiver.RESULT_INVALID_REQUEST, "invalid_request", send("community_vote"))
        assertAnswer(TaskerActionReceiver.RESULT_UNSUPPORTED, "unsupported_version", send("pause", version = 2))

        assertFalse(ExternalAutomationGate.isRotationPaused(context))
    }

    @Test
    fun anotherAppPausesAndResumesOnceAllowed() {
        ExternalAutomationGate.setEnabled(context, true)

        assertAnswer(TaskerActionReceiver.RESULT_ACCEPTED, "accepted", send("pause"))
        assertTrue(ExternalAutomationGate.isRotationPaused(context))
        assertAnswer(TaskerActionReceiver.RESULT_RATE_LIMITED, "rate_limited", send("pause"))

        assertAnswer(TaskerActionReceiver.RESULT_ACCEPTED, "accepted", send("resume"))
        assertFalse(ExternalAutomationGate.isRotationPaused(context))
        assertEquals("resume", ExternalAutomationGate.readDiagnostics(context).recentCalls.first().action)
    }

    private fun send(command: String, extra: String = "", version: Int = 1): String {
        val shell = "am broadcast -n ${context.packageName}/${TaskerActionReceiver::class.java.name}" +
            " -a ${TaskerActionReceiver.ACTION_AUTOMATION}" +
            " --ei ${TaskerActionReceiver.EXTRA_API_VERSION} $version" +
            " --es ${TaskerActionReceiver.EXTRA_COMMAND} $command $extra"
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(shell)
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
    }

    private fun assertAnswer(code: Int, reason: String, output: String) =
        assertTrue(output, output.contains("result=$code, data=\"$reason\""))
}
