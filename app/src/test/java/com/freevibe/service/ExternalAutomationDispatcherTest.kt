package com.freevibe.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.core.os.bundleOf
import com.freevibe.ACTION_SHORTCUT_DOWNLOADS
import com.freevibe.ACTION_SHORTCUT_SEARCH
import com.freevibe.data.model.WallpaperTarget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Behavioural coverage for the shared automation entry point. Both exported
 * surfaces (activity + broadcast receiver) must produce identical accept/reject
 * results, identical diagnostics, and exactly one enqueue per accepted request.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExternalAutomationDispatcherTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private var enqueueCount = 0

    private var lastRotation: AutomationRequest.Rotate? = null

    private val countingEnqueue: (Context, AutomationRequest.Rotate) -> Unit = { _, request ->
        enqueueCount++
        lastRotation = request
    }

    @Before
    fun setUp() {
        enqueueCount = 0
        clearGateState()
    }

    @After
    fun tearDown() = clearGateState()

    private fun clearGateState() {
        context.getSharedPreferences("freevibe_external_automation", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun rotateIntent(callerPackage: String? = null): Intent =
        Intent(TaskerActionReceiver.ACTION_ROTATE_NOW).apply {
            if (callerPackage != null) {
                putExtra(ExternalAutomationGate.EXTRA_CALLER_PACKAGE, callerPackage)
            }
        }

    private fun dispatch(
        intent: Intent?,
        entryPoint: String,
        nowMs: Long,
    ) = ExternalAutomationDispatcher.dispatch(
        context = context,
        intent = intent,
        entryPoint = entryPoint,
        nowMs = nowMs,
        enqueueRotation = countingEnqueue,
    )

    @Test
    fun `activity launch enqueues nothing while automation is disabled`() {
        val decision = dispatch(
            rotateIntent(),
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 10_000L,
        )

        assertFalse(decision.accepted)
        assertEquals("disabled", decision.reason)
        assertEquals(0, enqueueCount)
    }

    @Test
    fun `receiver broadcast enqueues nothing while automation is disabled`() {
        val decision = dispatch(
            rotateIntent(),
            ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER,
            nowMs = 10_000L,
        )

        assertFalse(decision.accepted)
        assertEquals("disabled", decision.reason)
        assertEquals(0, enqueueCount)
    }

    @Test
    fun `enabled activity launch enqueues exactly once`() {
        ExternalAutomationGate.setEnabled(context, true)

        val decision = dispatch(
            rotateIntent(),
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 10_000L,
        )

        assertTrue(decision.accepted)
        assertEquals(1, enqueueCount)
    }

    @Test
    fun `activity relaunch inside the throttle window enqueues nothing`() {
        ExternalAutomationGate.setEnabled(context, true)

        // Cold start.
        dispatch(rotateIntent(), ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY, nowMs = 10_000L)
        // onNewIntent redelivery a second later — this is the bypass the gate closes.
        val second = dispatch(
            rotateIntent(),
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 11_000L,
        )

        assertFalse(second.accepted)
        assertEquals("rate_limited", second.reason)
        assertEquals(1, enqueueCount)
    }

    @Test
    fun `activity and receiver share one throttle budget`() {
        ExternalAutomationGate.setEnabled(context, true)

        dispatch(rotateIntent(), ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER, nowMs = 10_000L)
        val viaActivity = dispatch(
            rotateIntent(),
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 12_000L,
        )

        assertFalse(viaActivity.accepted)
        assertEquals("rate_limited", viaActivity.reason)
        assertEquals(1, enqueueCount)
    }

    @Test
    fun `both entry points record the same diagnostic fields`() {
        ExternalAutomationGate.setEnabled(context, true)

        dispatch(
            rotateIntent(callerPackage = "net.dinglisch.android.taskerm"),
            ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER,
            nowMs = 10_000L,
        )
        val fromReceiver = ExternalAutomationGate.readDiagnostics(context)

        clearGateState()
        ExternalAutomationGate.setEnabled(context, true)
        dispatch(
            rotateIntent(callerPackage = "net.dinglisch.android.taskerm"),
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 10_000L,
        )
        val fromActivity = ExternalAutomationGate.readDiagnostics(context)

        assertEquals(
            fromReceiver.copy(lastEntryPoint = ""),
            fromActivity.copy(lastEntryPoint = ""),
        )
        assertEquals(ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER, fromReceiver.lastEntryPoint)
        assertEquals(ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY, fromActivity.lastEntryPoint)
    }

    @Test
    fun `malformed caller package is not persisted`() {
        ExternalAutomationGate.setEnabled(context, true)

        dispatch(
            rotateIntent(callerPackage = "bad package\nname"),
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 10_000L,
        )

        assertEquals("", ExternalAutomationGate.readDiagnostics(context).lastCallerPackage)
    }

    @Test
    fun `ordinary launcher shortcuts never touch automation state`() {
        ExternalAutomationGate.setEnabled(context, true)

        listOf(ACTION_SHORTCUT_SEARCH, ACTION_SHORTCUT_DOWNLOADS, Intent.ACTION_MAIN).forEach { action ->
            val decision = dispatch(
                Intent(action),
                ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
                nowMs = 10_000L,
            )
            assertFalse(decision.accepted)
            assertEquals(ExternalAutomationDispatcher.REASON_NOT_AUTOMATION, decision.reason)
        }

        val decisionForNull = dispatch(
            null,
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            nowMs = 10_000L,
        )

        assertFalse(decisionForNull.accepted)
        assertEquals(0, enqueueCount)
        // No diagnostics were written, so the last action stays empty.
        assertEquals("", ExternalAutomationGate.readDiagnostics(context).lastAction)
    }

    @Test
    fun `unknown entry point tags are not persisted`() {
        ExternalAutomationGate.setEnabled(context, true)

        dispatch(rotateIntent(), entryPoint = "spoofed", nowMs = 10_000L)

        assertEquals("", ExternalAutomationGate.readDiagnostics(context).lastEntryPoint)
    }

    private fun automation(command: String, vararg extras: Pair<String, Any>) =
        Intent(TaskerActionReceiver.ACTION_AUTOMATION)
            .putExtras(
                bundleOf(
                    TaskerActionReceiver.EXTRA_API_VERSION to 1,
                    TaskerActionReceiver.EXTRA_COMMAND to command,
                    *extras,
                ),
            )

    private fun send(intent: Intent, nowMs: Long) =
        dispatch(intent, ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER, nowMs)

    @Test
    fun `a call that names a collection and a screen queues exactly that`() {
        ExternalAutomationGate.setEnabled(context, true)

        val decision = send(
            automation(
                "collection",
                TaskerActionReceiver.EXTRA_COLLECTION_ID to 7L,
                TaskerActionReceiver.EXTRA_TARGET to "lock",
            ),
            nowMs = 10_000L,
        )

        assertTrue(decision.accepted)
        assertEquals(1, enqueueCount)
        assertEquals(7L, lastRotation?.collectionId)
        assertEquals(WallpaperTarget.LOCK, lastRotation?.target)
    }

    @Test
    fun `disabled and malformed calls change nothing`() {
        val pause = automation("pause")
        val calls = listOf(
            automation("next"),
            pause,
            automation("next", "com.freevibe.extra.URL" to "https://example.test/a.jpg"),
        )
        calls.forEach { assertEquals("disabled", send(it, nowMs = 10_000L).reason) }

        ExternalAutomationGate.setEnabled(context, true)
        assertEquals("invalid_request", send(calls.last(), nowMs = 20_000L).reason)
        assertEquals("invalid_request", send(automation("community_vote"), nowMs = 20_001L).reason)

        assertEquals(0, enqueueCount)
        assertFalse(ExternalAutomationGate.isRotationPaused(context))
        assertTrue("a refused call doesn't use up the budget", send(automation("next"), nowMs = 20_002L).accepted)
    }

    @Test
    fun `pause and resume get through right after each other and after a rotation`() {
        ExternalAutomationGate.setEnabled(context, true)

        assertTrue(send(automation("next"), nowMs = 10_000L).accepted)
        assertTrue(send(automation("pause"), nowMs = 10_100L).accepted)
        assertTrue(ExternalAutomationGate.isRotationPaused(context))
        assertEquals("rate_limited", send(automation("pause"), nowMs = 10_200L).reason)

        assertTrue(send(automation("resume"), nowMs = 10_300L).accepted)
        assertFalse(ExternalAutomationGate.isRotationPaused(context))
        // The pause in between doesn't push the next rotation back.
        assertEquals("rate_limited", send(automation("next"), nowMs = 39_999L).reason)
        assertTrue(send(automation("next"), nowMs = 40_000L).accepted)
        assertEquals(2, enqueueCount)
    }

    @Test
    fun `turning automation off ends its pause`() {
        ExternalAutomationGate.setEnabled(context, true)
        send(automation("pause"), nowMs = 10_000L)

        ExternalAutomationGate.setEnabled(context, false)

        assertFalse(ExternalAutomationGate.isRotationPaused(context))
    }

    @Test
    fun `the log keeps the newest calls and counts a repeat once`() {
        ExternalAutomationGate.setEnabled(context, true)
        send(automation("next", ExternalAutomationGate.EXTRA_CALLER_PACKAGE to "com.example.tasks"), nowMs = 1_000L)
        repeat(50) { send(automation("nonsense"), nowMs = 2_000L + it) }

        val calls = ExternalAutomationGate.readDiagnostics(context).recentCalls

        assertEquals(
            listOf(
                ExternalAutomationCall(2_049L, TaskerActionReceiver.ACTION_AUTOMATION, "", "invalid_request"),
                ExternalAutomationCall(1_000L, "next", "com.example.tasks", "accepted"),
            ),
            calls,
        )

        repeat(30) { send(automation("next", ExternalAutomationGate.EXTRA_CALLER_PACKAGE to "com.example.a$it"), 100_000L * (it + 1)) }
        val kept = ExternalAutomationGate.readDiagnostics(context).recentCalls
        assertEquals(20, kept.size)
        assertEquals("com.example.a29", kept.first().callerPackage)
    }

    @Test
    fun `refused calls under any name don't push out the ones that were taken`() {
        ExternalAutomationGate.setEnabled(context, true)
        repeat(12) { send(automation("next", ExternalAutomationGate.EXTRA_CALLER_PACKAGE to "com.example.tasks$it"), 100_000L * (it + 1)) }
        repeat(15) { send(automation("nonsense", ExternalAutomationGate.EXTRA_CALLER_PACKAGE to "com.example.bad$it"), 2_000_000L + it) }
        ExternalAutomationGate.setEnabled(context, false)
        repeat(15) { send(automation("next", ExternalAutomationGate.EXTRA_CALLER_PACKAGE to "com.example.off$it"), 3_000_000L + it) }

        val calls = ExternalAutomationGate.readDiagnostics(context).recentCalls

        assertEquals((14 downTo 5).map { "com.example.off$it" }, calls.take(10).map { it.callerPackage })
        assertEquals((11 downTo 2).map { "com.example.tasks$it" }, calls.drop(10).map { it.callerPackage })
    }

    @Test
    fun `a clock set back doesn't lock automation out until it catches up`() {
        ExternalAutomationGate.setEnabled(context, true)
        send(rotateIntent(), nowMs = 90_000_000L)

        assertTrue(send(rotateIntent(), nowMs = 10_000L).accepted)
    }

    @Test
    fun `an ordered broadcast hears what came of it`() {
        val answer = mutableListOf<Pair<Int, String?>>()
        fun ask(intent: Intent) {
            context.sendOrderedBroadcast(
                intent.setClass(context, TaskerActionReceiver::class.java),
                null,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        answer += resultCode to resultData
                    }
                },
                null,
                0,
                null,
                null,
            )
            shadowOf(Looper.getMainLooper()).idle()
        }

        ask(automation("pause"))
        ExternalAutomationGate.setEnabled(context, true)
        ask(automation("pause"))
        ask(automation("pause", TaskerActionReceiver.EXTRA_TARGET to "home"))
        ask(automation("pause").putExtra(TaskerActionReceiver.EXTRA_API_VERSION, 2))

        assertEquals(
            listOf(
                TaskerActionReceiver.RESULT_DISABLED to "disabled",
                TaskerActionReceiver.RESULT_ACCEPTED to "accepted",
                TaskerActionReceiver.RESULT_INVALID_REQUEST to "invalid_request",
                TaskerActionReceiver.RESULT_UNSUPPORTED to "unsupported_version",
            ),
            answer,
        )
    }
}
