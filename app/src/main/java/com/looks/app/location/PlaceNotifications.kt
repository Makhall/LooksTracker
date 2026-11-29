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
import com.looks.app.data.Place

object PlaceNotifications {
    const val CHANNEL_PLACES = "looks_places"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_PLACES,
            "Place alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Arrival and departure alerts for your saved places."
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun showGeofence(
        context: Context,
        place: Place,
        entered: Boolean,
        displayName: String?,
    ) {
        val title = if (entered) "Arrived at ${place.name}" else "Left ${place.name}"
        val body = if (displayName.isNullOrBlank()) {
            if (entered) "A circle member arrived." else "A circle member left."
        } else {
            if (entered) "$displayName arrived." else "$displayName left."
        }
        notify(context, place.id.hashCode() + if (entered) 1 else 2, title, body)
    }

    fun showTest(context: Context, place: Place) {
        notify(
            context,
            place.id.hashCode() + 99,
            "Test alert for ${place.name}",
            "Place alerts are working. No circle event was sent.",
        )
    }

    private fun notify(
        context: Context,
        id: Int,
        title: String,
        body: String,
    ) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)
        val notification: Notification = NotificationCompat.Builder(context, CHANNEL_PLACES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setColor(ContextCompat.getColor(context, R.color.ic_launcher_background))
            .setContentIntent(openApp(context))
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    private fun openApp(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            21,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
