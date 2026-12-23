package com.freevibe.service

import android.content.Context
import android.content.Intent

data class ExternalAutomationDecision(
    val accepted: Boolean,
    val reason: String,
    val nextAllowedAtMs: Long = 0L,
    /** What to do about it. Null on every call that isn't accepted. */
    val request: AutomationRequest? = null,
)

/** One line of the automation activity log. Every field is one of Aura's own words or a cleaned-up package name. */
data class ExternalAutomationCall(
    val atMs: Long,
    val action: String,
    val callerPackage: String,
    val reason: String,
)

data class ExternalAutomationDiagnostics(
    val enabled: Boolean = false,
    /** Scheduled, unlock and screen-off rotations wait until something resumes them. */
    val rotationPaused: Boolean = false,
    /** Newest first. */
    val recentCalls: List<ExternalAutomationCall> = emptyList(),
    val lastAction: String = "",
    val lastCallerPackage: String = "",
    val lastEntryPoint: String = "",
    val lastAcceptedAtMs: Long = 0L,
    val lastRejectedAtMs: Long = 0L,
    val lastRejectedReason: String = "",
    val minIntervalMs: Long = ExternalAutomationGate.MIN_INTERVAL_MS,
)

object ExternalAutomationGate {
    const val EXTRA_CALLER_PACKAGE = "com.freevibe.extra.CALLER_PACKAGE"
    const val MIN_INTERVAL_MS = 30_000L

    /** Pause and resume only flip a switch, and one that comes right after the other has to get through. */
    const val MIN_SWITCH_INTERVAL_MS = 5_000L

    const val REASON_ACCEPTED = "accepted"
    const val REASON_DISABLED = "disabled"
    const val REASON_RATE_LIMITED = "rate_limited"
    const val REASON_UNSUPPORTED_ACTION = "unsupported_action"
    const val REASON_UNSUPPORTED_VERSION = "unsupported_version"
    const val REASON_INVALID_REQUEST = "invalid_request"

    private const val PREFS_NAME = "freevibe_external_automation"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LAST_ACTION = "last_action"
    private const val KEY_LAST_CALLER_PACKAGE = "last_caller_package"
    private const val KEY_LAST_ENTRY_POINT = "last_entry_point"
    private const val KEY_LAST_ACCEPTED_AT_MS = "last_accepted_at_ms"
    private const val KEY_LAST_REJECTED_AT_MS = "last_rejected_at_ms"
    private const val KEY_LAST_REJECTED_REASON = "last_rejected_reason"
    private const val KEY_THROTTLED_AT_MS = "throttled_at_ms_"
    private const val KEY_ROTATION_PAUSED = "rotation_paused"
    private const val KEY_RECENT_CALLS = "recent_calls"
    private const val MAX_RECENT_CALLS = 20
    private const val MAX_REFUSED_CALLS = 10

    /**
     * Applies the opt-in + throttle policy and records diagnostics.
     *
     * Prefer [ExternalAutomationDispatcher.dispatch]; it is the only caller that
     * also enqueues the accepted work, so every exported entry point behaves the
     * same way.
     */
    fun evaluate(
        context: Context,
        intent: Intent,
        entryPoint: String,
        nowMs: Long = System.currentTimeMillis(),
    ): ExternalAutomationDecision {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val action = intent.action.orEmpty()
        val callerPackage = sanitizeCallerPackage(readCallerPackage(intent))
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val parsed = parseAutomationRequest(intent)
        // Every kind of rotation shares one budget. Pause and resume each have their own.
        val rotates = parsed.request is AutomationRequest.Rotate
        val throttleKey = KEY_THROTTLED_AT_MS + if (rotates) "rotate" else parsed.request?.command
        val decision = if (enabled && parsed.request == null) {
            ExternalAutomationDecision(accepted = false, reason = parsed.problem)
        } else {
            decide(
                action = action,
                enabled = enabled,
                lastAcceptedAtMs = prefs.getLong(throttleKey, 0L),
                nowMs = nowMs,
                minIntervalMs = if (rotates) MIN_INTERVAL_MS else MIN_SWITCH_INTERVAL_MS,
            ).let { if (it.accepted) it.copy(request = parsed.request) else it }
        }
        val calledFor = parsed.request?.command ?: action
        val call = ExternalAutomationCall(nowMs, calledFor, callerPackage, decision.reason)

        prefs.edit()
            .putString(KEY_LAST_ACTION, calledFor)
            .putString(KEY_RECENT_CALLS, encodeCalls(withCall(decodeCalls(prefs.getString(KEY_RECENT_CALLS, "")), call)))
            .putString(KEY_LAST_CALLER_PACKAGE, callerPackage)
            .putString(KEY_LAST_ENTRY_POINT, sanitizeEntryPoint(entryPoint))
            .apply {
                if (decision.accepted) {
                    putLong(KEY_LAST_ACCEPTED_AT_MS, nowMs)
                    putLong(throttleKey, nowMs)
                    putString(KEY_LAST_REJECTED_REASON, "")
                } else {
                    putLong(KEY_LAST_REJECTED_AT_MS, nowMs)
                    putString(KEY_LAST_REJECTED_REASON, decision.reason)
                }
            }
            .apply()
        return decision
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            // Nothing could send the resume any more, so a pause doesn't outlive the switch.
            .apply { if (!enabled) putBoolean(KEY_ROTATION_PAUSED, false) }
            .apply()
    }

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setRotationPaused(context: Context, paused: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ROTATION_PAUSED, paused)
            .apply()
    }

    fun isRotationPaused(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ROTATION_PAUSED, false)

    fun readDiagnostics(context: Context): ExternalAutomationDiagnostics {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ExternalAutomationDiagnostics(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            rotationPaused = prefs.getBoolean(KEY_ROTATION_PAUSED, false),
            recentCalls = decodeCalls(prefs.getString(KEY_RECENT_CALLS, "")),
            lastAction = prefs.getString(KEY_LAST_ACTION, "").orEmpty(),
            lastCallerPackage = prefs.getString(KEY_LAST_CALLER_PACKAGE, "").orEmpty(),
            lastEntryPoint = prefs.getString(KEY_LAST_ENTRY_POINT, "").orEmpty(),
            lastAcceptedAtMs = prefs.getLong(KEY_LAST_ACCEPTED_AT_MS, 0L),
            lastRejectedAtMs = prefs.getLong(KEY_LAST_REJECTED_AT_MS, 0L),
            lastRejectedReason = prefs.getString(KEY_LAST_REJECTED_REASON, "").orEmpty(),
        )
    }

    fun decide(
        action: String?,
        enabled: Boolean,
        lastAcceptedAtMs: Long,
        nowMs: Long,
        minIntervalMs: Long = MIN_INTERVAL_MS,
    ): ExternalAutomationDecision {
        if (!isSupportedAction(action)) {
            return ExternalAutomationDecision(accepted = false, reason = REASON_UNSUPPORTED_ACTION)
        }
        if (!enabled) {
            return ExternalAutomationDecision(accepted = false, reason = REASON_DISABLED)
        }
        val nextAllowedAtMs = lastAcceptedAtMs + minIntervalMs
        // A last call from the future means the clock was set back, and waiting for it could take days.
        if (lastAcceptedAtMs > 0L && nowMs in lastAcceptedAtMs until nextAllowedAtMs) {
            return ExternalAutomationDecision(
                accepted = false,
                reason = REASON_RATE_LIMITED,
                nextAllowedAtMs = nextAllowedAtMs,
            )
        }
        return ExternalAutomationDecision(accepted = true, reason = REASON_ACCEPTED)
    }

    fun isSupportedAction(action: String?): Boolean =
        action == TaskerActionReceiver.ACTION_ROTATE_NOW ||
            action == TaskerActionReceiver.ACTION_SHUFFLE_NOW ||
            action == TaskerActionReceiver.ACTION_AUTOMATION

    fun sanitizeEntryPoint(raw: String?): String =
        when (raw) {
            ExternalAutomationDispatcher.ENTRY_POINT_RECEIVER,
            ExternalAutomationDispatcher.ENTRY_POINT_ACTIVITY,
            -> raw
            else -> ""
        }

    /** Reading any extra opens the whole bundle, and one with a class this app doesn't have throws. */
    private fun readCallerPackage(intent: Intent): String? = try {
        intent.getStringExtra(EXTRA_CALLER_PACKAGE)
    } catch (_: RuntimeException) {
        null
    }

    /**
     * The same call over and over is one line with its latest time. Any app can send calls that get
     * refused, automation off included, so those keep to half the log and never push out the ones
     * that were taken.
     */
    private fun withCall(calls: List<ExternalAutomationCall>, call: ExternalAutomationCall): List<ExternalAutomationCall> {
        val repeats = calls.firstOrNull()?.copy(atMs = call.atMs) == call
        var refused = 0
        return (listOf(call) + if (repeats) calls.drop(1) else calls)
            .filter { it.reason == REASON_ACCEPTED || ++refused <= MAX_REFUSED_CALLS }
            .take(MAX_RECENT_CALLS)
    }

    private fun encodeCalls(calls: List<ExternalAutomationCall>): String =
        calls.joinToString("\n") { "${it.atMs}|${it.action}|${it.callerPackage}|${it.reason}" }

    private fun decodeCalls(stored: String?): List<ExternalAutomationCall> =
        stored.orEmpty().lineSequence().mapNotNull { line ->
            val fields = line.split('|')
            if (fields.size != 4) return@mapNotNull null
            val atMs = fields[0].toLongOrNull() ?: return@mapNotNull null
            ExternalAutomationCall(atMs, fields[1], fields[2], fields[3])
        }.toList()

    fun sanitizeCallerPackage(raw: String?): String {
        val trimmed = raw.orEmpty().trim()
        if (trimmed.isEmpty() || trimmed.length > 96) return ""
        return if (trimmed.all { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }) {
            trimmed
        } else {
            ""
        }
    }
}
