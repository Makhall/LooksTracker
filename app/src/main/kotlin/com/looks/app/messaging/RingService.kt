package com.looks.app.messaging

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class RingService : Service() {

  private val handler = Handler(Looper.getMainLooper())
  private var ringtone: Ringtone? = null
  private var finished = false
  private var uid: String? = null
  private var commandId: String? = null
  private var fromUid: String? = null
  private var circleId: String? = null

  private val stopRunnable = Runnable { finish("timed_out") }

  override fun onCreate() {
    super.onCreate()
    createChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      finish("stopped")
      return START_NOT_STICKY
    }

    uid = FirebaseAuth.getInstance().currentUser?.uid
    commandId = intent?.getStringExtra(EXTRA_COMMAND_ID)
    fromUid = intent?.getStringExtra(EXTRA_FROM_UID)
    circleId = intent?.getStringExtra(EXTRA_CIRCLE_ID)
    val fromName = intent?.getStringExtra(EXTRA_FROM_NAME) ?: "a family member"
    val expiresAt = intent?.getLongExtra(EXTRA_EXPIRES_AT, 0L) ?: 0L

    if (uid == null || commandId == null || fromUid == null) {
      stopSelf()
      return START_NOT_STICKY
    }
    if (expiresAt > 0 && System.currentTimeMillis() > expiresAt) {
      ack("expired")
      stopSelf()
      return START_NOT_STICKY
    }

    ServiceCompat.startForeground(
      this,
      NOTIFICATION_ID,
      buildNotification(fromName),
      ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
    )
    ack("ringing")
    play()
    handler.postDelayed(stopRunnable, MAX_RING_MS)

    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    handler.removeCallbacks(stopRunnable)
    if (!finished) {
      ringtone?.stop()
      ack("stopped")
    }
    super.onDestroy()
  }

  private fun play() {
    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
      ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
      audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .build()
      if (Build.VERSION.SDK_INT >= 28) {
        isLooping = true
      }
      play()
    }
  }

  private fun finish(state: String) {
    if (finished) return
    finished = true
    handler.removeCallbacks(stopRunnable)
    ringtone?.stop()
    ringtone = null
    ack(state)
    sendBroadcast(Intent(ACTION_FINISHED).setPackage(packageName))
    ServiceCompat.stopForeground(this, Service.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun ack(state: String) {
    val user = uid ?: return
    val id = commandId ?: return
    val from = fromUid ?: return
    FirebaseDatabase.getInstance()
      .getReference("commandAcks/$user/$id")
      .setValue(
        mapOf(
          "fromUid" to from,
          "state" to state,
          "atMs" to System.currentTimeMillis(),
        ),
      )
  }

  private fun buildNotification(fromName: String): Notification {
    val stopIntent = Intent(this, RingService::class.java).setAction(ACTION_STOP)
    val stopPending = PendingIntent.getService(
      this,
      2,
      stopIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val fullScreenIntent = Intent(this, com.looks.app.ui.ring.RingActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_COMMAND_ID, commandId)
      putExtra(EXTRA_FROM_UID, fromUid)
      putExtra(EXTRA_FROM_NAME, fromName)
      putExtra(EXTRA_CIRCLE_ID, circleId)
    }
    val fullScreenPending = PendingIntent.getActivity(
      this,
      3,
      fullScreenIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle("Ringing for $fromName")
      .setContentText("Up to 20 seconds. Tap Stop to silence.")
      .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setCategory(NotificationCompat.CATEGORY_ALARM)
      .setContentIntent(fullScreenPending)
      .setFullScreenIntent(fullScreenPending, true)
      .addAction(0, "Stop", stopPending)
      .build()
  }

  private fun createChannel() {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(CHANNEL_ID) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          "Ringing",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          setSound(null, null)
          description = "Remote ring requests"
        },
      )
    }
  }

  companion object {
    const val ACTION_START = "com.looks.app.ring.START"
    const val ACTION_STOP = "com.looks.app.ring.STOP"
    const val ACTION_FINISHED = "com.looks.app.ring.FINISHED"
    const val EXTRA_COMMAND_ID = "commandId"
    const val EXTRA_FROM_UID = "fromUid"
    const val EXTRA_FROM_NAME = "fromName"
    const val EXTRA_CIRCLE_ID = "circleId"
    const val EXTRA_EXPIRES_AT = "expiresAt"
    private const val CHANNEL_ID = "looks_ring"
    private const val NOTIFICATION_ID = 4201
    private const val MAX_RING_MS = 20_000L
  }
}
