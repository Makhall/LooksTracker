package com.looks.app.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.looks.app.MainActivity
import com.looks.app.R

object LooksNotifications {
    const val CHANNEL_TRACKING = "looks_tracking"
    const val CHANNEL_RESUME = "looks_resume"
    const val TRACKING_NOTIFICATION_ID = 1001
    const val RESUME_NOTIFICATION_ID = 1002

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val tracking = NotificationChannel(
            CHANNEL_TRACKING,
            "Location sharing",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shown while Looks is sharing your location with your circle."
            setShowBadge(false)
            setSound(null, null)
        }

        val resume = NotificationChannel(
            CHANNEL_RESUME,
            "Resume location sharing",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Reminds you to resume sharing after a phone restart."
            setShowBadge(true)
        }

        manager.createNotificationChannels(listOf(tracking, resume))
    }

    fun trackingNotification(
        context: Context,
        text: String,
        showStopAction: Boolean = true,
    ): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Looks is sharing your location")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent(context))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_background))

        if (showStopAction) {
            builder.addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_stop,
                    "Stop sharing",
                    stopPendingIntent(context),
                ).build(),
            )
        }

        return builder.build()
    }

    fun resumeNotification(context: Context): Notification =
        NotificationCompat.Builder(context, CHANNEL_RESUME)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Looks is paused")
            .setContentText("Tap to reopen Looks and resume location sharing.")
            .setContentIntent(openAppPendingIntent(context))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_background))
            .build()

    fun showResumeNotification(context: Context) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        LooksNotifications.ensureChannels(context)
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(RESUME_NOTIFICATION_ID, resumeNotification(context))
        }
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            11,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun stopPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TrackingService::class.java).apply {
            action = TrackingService.ACTION_STOP
        }
        return PendingIntent.getService(
            context,
            12,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
