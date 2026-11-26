package com.looks.app.messaging

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.looks.app.MainActivity
import com.looks.app.data.DeviceRepository

class LooksMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    DeviceRepository(applicationContext).updateToken(uid, token)
  }

  override fun onMessageReceived(message: RemoteMessage) {
    val data = message.data
    android.util.Log.i("LooksFcm", "type=${data["type"]}")
    when (data["type"]) {
      "ring" -> handleRing(data)
      "sos" -> handleSos(data)
      else -> handleSimple(data)
    }
  }

  private fun handleRing(data: Map<String, String>) {
    val commandId = data["commandId"] ?: return
    val fromUid = data["fromUid"] ?: return
    val ringIntent = Intent(this, RingService::class.java).apply {
      action = RingService.ACTION_START
      putExtra(RingService.EXTRA_COMMAND_ID, commandId)
      putExtra(RingService.EXTRA_FROM_UID, fromUid)
      putExtra(RingService.EXTRA_FROM_NAME, data["fromName"] ?: "a family member")
      putExtra(RingService.EXTRA_CIRCLE_ID, data["circleId"])
      putExtra(RingService.EXTRA_EXPIRES_AT, data["expiresAtMs"]?.toLongOrNull() ?: 0L)
    }

    try {
      ContextCompat.startForegroundService(this, ringIntent)
    } catch (_: Throwable) {
      showRingRequest(data, commandId)
    }
  }

  private fun showRingRequest(data: Map<String, String>, commandId: String) {
    if (!canNotify()) return
    val commandIntent = Intent(this, RingService::class.java).apply {
      action = RingService.ACTION_START
      putExtra(RingService.EXTRA_COMMAND_ID, commandId)
      putExtra(RingService.EXTRA_FROM_UID, data["fromUid"])
      putExtra(RingService.EXTRA_FROM_NAME, data["fromName"] ?: "a family member")
      putExtra(RingService.EXTRA_CIRCLE_ID, data["circleId"])
      putExtra(RingService.EXTRA_EXPIRES_AT, data["expiresAtMs"]?.toLongOrNull() ?: 0L)
    }
    val pending = PendingIntent.getForegroundService(
      this,
      commandId.hashCode(),
      commandIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(this, ALERTS_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
      .setContentTitle(data["title"] ?: "Ring requested")
      .setContentText(data["body"] ?: "Tap Ring to sound this phone.")
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .addAction(0, "Ring", pending)
      .build()

    NotificationManagerCompat.from(this).notify(commandId.hashCode(), notification)
  }

  private fun handleSos(data: Map<String, String>) {
    if (!canNotify()) return
    val circleId = data["circleId"] ?: return
    val eventId = data["eventId"] ?: return
    val notificationId = eventId.hashCode()

    val ackIntent = Intent(this, SosAckReceiver::class.java).apply {
      putExtra(SosAckReceiver.EXTRA_CIRCLE_ID, circleId)
      putExtra(SosAckReceiver.EXTRA_EVENT_ID, eventId)
      putExtra(SosAckReceiver.EXTRA_NOTIFICATION_ID, notificationId)
    }
    val ackPending = PendingIntent.getBroadcast(
      this,
      notificationId,
      ackIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val openPending = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(this, SOS_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_dialog_alert)
      .setContentTitle(data["title"] ?: "SOS")
      .setContentText(data["body"] ?: "Open Looks for details.")
      .setStyle(NotificationCompat.BigTextStyle().bigText(data["body"] ?: ""))
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setAutoCancel(true)
      .setContentIntent(openPending)
      .addAction(0, "Acknowledge", ackPending)
      .build()

    NotificationManagerCompat.from(this).notify(notificationId, notification)
  }

  private fun handleSimple(data: Map<String, String>) {
    if (!canNotify()) return
    val title = data["title"] ?: "Looks"
    val body = data["body"] ?: return
    val id = (data["eventId"] ?: System.currentTimeMillis().toString()).hashCode()

    val openPending = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(this, ALERTS_CHANNEL_ID)
      .setSmallIcon(android.R.drawable.ic_dialog_info)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setAutoCancel(true)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setContentIntent(openPending)
      .build()

    NotificationManagerCompat.from(this).notify(id, notification)
  }

  private fun canNotify(): Boolean =
    Build.VERSION.SDK_INT < 33 ||
      ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED

  companion object {
    const val ALERTS_CHANNEL_ID = "looks_alerts"
    const val SOS_CHANNEL_ID = "looks_sos"
  }
}
