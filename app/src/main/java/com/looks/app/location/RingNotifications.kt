package com.looks.app.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.looks.app.R

object RingNotifications {
    const val CHANNEL_RING = "looks_ring"
    const val RING_NOTIFICATION_ID = 2001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (RingPermissions.isDndAccessGranted(context) &&
            !prefs.getBoolean(KEY_DND_APPLIED, false)
        ) {
            // A channel created before DND access was granted keeps
            // canBypassDnd=false. Recreate it once after the grant.
            manager.deleteNotificationChannel(CHANNEL_RING)
            prefs.edit().putBoolean(KEY_DND_APPLIED, true).apply()
        }
        val channel = NotificationChannel(
            CHANNEL_RING,
            "Ring phone",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Full-screen alerts when a circle member rings this phone."
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            // RingService owns the alarm stream and vibration so the sound can
            // loop for the full 30 seconds without a second notification tone.
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun ringNotification(
        context: Context,
        fromName: String,
        fromUid: String,
        cid: String,
        commandId: String,
        timeoutMs: Long? = null,
    ): Notification {
        val ringIntent = RingActivity.intent(
            context = context,
            fromName = fromName,
            fromUid = fromUid,
            cid = cid,
            commandId = commandId,
        )
        val open = PendingIntent.getActivity(
            context,
            RING_REQUEST,
            ringIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            context,
            RING_STOP_REQUEST,
            Intent(context, RingService::class.java).apply {
                action = RingService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$fromName is ringing you")
            .setContentText("Tap to open Looks, or stop the ring.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "$fromName is ringing your phone through Looks. " +
                        "The ring stops automatically after 30 seconds.",
                ),
            )
            .setContentIntent(open)
            .setAutoCancel(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_background))
            .addAction(R.drawable.ic_stop, "Stop ring", stop)

        if (RingPermissions.canUseFullScreenIntent(context)) {
            builder.setFullScreenIntent(open, true)
        }
        if (timeoutMs != null) builder.setTimeoutAfter(timeoutMs)

        return builder.build()
    }

    fun show(
        context: Context,
        fromName: String,
        fromUid: String,
        cid: String,
        commandId: String,
        timeoutMs: Long? = null,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)
        runCatching {
            NotificationManagerCompat.from(context).notify(
                RING_NOTIFICATION_ID,
                ringNotification(context, fromName, fromUid, cid, commandId, timeoutMs),
            )
        }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(RING_NOTIFICATION_ID)
    }

    fun alarmSoundUri(): android.net.Uri {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    fun alarmAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private const val PREFS = "looks_ring_channel"
    private const val KEY_DND_APPLIED = "dnd_applied"
    private const val RING_REQUEST = 41
    private const val RING_STOP_REQUEST = 42
}
