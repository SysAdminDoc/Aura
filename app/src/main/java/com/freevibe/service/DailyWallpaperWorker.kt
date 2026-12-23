package com.freevibe.service

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.data.remote.purpose
import androidx.work.*
import com.freevibe.MainActivity
import com.freevibe.R
import com.freevibe.data.legal.dailyPickSources
import com.freevibe.data.legal.providerDisplayName
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.repository.WallpaperRepository
import com.freevibe.data.repository.dailyPickKey
import com.freevibe.putLaunchWallpaper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Daily wallpaper notification. The picture comes from the daily sources that are
 * switched on, and never the one announced last time. With none of them on there is
 * nothing to wait for, so the run ends without a retry.
 *
 * Unlike [AutoWallpaperWorker], this work keeps its connected-network constraint
 * and has no saved-ahead path, on purpose. It never changes the wallpaper. It
 * only announces today's pick, and that pick doesn't exist until the day it is
 * published, so anything saved on an earlier run would be yesterday's picture
 * under today's notification. Tapping the notification opens a preview that
 * needs the network as well. While the phone is offline WorkManager holds the
 * work, which costs nothing, and the next connected run announces the pick
 * that is current then.
 */
@HiltWorker
class DailyWallpaperWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val wallpaperRepository: WallpaperRepository,
    private val okHttpClient: OkHttpClient,
    private val receiptStore: BackgroundWorkReceiptStore,
    private val prefs: PreferencesManager,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            if (prefs.providerSetup.first().dailyPickSources().isEmpty()) {
                receiptStore.recordDeferred(WORK_NAME, NO_SOURCE_REASON)
                return Result.success()
            }
            val sent = applicationContext.getSharedPreferences(WEATHER_WALLPAPER_PREFS_NAME, Context.MODE_PRIVATE)
            val wallpaper = wallpaperRepository
                .getWallpaperOfTheDay(notAgain = sent.getString(DAILY_WALLPAPER_LAST_SENT_PREF, null))
                ?: return retryReceipt(NO_PICTURE_REASON)

            // Download thumbnail for notification
            val thumbUrl = wallpaper.thumbnailUrl.takeIf { it.startsWith("http") }
                ?: wallpaper.fullUrl
            val bitmap = withContext(Dispatchers.IO) {
                try {
                    okHttpClient.newCall(Request.Builder().purpose(RequestPurpose.IMAGE).url(thumbUrl).build()).execute().use { resp ->
                        val body = resp.body ?: return@use null
                        // Notification thumbs should be tiny; cap at 4 MB so a compromised feed
                        // can't force a giant byte[] + bitmap into a background worker.
                        val advertised = body.contentLength()
                        if (advertisedLengthExceeds(advertised, DAILY_THUMB_MAX_BYTES)) return@use null
                        val bytes = readStreamCapped(body.byteStream(), DAILY_THUMB_MAX_BYTES)
                        if (bytes.isEmpty()) return@use null
                        decodeImageBytes(bytes, maxLongEdge = DAILY_THUMB_MAX_LONG_EDGE)
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    null
                }
            }

            try {

                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return successReceipt()
                }

                val intent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putLaunchWallpaper(wallpaper)
                }
                val pendingIntent = PendingIntent.getActivity(
                    applicationContext, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val sourceName = wallpaper.source.providerDisplayName()
                val size = "${wallpaper.width}x${wallpaper.height}".takeIf { wallpaper.width > 0 && wallpaper.height > 0 }
                val credit = listOf(wallpaper.uploaderName, wallpaper.license).filter { it.isNotBlank() }

                val notification = NotificationCompat.Builder(applicationContext, NotificationChannels.DAILY_WALLPAPER)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(applicationContext.getString(R.string.daily_pick_notification_title))
                    .setContentText(
                        applicationContext.getString(
                            R.string.daily_pick_notification_text,
                            listOfNotNull(sourceName, size).joinToString(", "),
                        ),
                    )
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .apply {
                        bitmap?.let {
                            setLargeIcon(it)
                            setStyle(NotificationCompat.BigPictureStyle()
                                .bigPicture(it)
                                .setSummaryText(credit.joinToString(", ").ifEmpty { sourceName }))
                        }
                    }
                    .build()

                NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, notification)
                sent.edit().putString(DAILY_WALLPAPER_LAST_SENT_PREF, wallpaper.dailyPickKey()).apply()
            } finally {
                bitmap?.recycle()
            }
            successReceipt()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            receiptStore.recordRetry(
                uniqueWorkName = WORK_NAME,
                errorClass = e.javaClass.simpleName,
                deferralReason = "the daily picture couldn't be fetched or announced",
            )
            Result.retry()
        }
    }

    private fun successReceipt(): Result {
        receiptStore.recordSuccess(WORK_NAME)
        return Result.success()
    }

    private fun retryReceipt(reason: String): Result {
        receiptStore.recordRetry(
            uniqueWorkName = WORK_NAME,
            deferralReason = reason,
        )
        return Result.retry()
    }

    companion object {
        const val WORK_NAME = "daily_wallpaper"
        const val NOTIFICATION_ID = 42
        internal const val NO_SOURCE_REASON = "no daily wallpaper source is on"
        internal const val NO_PICTURE_REASON = "no source that is on had a new daily picture"
        private const val DAILY_THUMB_MAX_BYTES = 4L * 1024L * 1024L
        private const val DAILY_THUMB_MAX_LONG_EDGE = 1024

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<DailyWallpaperWorker>(
                24, TimeUnit.HOURS,
            )
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(8, TimeUnit.HOURS)
                // Match AutoWallpaperWorker / WeatherUpdateWorker: exponential backoff on retry.
                // Default is 30s linear, which burns battery retrying transient network errors
                // (a server's 5xx, temporary DNS) at short intervals.
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
