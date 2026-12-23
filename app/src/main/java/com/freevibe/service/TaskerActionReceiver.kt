package com.freevibe.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Broadcast receiver exposing Aura's rotation actions to external automation
 * tools (Tasker, MacroDroid, adb shell, Termux scripts).
 *
 * ROADMAP L-2 minimum: just the actions that already exist as in-app behaviour.
 * Adding/firing custom Aura intents from Tasker is a one-line "Send Intent"
 * action - no Tasker plugin SDK integration needed.
 *
 * Public contract (treat as semver-stable):
 * - `com.freevibe.action.ROTATE_NOW` - enqueue a one-shot wallpaper rotation
 *   that respects the user's existing rotation source + target prefs.
 * - `com.freevibe.action.SHUFFLE_NOW` - alias for ROTATE_NOW.
 * - `com.freevibe.action.AUTOMATION` - the versioned action: a command, and the few extras that
 *   command takes. See [parseAutomationRequest] and docs/external-automation.md.
 * - Optional extra `com.freevibe.extra.CALLER_PACKAGE` records the automation
 *   app package for diagnostics. Android does not expose a trusted broadcast
 *   sender package to manifest receivers, so this is informational only.
 *
 * An ordered broadcast gets one of the `RESULT_` codes back, with the reason as its data.
 *
 * All of them are receiver-exported so external apps can send them. They do
 * not require an Aura permission, but Aura ignores them until the user enables
 * external automation in Settings. Rotation still runs through
 * `AutoWallpaperWorker`, so charging, Wi-Fi, idle, battery, Doze, and
 * WorkManager quota can defer the final wallpaper change.
 *
 * Example Tasker action:
 *
 * ```
 * Send Intent -> Action: com.freevibe.action.ROTATE_NOW
 *               Target: Broadcast Receiver
 *               Package: com.freevibe
 * ```
 */
class TaskerActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val decision = ExternalAutomationDispatcher.dispatch(
            context = context,
            intent = intent,
            entryPoint = ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER,
        )
        if (isOrderedBroadcast) setResult(resultCodeFor(decision.reason), decision.reason, null)
    }

    companion object {
        const val ACTION_ROTATE_NOW = "com.freevibe.action.ROTATE_NOW"
        const val ACTION_SHUFFLE_NOW = "com.freevibe.action.SHUFFLE_NOW"
        const val ACTION_AUTOMATION = "com.freevibe.action.AUTOMATION"

        /** The version of [ACTION_AUTOMATION]'s extras. Only a change that breaks callers raises it. */
        const val API_VERSION = 1
        const val EXTRA_API_VERSION = "com.freevibe.extra.API_VERSION"
        const val EXTRA_COMMAND = "com.freevibe.extra.COMMAND"
        const val EXTRA_TARGET = "com.freevibe.extra.TARGET"
        const val EXTRA_COLLECTION_ID = "com.freevibe.extra.COLLECTION_ID"
        const val EXTRA_REDDIT_PRESET_ID = "com.freevibe.extra.REDDIT_PRESET_ID"

        /** 0 is what a broadcast nobody answered comes back with, so Aura never uses it. */
        const val RESULT_ACCEPTED = 1
        const val RESULT_DISABLED = 2
        const val RESULT_RATE_LIMITED = 3
        const val RESULT_INVALID_REQUEST = 4
        const val RESULT_UNSUPPORTED = 5

        internal fun resultCodeFor(reason: String): Int = when (reason) {
            ExternalAutomationGate.REASON_ACCEPTED -> RESULT_ACCEPTED
            ExternalAutomationGate.REASON_DISABLED -> RESULT_DISABLED
            ExternalAutomationGate.REASON_RATE_LIMITED -> RESULT_RATE_LIMITED
            ExternalAutomationGate.REASON_INVALID_REQUEST -> RESULT_INVALID_REQUEST
            else -> RESULT_UNSUPPORTED
        }
    }
}
