package com.freevibe.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.freevibe.R
import com.freevibe.data.model.WallpaperHistoryEntity
import com.freevibe.data.model.WallpaperTarget
import com.freevibe.util.appLaunchIntent

/** The notification a rotation leaves behind, with Undo and Next on it. */
internal object RotationChangeNotification {
    const val NOTIFICATION_ID = 9243

    /**
     * [before] is what the [changed] screens showed until now. Undo is offered only when every one
     * of them can go back, so a tap never restores one screen and leaves the other.
     */
    @SuppressLint("MissingPermission")
    fun show(
        context: Context,
        changed: Set<WallpaperTarget>,
        before: Map<WallpaperTarget, WallpaperHistoryEntity>,
    ) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, NotificationChannels.ROTATION_CHANGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.rotation_changed_title))
            .setContentText(
                context.getString(
                    when {
                        changed.size > 1 -> R.string.detail_home_lock
                        WallpaperTarget.LOCK in changed -> R.string.detail_lock_screen
                        else -> R.string.detail_home_screen
                    },
                ),
            )
            .setContentIntent(
                PendingIntent.getActivity(context, NOTIFICATION_ID, appLaunchIntent(context), PENDING_INTENT_FLAGS),
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .apply {
                if (before.keys.containsAll(changed)) {
                    val undo = actionIntent(context, RotationNotificationReceiver.ACTION_UNDO)
                    if (WallpaperTarget.HOME in changed) {
                        undo.putExtra(AutoWallpaperWorker.UNDO_HOME_KEY, before.getValue(WallpaperTarget.HOME).historyId)
                    }
                    if (WallpaperTarget.LOCK in changed) {
                        undo.putExtra(AutoWallpaperWorker.UNDO_LOCK_KEY, before.getValue(WallpaperTarget.LOCK).historyId)
                    }
                    addAction(0, context.getString(R.string.common_undo), broadcast(context, undo))
                }
            }
            .addAction(
                0,
                context.getString(R.string.rotation_changed_next),
                broadcast(context, actionIntent(context, RotationNotificationReceiver.ACTION_NEXT)),
            )
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun actionIntent(context: Context, action: String) =
        Intent(context, RotationNotificationReceiver::class.java).setAction(action)

    private fun broadcast(context: Context, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(context, NOTIFICATION_ID, intent, PENDING_INTENT_FLAGS)

    private const val PENDING_INTENT_FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}

/**
 * Undo and Next on the rotation notification. It's in the manifest and hands the work to
 * WorkManager, so both buttons work after Android has ended Aura's process.
 */
class RotationNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_UNDO -> RotationTriggerService.enqueueUndo(
                context,
                homeHistoryId = intent.getLongExtra(AutoWallpaperWorker.UNDO_HOME_KEY, 0L),
                lockHistoryId = intent.getLongExtra(AutoWallpaperWorker.UNDO_LOCK_KEY, 0L),
            )
            ACTION_NEXT -> RotationTriggerService.enqueueRotation(context)
        }
    }

    companion object {
        const val ACTION_UNDO = "com.freevibe.action.ROTATION_UNDO"
        const val ACTION_NEXT = "com.freevibe.action.ROTATION_NEXT"
    }
}
