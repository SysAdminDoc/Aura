package com.freevibe.service

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import androidx.annotation.StringRes
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.freevibe.R
import com.freevibe.util.UiText
import com.freevibe.util.englishContext
import com.freevibe.util.uiText
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What the status line says when WorkManager has nothing to report. The screens translate these three. */
internal const val WORK_INFO_STATUS_NONE = "No WorkInfo records"
internal const val WORK_INFO_STATUS_UNAVAILABLE = "WorkManager unavailable"
internal const val WORK_INFO_STATUS_READ_FAILED = "WorkInfo read failed"

data class BackgroundWorkDiagnostics(
    val network: BackgroundNetworkDiagnostics = BackgroundNetworkDiagnostics(),
    val rows: List<BackgroundWorkStatusRow> = emptyList(),
    val batteryGuidance: BackgroundBatteryGuidance = backgroundBatteryGuidanceForManufacturer(""),
    val prefetch: RotationPrefetchDiagnostics = RotationPrefetchDiagnostics(),
)

data class BackgroundNetworkDiagnostics(
    val activeNetworkMetered: Boolean? = null,
    val restrictBackgroundStatus: String = "unavailable",
    val readError: String? = null,
)

data class BackgroundBatteryGuidance(
    val manufacturer: String,
    val summary: UiText,
)

data class BackgroundWorkStatusRow(
    /** English, for the support bundle. The screen shows [labelRes] when there is one. */
    val label: String,
    @StringRes val labelRes: Int? = null,
    val uniqueWorkName: String,
    val workInfoStatus: String,
    val workInfoCount: Int = 0,
    val maxRunAttemptCount: Int? = null,
    val stopReasonStatus: String? = null,
    val lastSuccessUtc: String? = null,
    val lastFailureUtc: String? = null,
    val lastErrorClass: String? = null,
    val lastResult: String? = null,
    val lastDeferralReason: String? = null,
    val actionHint: UiText? = null,
    val readError: String? = null,
)

interface BackgroundWorkDiagnosticsReader {
    suspend fun read(): BackgroundWorkDiagnostics
}

@Singleton
class AndroidBackgroundWorkDiagnosticsReader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val receiptStore: BackgroundWorkReceiptStore,
    private val prefetch: RotationPrefetchCache,
) : BackgroundWorkDiagnosticsReader {

    override suspend fun read(): BackgroundWorkDiagnostics {
        val network = readNetworkDiagnostics()
        val batteryGuidance = backgroundBatteryGuidanceForManufacturer(Build.MANUFACTURER)
        val managerResult = runCatching { WorkManager.getInstance(context) }
        val rows = BACKGROUND_WORK_ITEMS.map { item ->
            managerResult.fold(
                onSuccess = { manager -> readWorkInfo(manager, item) },
                onFailure = { error ->
                    val receipt = receiptStore.read(item.uniqueWorkName)
                    BackgroundWorkStatusRow(
                        label = englishLabel(item),
                        labelRes = item.labelRes,
                        uniqueWorkName = item.uniqueWorkName,
                        workInfoStatus = WORK_INFO_STATUS_UNAVAILABLE,
                        lastSuccessUtc = receipt.lastSuccessUtc,
                        lastFailureUtc = receipt.lastFailureUtc,
                        lastErrorClass = receipt.lastErrorClass,
                        lastResult = receipt.lastResult,
                        lastDeferralReason = receipt.lastDeferralReason,
                        readError = error.javaClass.simpleName,
                    )
                },
            )
        }.map { row ->
            row.copy(actionHint = backgroundWorkActionHint(row, network, batteryGuidance))
        }
        return BackgroundWorkDiagnostics(
            network = network,
            rows = rows,
            batteryGuidance = batteryGuidance,
            prefetch = prefetch.diagnostics(),
        )
    }

    private fun readWorkInfo(
        manager: WorkManager,
        item: BackgroundWorkItem,
    ): BackgroundWorkStatusRow = runCatching {
        val infos = (item.workTag?.let(manager::getWorkInfosByTag) ?: manager.getWorkInfosForUniqueWork(item.uniqueWorkName))
            .get(WORK_INFO_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        val receipt = receiptStore.read(item.uniqueWorkName)
        BackgroundWorkStatusRow(
            label = englishLabel(item),
            labelRes = item.labelRes,
            uniqueWorkName = item.uniqueWorkName,
            workInfoStatus = summarizeWorkInfoStates(infos.map { it.state }),
            workInfoCount = infos.size,
            maxRunAttemptCount = infos.maxOfOrNull { it.runAttemptCount },
            stopReasonStatus = summarizeWorkInfoStopReasons(infos.map { it.stopReason }),
            lastSuccessUtc = receipt.lastSuccessUtc,
            lastFailureUtc = receipt.lastFailureUtc,
            lastErrorClass = receipt.lastErrorClass,
            lastResult = receipt.lastResult,
            lastDeferralReason = receipt.lastDeferralReason,
        )
    }.getOrElse { error ->
        val receipt = receiptStore.read(item.uniqueWorkName)
        BackgroundWorkStatusRow(
            label = englishLabel(item),
            labelRes = item.labelRes,
            uniqueWorkName = item.uniqueWorkName,
            workInfoStatus = WORK_INFO_STATUS_READ_FAILED,
            lastSuccessUtc = receipt.lastSuccessUtc,
            lastFailureUtc = receipt.lastFailureUtc,
            lastErrorClass = receipt.lastErrorClass,
            lastResult = receipt.lastResult,
            lastDeferralReason = receipt.lastDeferralReason,
            readError = error.javaClass.simpleName,
        )
    }

    private fun readNetworkDiagnostics(): BackgroundNetworkDiagnostics = runCatching {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
            ?: return@runCatching BackgroundNetworkDiagnostics(
                restrictBackgroundStatus = "connectivity unavailable",
            )
        BackgroundNetworkDiagnostics(
            activeNetworkMetered = connectivity.isActiveNetworkMetered,
            restrictBackgroundStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                restrictBackgroundStatusLabel(connectivity.restrictBackgroundStatus)
            } else {
                "unavailable before Android 7"
            },
        )
    }.getOrElse { error ->
        BackgroundNetworkDiagnostics(
            restrictBackgroundStatus = "read failed",
            readError = error.javaClass.simpleName,
        )
    }

    private fun englishLabel(item: BackgroundWorkItem): String = context.englishContext().getString(item.labelRes)

    private data class BackgroundWorkItem(
        @StringRes val labelRes: Int,
        /** Where the worker writes its receipts. */
        val uniqueWorkName: String,
        /** Read WorkInfo by tag when one row stands for several unique works, such as one per sound pool. */
        val workTag: String? = null,
    )

    private companion object {
        const val WORK_INFO_TIMEOUT_SECONDS = 2L

        val BACKGROUND_WORK_ITEMS = listOf(
            BackgroundWorkItem(R.string.settings_diag_work_auto_wallpaper, AutoWallpaperWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_catch_up, AutoWallpaperWorker.CATCH_UP_WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_auto_backup, AutoBackupWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_daily, DailyWallpaperWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_ringtone_restore, RingtoneRestorationWorker.WORK_NAME),
            // WorkManager tags every request with its worker class, which covers every pool's periodic and run-now work.
            BackgroundWorkItem(R.string.settings_diag_work_sound_pools, RingtoneShuffleWorker.WORK_NAME, workTag = RingtoneShuffleWorker::class.java.name),
            BackgroundWorkItem(R.string.settings_diag_work_sound_profile, SoundProfileWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_wallpaper_pack, WallpaperPackWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_theme, SystemThemeListener.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_weather, WeatherUpdateWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_originals, AuraOriginalsDownloader.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_batch, BatchDownloadWorker.WORK_NAME),
            BackgroundWorkItem(R.string.settings_diag_work_trigger, RotationTriggerService.WORK_NAME),
        )
    }
}

internal fun summarizeWorkInfoStates(states: List<WorkInfo.State>): String {
    if (states.isEmpty()) return WORK_INFO_STATUS_NONE
    // groupBy, not groupingBy: groupingBy emits an anonymous Grouping class with no Kotlin
    // metadata, and Kotlin 2.1.0's incremental compiler asserts when it reads that class
    // back ("Couldn't load KotlinClass"), forcing a full non-incremental recompile.
    return states
        .groupBy { it.name }
        .mapValues { (_, group) -> group.size }
        .toSortedMap()
        .entries
        .joinToString(", ") { (state, count) -> "$state=$count" }
}

internal fun summarizeWorkInfoStopReasons(reasons: List<Int>): String? {
    val stopped = reasons.filter { it != WorkInfo.STOP_REASON_NOT_STOPPED }
    if (stopped.isEmpty()) return null
    return stopped
        .map(::workInfoStopReasonLabel)
        .groupBy { it }
        .mapValues { (_, group) -> group.size }
        .toSortedMap()
        .entries
        .joinToString(", ") { (reason, count) -> "$reason=$count" }
}

internal fun workInfoStopReasonLabel(reason: Int): String = when (reason) {
    WorkInfo.STOP_REASON_FOREGROUND_SERVICE_TIMEOUT -> "FOREGROUND_SERVICE_TIMEOUT"
    WorkInfo.STOP_REASON_UNKNOWN -> "UNKNOWN"
    WorkInfo.STOP_REASON_CANCELLED_BY_APP -> "CANCELLED_BY_APP"
    WorkInfo.STOP_REASON_PREEMPT -> "PREEMPT"
    WorkInfo.STOP_REASON_TIMEOUT -> "TIMEOUT"
    WorkInfo.STOP_REASON_DEVICE_STATE -> "DEVICE_STATE"
    WorkInfo.STOP_REASON_CONSTRAINT_BATTERY_NOT_LOW -> "CONSTRAINT_BATTERY_NOT_LOW"
    WorkInfo.STOP_REASON_CONSTRAINT_CHARGING -> "CONSTRAINT_CHARGING"
    WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> "CONSTRAINT_CONNECTIVITY"
    WorkInfo.STOP_REASON_CONSTRAINT_DEVICE_IDLE -> "CONSTRAINT_DEVICE_IDLE"
    WorkInfo.STOP_REASON_CONSTRAINT_STORAGE_NOT_LOW -> "CONSTRAINT_STORAGE_NOT_LOW"
    WorkInfo.STOP_REASON_QUOTA -> "QUOTA"
    WorkInfo.STOP_REASON_BACKGROUND_RESTRICTION -> "BACKGROUND_RESTRICTION"
    WorkInfo.STOP_REASON_APP_STANDBY -> "APP_STANDBY"
    WorkInfo.STOP_REASON_USER -> "USER"
    WorkInfo.STOP_REASON_SYSTEM_PROCESSING -> "SYSTEM_PROCESSING"
    WorkInfo.STOP_REASON_ESTIMATED_APP_LAUNCH_TIME_CHANGED -> "ESTIMATED_APP_LAUNCH_TIME_CHANGED"
    else -> "UNKNOWN($reason)"
}

internal fun restrictBackgroundStatusLabel(status: Int): String = when (status) {
    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> "disabled"
    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "whitelisted"
    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "enabled"
    else -> "unknown($status)"
}

internal fun backgroundWorkActionHint(
    row: BackgroundWorkStatusRow,
    network: BackgroundNetworkDiagnostics,
    batteryGuidance: BackgroundBatteryGuidance = backgroundBatteryGuidanceForManufacturer(""),
): UiText? {
    row.readError?.let {
        return withBatteryGuidance(
            uiText(R.string.settings_diag_hint_read_failed),
            batteryGuidance,
        )
    }

    if (network.restrictBackgroundStatus == "enabled" && row.usesNetwork()) {
        return withBatteryGuidance(
            uiText(R.string.settings_diag_hint_data_saver),
            batteryGuidance,
        )
    }
    if (network.activeNetworkMetered == true && row.requiresUnmeteredNetwork()) {
        return withBatteryGuidance(
            uiText(R.string.settings_diag_hint_wait_unmetered),
            batteryGuidance,
        )
    }
    if (row.lastDeferralReason == DailyWallpaperWorker.NO_SOURCE_REASON) {
        return uiText(R.string.settings_smart_daily_wp_no_source)
    }
    if (row.lastResult.equals("deferred", ignoreCase = true)) {
        // The reason line already says what the run is waiting for, and none of the fixes below apply.
        return uiText(R.string.settings_diag_hint_nothing_to_fix)
    }
    val reason = row.lastDeferralReason.orEmpty().lowercase(Locale.ROOT)
    if (row.lastErrorClass == "RotationItemExcluded" || reason.contains("excluded")) {
        return uiText(R.string.settings_diag_hint_excluded)
    }
    if (row.workInfoStatus == WORK_INFO_STATUS_NONE) {
        // Nothing waiting is the usual state here: only a rotation held back by the connection queues one.
        if (row.uniqueWorkName == AutoWallpaperWorker.CATCH_UP_WORK_NAME) return null
        return withBatteryGuidance(
            uiText(R.string.settings_diag_hint_no_records),
            batteryGuidance,
        )
    }

    if (row.lastDeferralReason == DailyWallpaperWorker.NO_PICTURE_REASON) {
        return uiText(R.string.settings_diag_hint_no_daily)
    }
    if (reason.contains("hash") || reason.contains("bundle")) {
        return uiText(R.string.settings_diag_hint_originals)
    }
    if (reason.contains("network") || reason.contains("remote") || row.lastErrorClass == "IOException") {
        return uiText(R.string.settings_diag_hint_network)
    }
    if (reason.contains("permission")) {
        return uiText(R.string.settings_diag_hint_permission)
    }
    if (reason.contains("apply")) {
        return uiText(R.string.settings_diag_hint_apply)
    }

    val lastResult = row.lastResult.orEmpty().lowercase(Locale.ROOT)
    if (lastResult == "retry") {
        return withBatteryGuidance(
            uiText(R.string.settings_diag_hint_retry),
            batteryGuidance,
        )
    }
    if (lastResult == "failure") {
        return uiText(R.string.settings_diag_hint_failure)
    }
    if (row.workInfoStatus.contains("ENQUEUED")) {
        return withBatteryGuidance(
            uiText(R.string.settings_diag_hint_enqueued),
            batteryGuidance,
        )
    }
    return null
}

internal fun backgroundBatteryGuidanceForManufacturer(manufacturer: String): BackgroundBatteryGuidance {
    val normalized = manufacturer.lowercase(Locale.ROOT)
    return when {
        normalized.contains("samsung") -> BackgroundBatteryGuidance(
            manufacturer = "Samsung",
            summary = uiText(R.string.settings_diag_battery_samsung),
        )
        normalized.contains("google") || normalized.contains("pixel") -> BackgroundBatteryGuidance(
            manufacturer = "Pixel",
            summary = uiText(R.string.settings_diag_battery_pixel),
        )
        normalized.contains("xiaomi") || normalized.contains("redmi") || normalized.contains("poco") ->
            BackgroundBatteryGuidance(
                manufacturer = "Xiaomi",
                summary = uiText(R.string.settings_diag_battery_xiaomi),
            )
        normalized.contains("oneplus") || normalized.contains("oppo") || normalized.contains("realme") ->
            BackgroundBatteryGuidance(
                manufacturer = "OnePlus/OPPO",
                summary = uiText(R.string.settings_diag_battery_oneplus),
            )
        normalized.contains("huawei") || normalized.contains("honor") -> BackgroundBatteryGuidance(
            manufacturer = "Huawei",
            summary = uiText(R.string.settings_diag_battery_huawei),
        )
        else -> BackgroundBatteryGuidance(
            manufacturer = "Android",
            summary = uiText(R.string.settings_diag_battery_generic),
        )
    }
}

private fun withBatteryGuidance(base: UiText, batteryGuidance: BackgroundBatteryGuidance): UiText =
    uiText(R.string.settings_diag_hint_with_recovery, base, batteryGuidance.manufacturer, batteryGuidance.summary)

private fun BackgroundWorkStatusRow.usesNetwork(): Boolean = uniqueWorkName in NETWORK_WORK_NAMES

private fun BackgroundWorkStatusRow.requiresUnmeteredNetwork(): Boolean =
    uniqueWorkName == AURA_ORIGINALS_UNIQUE_WORK_NAME ||
        lastDeferralReason.orEmpty().contains("unmetered", ignoreCase = true) ||
        lastDeferralReason.orEmpty().contains("Wi-Fi", ignoreCase = true)

private const val AURA_ORIGINALS_UNIQUE_WORK_NAME = AuraOriginalsDownloader.WORK_NAME

private val NETWORK_WORK_NAMES = setOf(
    AutoWallpaperWorker.WORK_NAME,
    AutoWallpaperWorker.CATCH_UP_WORK_NAME,
    DailyWallpaperWorker.WORK_NAME,
    WeatherUpdateWorker.WORK_NAME,
    AURA_ORIGINALS_UNIQUE_WORK_NAME,
    "rotation_trigger_oneshot",
)
