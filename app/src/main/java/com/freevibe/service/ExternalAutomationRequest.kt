package com.freevibe.service

import android.content.Intent
import android.os.Bundle
import com.freevibe.data.model.WallpaperTarget

/** What an automation call asks Aura to do. Nothing outside these shapes gets past [parseAutomationRequest]. */
sealed interface AutomationRequest {
    /** The name Settings shows for the call. */
    val command: String

    /**
     * One wallpaper change. With no collection or preset it comes from the user's own rotation
     * source, and with no [target] it goes to the user's own screens.
     */
    data class Rotate(
        override val command: String,
        val target: WallpaperTarget? = null,
        val collectionId: Long? = null,
        val redditPresetId: String? = null,
    ) : AutomationRequest

    data object Pause : AutomationRequest {
        override val command = COMMAND_PAUSE
    }

    data object Resume : AutomationRequest {
        override val command = COMMAND_RESUME
    }

    companion object {
        const val COMMAND_NEXT = "next"
        const val COMMAND_COLLECTION = "collection"
        const val COMMAND_REDDIT_PRESET = "reddit_preset"
        const val COMMAND_PAUSE = "pause"
        const val COMMAND_RESUME = "resume"
    }
}

/** A call that was understood, or the reason it wasn't. */
internal data class ParsedAutomationRequest(val request: AutomationRequest?, val problem: String = "")

/**
 * Reads an automation call from an app Aura knows nothing about. The versioned action takes only the
 * extras listed here, each with a fixed type, length and alphabet. One it doesn't know, one the
 * command has no use for, or any data, type or clip on the intent refuses the whole call, so an
 * address, a path or a credential has no way in. Written down in docs/external-automation.md.
 */
internal fun parseAutomationRequest(intent: Intent): ParsedAutomationRequest {
    when (intent.action) {
        TaskerActionReceiver.ACTION_ROTATE_NOW,
        TaskerActionReceiver.ACTION_SHUFFLE_NOW,
        -> return ParsedAutomationRequest(AutomationRequest.Rotate(command = intent.action.orEmpty()))
        TaskerActionReceiver.ACTION_AUTOMATION -> Unit
        else -> return ParsedAutomationRequest(null, ExternalAutomationGate.REASON_UNSUPPORTED_ACTION)
    }
    if (intent.data != null || intent.type != null || intent.clipData != null) return malformed()
    return try {
        parseVersioned(intent.extras ?: return malformed())
    } catch (_: RuntimeException) {
        // A bundle can hold a class this app doesn't have, and then every read of it throws.
        malformed()
    }
}

private fun parseVersioned(extras: Bundle): ParsedAutomationRequest {
    // Asked first, so a call written for a later version hears that instead of being called wrong.
    if (extras.word(TaskerActionReceiver.EXTRA_API_VERSION) != TaskerActionReceiver.API_VERSION.toString()) {
        return ParsedAutomationRequest(null, ExternalAutomationGate.REASON_UNSUPPORTED_VERSION)
    }
    val command = extras.word(TaskerActionReceiver.EXTRA_COMMAND)
    val takes = when (command) {
        AutomationRequest.COMMAND_NEXT -> setOf(TaskerActionReceiver.EXTRA_TARGET)
        AutomationRequest.COMMAND_COLLECTION ->
            setOf(TaskerActionReceiver.EXTRA_TARGET, TaskerActionReceiver.EXTRA_COLLECTION_ID)
        AutomationRequest.COMMAND_REDDIT_PRESET ->
            setOf(TaskerActionReceiver.EXTRA_TARGET, TaskerActionReceiver.EXTRA_REDDIT_PRESET_ID)
        AutomationRequest.COMMAND_PAUSE, AutomationRequest.COMMAND_RESUME -> emptySet()
        else -> return malformed()
    }
    val names = extras.keySet().toSet()
    if (!(COMMON_EXTRAS + takes).containsAll(names)) return malformed()

    val target = if (TaskerActionReceiver.EXTRA_TARGET in names) {
        TARGETS[extras.word(TaskerActionReceiver.EXTRA_TARGET)] ?: return malformed()
    } else {
        null
    }
    return ParsedAutomationRequest(
        when (command) {
            AutomationRequest.COMMAND_NEXT -> AutomationRequest.Rotate(command, target)
            AutomationRequest.COMMAND_COLLECTION -> AutomationRequest.Rotate(
                command,
                target,
                collectionId = extras.word(TaskerActionReceiver.EXTRA_COLLECTION_ID)
                    ?.takeIf { it.matches(COLLECTION_ID) }
                    ?.toLongOrNull()
                    ?: return malformed(),
            )
            AutomationRequest.COMMAND_REDDIT_PRESET -> AutomationRequest.Rotate(
                command,
                target,
                redditPresetId = extras.word(TaskerActionReceiver.EXTRA_REDDIT_PRESET_ID)
                    ?.takeIf { it.matches(PRESET_ID) }
                    ?: return malformed(),
            )
            AutomationRequest.COMMAND_PAUSE -> AutomationRequest.Pause
            else -> AutomationRequest.Resume
        },
    )
}

/** Text or a whole number, since some automation apps send every extra as text. Anything else is null. */
@Suppress("DEPRECATION")
private fun Bundle.word(name: String): String? = when (val value = get(name)) {
    is String -> value.takeIf { it.length <= MAX_WORD_LENGTH }
    is Int, is Long -> value.toString()
    else -> null
}

private fun malformed() = ParsedAutomationRequest(null, ExternalAutomationGate.REASON_INVALID_REQUEST)

private const val MAX_WORD_LENGTH = 64
private val COLLECTION_ID = Regex("[1-9][0-9]{0,18}")
private val PRESET_ID = Regex("[A-Za-z0-9_-]{1,64}")
private val TARGETS = mapOf(
    "home" to WallpaperTarget.HOME,
    "lock" to WallpaperTarget.LOCK,
    "both" to WallpaperTarget.BOTH,
)
private val COMMON_EXTRAS = setOf(
    TaskerActionReceiver.EXTRA_API_VERSION,
    TaskerActionReceiver.EXTRA_COMMAND,
    ExternalAutomationGate.EXTRA_CALLER_PACKAGE,
)
