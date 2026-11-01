package com.freevibe.service

import android.content.Context
import androidx.work.ListenableWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

data class BackgroundWorkReceipt(
    val lastSuccessUtc: String? = null,
    val lastFailureUtc: String? = null,
    val lastErrorClass: String? = null,
    val lastResult: String? = null,
    val lastDeferralReason: String? = null,
)

@Singleton
class BackgroundWorkReceiptStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(uniqueWorkName: String): BackgroundWorkReceipt {
        val prefix = keyPrefix(uniqueWorkName)
        return BackgroundWorkReceipt(
            lastSuccessUtc = prefs.getString("${prefix}last_success_utc", null),
            lastFailureUtc = prefs.getString("${prefix}last_failure_utc", null),
            lastErrorClass = prefs.getString("${prefix}last_error_class", null),
            lastResult = prefs.getString("${prefix}last_result", null),
            lastDeferralReason = prefs.getString("${prefix}last_deferral_reason", null),
        )
    }

    fun recordSuccess(uniqueWorkName: String) {
        val prefix = keyPrefix(uniqueWorkName)
        prefs.edit()
            .putString("${prefix}last_success_utc", utcNow())
            .putString("${prefix}last_result", "success")
            .remove("${prefix}last_error_class")
            .remove("${prefix}last_deferral_reason")
            .apply()
    }

    fun recordRetry(
        uniqueWorkName: String,
        errorClass: String? = null,
        deferralReason: String,
    ) {
        val prefix = keyPrefix(uniqueWorkName)
        prefs.edit()
            .putString("${prefix}last_failure_utc", utcNow())
            .putString("${prefix}last_result", "retry")
            .putString("${prefix}last_deferral_reason", deferralReason)
            .apply {
                if (errorClass.isNullOrBlank()) remove("${prefix}last_error_class")
                else putString("${prefix}last_error_class", errorClass)
            }
            .apply()
    }

    /**
     * A run that chose to wait, such as a rotation with no connection it may use. Nothing went
     * wrong and nothing changed, so both timestamps stay as they were and no error is kept.
     */
    fun recordDeferred(
        uniqueWorkName: String,
        deferralReason: String,
    ) {
        val prefix = keyPrefix(uniqueWorkName)
        prefs.edit()
            .putString("${prefix}last_result", "deferred")
            .putString("${prefix}last_deferral_reason", deferralReason)
            .remove("${prefix}last_error_class")
            .apply()
    }

    fun recordFailure(
        uniqueWorkName: String,
        errorClass: String,
        deferralReason: String,
    ) {
        val prefix = keyPrefix(uniqueWorkName)
        prefs.edit()
            .putString("${prefix}last_failure_utc", utcNow())
            .putString("${prefix}last_result", "failure")
            .putString("${prefix}last_error_class", errorClass)
            .putString("${prefix}last_deferral_reason", deferralReason)
            .apply()
    }

    /**
     * Records what a worker returned. R8 renames the result classes in a release build, so they're
     * told apart by comparing them, never by name.
     */
    fun recordWorkerResult(
        uniqueWorkName: String,
        result: ListenableWorker.Result,
        retryReason: String,
    ) {
        when (result.javaClass) {
            ListenableWorker.Result.success().javaClass -> recordSuccess(uniqueWorkName)
            ListenableWorker.Result.retry().javaClass -> recordRetry(
                uniqueWorkName = uniqueWorkName,
                deferralReason = retryReason,
            )
            else -> recordFailure(
                uniqueWorkName = uniqueWorkName,
                errorClass = "WorkerFailure",
                deferralReason = retryReason,
            )
        }
    }

    private fun keyPrefix(uniqueWorkName: String): String =
        uniqueWorkName.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            .ifBlank { "unknown" } + "."

    private fun utcNow(): String = checkNotNull(UTC_FORMAT.get()).format(Date())

    private companion object {
        const val PREFS_NAME = "background_work_receipts"
        val UTC_FORMAT: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }
    }
}
