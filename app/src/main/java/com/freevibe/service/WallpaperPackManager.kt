package com.freevibe.service

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.WallpaperTarget
import com.freevibe.data.model.rotationIdentityForLocator
import com.freevibe.data.repository.RotationExclusionRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * A 24H wallpaper pack maps dayparts (morning/day/evening/night) to wallpaper
 * URIs. The worker checks every 15 minutes and applies the wallpaper for the
 * current daypart if it hasn't already been applied.
 */
@Serializable
data class WallpaperPack(
    val id: String,
    val name: String,
    val target: String = "BOTH",
    val slots: List<DaypartSlot> = emptyList(),
    val enabled: Boolean = true,
)

@Serializable
data class DaypartSlot(
    val daypart: Daypart,
    val wallpaperUri: String,
    val label: String = "",
    /** HOME, LOCK or BOTH. Blank means the pack's own target. */
    val target: String = "",
)

@Serializable
enum class Daypart(val startHour: Int, val endHour: Int, val displayName: String) {
    MORNING(6, 12, "Morning"),
    DAY(12, 17, "Day"),
    EVENING(17, 21, "Evening"),
    NIGHT(21, 6, "Night");

    fun coversHour(hour: Int): Boolean =
        if (startHour <= endHour) hour in startHour until endHour
        else hour >= startHour || hour < endHour

    companion object {
        fun forHour(hour: Int): Daypart = entries.first { it.coversHour(hour) }
    }
}

internal val wallpaperPackJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

internal fun parsePack(raw: String): WallpaperPack? =
    if (raw.isBlank()) null
    else runCatching { wallpaperPackJson.decodeFromString<WallpaperPack>(raw) }.getOrNull()

internal fun serializePack(pack: WallpaperPack): String =
    wallpaperPackJson.encodeToString(pack)

internal fun activeSlotForHour(pack: WallpaperPack, hour: Int): DaypartSlot? {
    val daypart = Daypart.forHour(hour)
    return pack.slots.firstOrNull { it.daypart == daypart }
}

/** Slots that point at a wallpaper. A blank locator can never be applied. */
internal fun usableSlots(pack: WallpaperPack?): List<DaypartSlot> =
    pack?.slots.orEmpty().filter { it.wallpaperUri.isNotBlank() }

/** The one rule for whether the 15 minute worker should exist. */
internal fun shouldSchedulePack(toggleOn: Boolean, packJson: String): Boolean {
    if (!toggleOn) return false
    val pack = parsePack(packJson) ?: return false
    return pack.enabled && usableSlots(pack).isNotEmpty()
}

internal fun slotTarget(pack: WallpaperPack, slot: DaypartSlot): WallpaperTarget =
    WallpaperTarget.entries.firstOrNull { it.name == slot.target }
        ?: WallpaperTarget.entries.firstOrNull { it.name == pack.target }
        ?: WallpaperTarget.BOTH

/** Enqueues or cancels the worker to match [shouldSchedulePack]. Call after any toggle or pack change. */
fun syncWallpaperPackSchedule(context: Context, toggleOn: Boolean, packJson: String) {
    if (shouldSchedulePack(toggleOn, packJson)) WallpaperPackWorker.schedule(context)
    else WallpaperPackWorker.cancel(context)
}

/**
 * Matches the worker to a pack that was just replaced, such as by a restore, and runs it now when
 * it's needed. A plain sync keeps a running schedule's timing, which would leave the new pack unseen
 * until the next 15 minute tick.
 */
fun restartWallpaperPackSchedule(context: Context, toggleOn: Boolean, packJson: String) {
    WallpaperPackWorker.cancel(context)
    if (shouldSchedulePack(toggleOn, packJson)) WallpaperPackWorker.schedule(context)
}

/**
 * Start-up repair. With the pack switch on, the worker should exist exactly when a slot can be
 * applied. A schedule can go missing when the app dies between saving a pack and enqueueing the
 * work, and this puts it back the next time Aura starts. With the switch off no work exists, so
 * nothing is touched.
 */
suspend fun reconcileWallpaperPackSchedule(context: Context, prefs: PreferencesManager) {
    if (!prefs.wallpaperPackEnabled.first()) return
    syncWallpaperPackSchedule(context, toggleOn = true, packJson = prefs.wallpaperPackJson.first())
}

/**
 * What the dedup marker holds for a time of day whose picture Aura may no longer open. It stops the
 * 15 minute retries without claiming the wallpaper was applied.
 */
internal fun needsRepickMarker(daypart: Daypart): String = "${daypart.name}:needs-repick"

/** True when an apply failed because Aura no longer has access to the picture. Trying again can't fix that. */
internal fun isLostAccess(error: Throwable): Boolean = error is SecurityException || error.cause is SecurityException

/** What diagnostics show for a pack picture that waited on a connection instead of failing. */
internal fun packHoldReason(daypart: Daypart, hold: RotationNetworkAccess): String =
    if (hold == RotationNetworkAccess.WAITING_FOR_WIFI) {
        "Wi-Fi only is on and this connection is metered. The ${daypart.displayName.lowercase()} wallpaper loads on Wi-Fi."
    } else {
        "No connection. The ${daypart.displayName.lowercase()} wallpaper loads when the phone is back online."
    }

@HiltWorker
class WallpaperPackWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val prefs: PreferencesManager,
    private val wallpaperApplier: WallpaperApplier,
    private val rotationExclusions: RotationExclusionRepository,
    private val receiptStore: BackgroundWorkReceiptStore,
    private val network: RotationNetworkGate,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            // Two runs can overlap when a restore replaces the schedule. One at a time, so the older
            // one can't put its picture over the newer one's.
            runs.withLock {
                while (applyActiveSlot()) {
                    // The pack was changed while its picture was being applied, so look again.
                }
            }
            Result.success()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            receiptStore.recordFailure(
                uniqueWorkName = WORK_NAME,
                errorClass = e.javaClass.simpleName,
                deferralReason = e.message ?: "unknown error",
            )
            Result.retry()
        }
    }

    /**
     * Applies the picture for this time of day unless that's already done. True when the pack was
     * changed meanwhile and no longer has that picture there, so another look is due right away.
     */
    private suspend fun applyActiveSlot(): Boolean {
        val packJson = prefs.wallpaperPackJson.first()
        if (!shouldSchedulePack(prefs.wallpaperPackEnabled.first(), packJson)) {
            // No slot can be applied, so stop waking up every 15 minutes for it.
            stopUnlessNeededAgain()
            return false
        }
        val pack = parsePack(packJson) ?: return false

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val slot = activeSlotForHour(pack, hour)
        if (slot == null || slot.wallpaperUri.isBlank()) {
            // Clear the dedup marker so a partial pack (e.g. morning-only) is
            // re-applied when its daypart comes around again tomorrow.
            if (prefs.wallpaperPackLastAppliedDaypart.first().isNotBlank()) {
                prefs.setWallpaperPackLastAppliedDaypart("")
            }
            receiptStore.recordSuccess(WORK_NAME)
            return false
        }

        val lastAppliedDaypart = prefs.wallpaperPackLastAppliedDaypart.first()
        if (lastAppliedDaypart == slot.daypart.name) {
            receiptStore.recordSuccess(WORK_NAME)
            return false
        }
        if (lastAppliedDaypart == needsRepickMarker(slot.daypart)) {
            // Already reported. Picking the picture again clears the marker, and until then the
            // receipt keeps saying why nothing changed.
            return false
        }

        val target = slotTarget(pack, slot)

        if (rotationExclusions.isExcluded(rotationIdentityForLocator(slot.wallpaperUri, slot.label))) {
            receiptStore.recordFailure(
                uniqueWorkName = WORK_NAME,
                errorClass = "RotationItemExcluded",
                deferralReason = "The ${slot.daypart.displayName.lowercase()} wallpaper is excluded. Restore it in Settings, Rotation exclusions.",
            )
            return false
        }

        if (isWebLocator(slot.wallpaperUri)) {
            if (!isImportedProviderMediaUrl(slot.wallpaperUri)) {
                // A web address is fetched with nobody looking, so it has to be on a provider's own
                // host. Asking again can't change where this one points, so this time of day is
                // left alone until the picture is picked again, the way a lost grant is.
                if (!markUnlessChanged(needsRepickMarker(slot.daypart), slot, target)) return true
                receiptStore.recordFailure(
                    uniqueWorkName = WORK_NAME,
                    errorClass = "WallpaperAddressRefused",
                    deferralReason = "The ${slot.daypart.displayName.lowercase()} wallpaper is at a web address " +
                        "that isn't one of Aura's sources. Pick it again in Settings, Edit 24H pack.",
                )
                return false
            }
            // The work carries no network constraint, so a picture on the phone applies offline.
            // A picture that has to be fetched asks here first, which is also where Wi-Fi only holds.
            val access = network.access(wifiOnly = prefs.autoWallpaperRequiresWiFiOnly.first())
            if (access != RotationNetworkAccess.ALLOWED) {
                // Neither a failure nor an apply. The marker stays as it is, so the next run asks again.
                receiptStore.recordDeferred(WORK_NAME, packHoldReason(slot.daypart, access))
                return false
            }
        }

        val error = applySlot(slot, target).exceptionOrNull()
        when {
            error == null -> {
                if (!markUnlessChanged(slot.daypart.name, slot, target)) return true
                receiptStore.recordSuccess(WORK_NAME)
            }
            isLostAccess(error) -> {
                // A restored pack, or access the user took away. The grant won't come back by itself,
                // so this time of day is left alone until the picture is picked again. A picture that
                // was swapped out while this run was opening it lost its grant too, and that is
                // nothing to report.
                if (!markUnlessChanged(needsRepickMarker(slot.daypart), slot, target)) return true
                receiptStore.recordFailure(
                    uniqueWorkName = WORK_NAME,
                    errorClass = "SecurityException",
                    deferralReason = "Aura can no longer open the ${slot.daypart.displayName.lowercase()} " +
                        "wallpaper. Pick it again in Settings, Edit 24H pack.",
                )
            }
            else -> {
                if (!stillInPack(prefs.wallpaperPackJson.first(), slot, target)) return true
                receiptStore.recordFailure(
                    uniqueWorkName = WORK_NAME,
                    errorClass = error.javaClass.simpleName,
                    deferralReason = error.message ?: "apply failed",
                )
            }
        }
        return false
    }

    /** Stores the dedup marker, unless the pack changed since [slot] was read. A marker then would hide the change. */
    private suspend fun markUnlessChanged(marker: String, slot: DaypartSlot, target: WallpaperTarget): Boolean =
        prefs.markWallpaperPackApplied(marker) { stored -> stillInPack(stored, slot, target) }

    /**
     * Applies the slot's picture. One on the phone is applied where it is. A web address is saved to
     * a file first, by a download that asks about every address before contacting it, so a redirect
     * can't take it off the provider the slot names. The file goes when the run is done with it.
     */
    private suspend fun applySlot(slot: DaypartSlot, target: WallpaperTarget): kotlin.Result<Unit> {
        if (!isWebLocator(slot.wallpaperUri)) return wallpaperApplier.applyByLocator(slot.wallpaperUri, target)
        val staged = File(applicationContext.cacheDir, STAGED_SLOT_FILE)
        return try {
            val failed = wallpaperApplier.downloadCheckedToFile(slot.wallpaperUri, staged) { hop ->
                isSameImportedProviderMediaUrl(origin = slot.wallpaperUri, hop = hop)
            }.exceptionOrNull()
            if (failed != null) {
                kotlin.Result.failure<Unit>(failed)
            } else {
                wallpaperApplier.applyByLocator(staged.absolutePath, target)
            }
        } finally {
            staged.delete()
        }
    }

    /** True while [packJson] still puts this picture on this screen for this time of day. */
    private fun stillInPack(packJson: String, slot: DaypartSlot, target: WallpaperTarget): Boolean {
        val pack = parsePack(packJson) ?: return false
        return pack.slots.any {
            it.daypart == slot.daypart && it.wallpaperUri == slot.wallpaperUri && slotTarget(pack, it) == target
        }
    }

    /**
     * Cancels this schedule, then looks at the pack once more. A pack saved after the look that
     * brought the run here asks for a schedule too, and this cancel would sweep that request away
     * with the old one, so it is put back. The cancel also stops this very run, which is why the
     * second look is shielded from being cut short.
     */
    private suspend fun stopUnlessNeededAgain() = withContext(NonCancellable) {
        cancel(applicationContext)
        if (shouldSchedulePack(prefs.wallpaperPackEnabled.first(), prefs.wallpaperPackJson.first())) {
            schedule(applicationContext)
        }
    }

    companion object {
        const val WORK_NAME = "wallpaper_pack"

        private val runs = Mutex()

        /** Where a slot fetched from a provider is held between the download and the apply. */
        internal const val STAGED_SLOT_FILE = "wallpaper_pack_slot.img"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WallpaperPackWorker>(
                15L, TimeUnit.MINUTES,
            ).setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15, TimeUnit.MINUTES,
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
