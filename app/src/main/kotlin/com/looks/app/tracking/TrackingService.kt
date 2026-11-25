package com.looks.app.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class TrackingService : Service(), LocationListener {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val db by lazy { FirebaseDatabase.getInstance() }
  private val auth by lazy { FirebaseAuth.getInstance() }
  private val firestore by lazy { FirebaseFirestore.getInstance() }
  private lateinit var locationManager: LocationManager

  @Volatile private var activeCircles: Set<String> = emptySet()
  private var uid: String? = null
  private var lastLocation: Location? = null
  private var lastPublishedAt = 0L
  private var seq = 0L
  private var updatesRequested = false

  override fun onCreate() {
    super.onCreate()
    locationManager = getSystemService(LocationManager::class.java)
    createChannel()
    TrackingState.running.value = true
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopTracking()
        return START_NOT_STICKY
      }
      else -> {
        uid = auth.currentUser?.uid
        if (uid == null) {
          stopTracking()
          return START_NOT_STICKY
        }

        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          buildNotification("Preparing location sharing"),
          ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )

        requestLocationUpdates()
        scope.launch {
          val refreshed = refreshActiveCircles()
          if (refreshed && activeCircles.isEmpty()) {
            stopTracking()
          } else {
            updateNotification()
          }
        }
      }
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    scope.cancel()
    if (updatesRequested) {
      runCatching { locationManager.removeUpdates(this) }
    }
    TrackingState.running.value = false
    super.onDestroy()
  }

  private fun requestLocationUpdates() {
    if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) !=
      android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
      return
    }
    if (updatesRequested) return
    try {
      locationManager.requestLocationUpdates(
        LocationManager.GPS_PROVIDER,
        10_000L,
        0f,
        this,
        Looper.getMainLooper(),
      )
      locationManager.requestLocationUpdates(
        LocationManager.NETWORK_PROVIDER,
        30_000L,
        0f,
        this,
        Looper.getMainLooper(),
      )
      updatesRequested = true
      runCatching {
        locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let(::onLocationChanged)
      }
    } catch (_: SecurityException) {
      stopTracking()
    }
  }

  private suspend fun refreshActiveCircles(): Boolean {
    val user = uid ?: return false
    val active = mutableSetOf<String>()
    try {
      val circles = firestore.collection("users").document(user)
        .collection("circleIndex").get().await()
      for (doc in circles.documents) {
        val prefs = db.getReference("sharePrefs/${doc.id}/$user").get().await()
        val enabled = prefs.child("liveEnabled").getValue(Boolean::class.java) == true
        val expiresAt = prefs.child("expiresAtMs").getValue(Long::class.java) ?: 0L
        if (enabled && (expiresAt == 0L || expiresAt > System.currentTimeMillis())) {
          active.add(doc.id)
        }
      }
    } catch (_: Exception) {
      // Keep the current set on transient network failure.
      return false
    }

    activeCircles = active
    for (circleId in active) {
      val presence = db.getReference("presence/$circleId/$user")
      presence.onDisconnect().setValue(
        mapOf("connected" to false, "lastSeenAtMs" to System.currentTimeMillis()),
      )
      presence.setValue(
        mapOf("connected" to true, "lastSeenAtMs" to System.currentTimeMillis()),
      )
    }
    return true
  }

  override fun onLocationChanged(location: Location) {
    if (activeCircles.isEmpty()) return
    if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return
    if (!location.hasAccuracy() || location.accuracy > 250f) return

    val ageMs = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
    if (ageMs > 120_000) return

    val now = System.currentTimeMillis()
    if (now - lastPublishedAt < 4_000) return
    lastPublishedAt = now

    val motion = when {
      location.hasSpeed() && location.speed >= 0.8f -> "moving"
      else -> compareMotion(location)
    }
    lastLocation = location
    seq += 1

    val (batteryPct, charging) = batteryState()
    val payload = mapOf(
      "lat" to location.latitude,
      "lng" to location.longitude,
      "accuracyM" to location.accuracy.toDouble(),
      "speedMps" to if (location.hasSpeed()) location.speed.toDouble() else 0.0,
      "batteryPct" to batteryPct,
      "charging" to charging,
      "motion" to motion,
      "updatedAtMs" to now,
      "seq" to seq,
    )

    val user = uid ?: return
    for (circleId in activeCircles) {
      db.getReference("live/$circleId/$user").setValue(payload).addOnFailureListener {
        // Transient failure; next fix retries.
      }
    }
  }

  private fun compareMotion(location: Location): String {
    val previous = lastLocation ?: return "still"
    val distance = previous.distanceTo(location)
    val seconds = (location.time - previous.time).coerceAtLeast(1) / 1000.0
    return if (distance / seconds >= 0.8) "moving" else "still"
  }

  private fun batteryState(): Pair<Int, Boolean> {
    val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
      status == BatteryManager.BATTERY_STATUS_FULL
    return pct to charging
  }

  private fun stopTracking() {
    val user = uid
    if (user != null) {
      for (circleId in activeCircles) {
        db.getReference("live/$circleId/$user").removeValue()
        val presence = db.getReference("presence/$circleId/$user")
        presence.onDisconnect().cancel()
        presence.setValue(
          mapOf("connected" to false, "lastSeenAtMs" to System.currentTimeMillis()),
        )
      }
    }
    activeCircles = emptySet()

    if (updatesRequested) {
      runCatching { locationManager.removeUpdates(this) }
      updatesRequested = false
    }
    ServiceCompat.stopForeground(this, Service.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun updateNotification() {
    val manager = getSystemService(NotificationManager::class.java)
    manager.notify(
      NOTIFICATION_ID,
      buildNotification("Sharing with ${activeCircles.size} circle(s)"),
    )
  }

  private fun buildNotification(text: String): Notification {
    val stopIntent = Intent(this, TrackingService::class.java).setAction(ACTION_STOP)
    val stopPending = PendingIntent.getService(
      this,
      1,
      stopIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setContentTitle("Looks is sharing your location")
      .setContentText(text)
      .setSmallIcon(android.R.drawable.ic_menu_mylocation)
      .setOngoing(true)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .addAction(0, "Stop", stopPending)
      .build()
  }

  private fun createChannel() {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(CHANNEL_ID) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ID,
          "Location sharing",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Persistent notice while Looks shares your location"
        },
      )
    }
  }

  override fun onProviderEnabled(provider: String) = Unit
  override fun onProviderDisabled(provider: String) = Unit
  @Deprecated("Deprecated in Android")
  override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

  companion object {
    const val ACTION_START = "com.looks.app.tracking.START"
    const val ACTION_REFRESH = "com.looks.app.tracking.REFRESH"
    const val ACTION_STOP = "com.looks.app.tracking.STOP"
    private const val CHANNEL_ID = "looks_tracking"
    private const val NOTIFICATION_ID = 4101
  }
}

object TrackingState {
  val running = kotlinx.coroutines.flow.MutableStateFlow(false)
}

object TrackingController {
  fun start(context: Context) {
    val intent = Intent(context, TrackingService::class.java)
      .setAction(TrackingService.ACTION_START)
    ContextCompat.startForegroundService(context, intent)
  }

  fun refresh(context: Context) {
    val intent = Intent(context, TrackingService::class.java)
      .setAction(TrackingService.ACTION_REFRESH)
    if (TrackingState.running.value) {
      context.startService(intent)
    } else {
      ContextCompat.startForegroundService(context, intent)
    }
  }

  fun stop(context: Context) {
    if (!TrackingState.running.value) return
    context.startService(
      Intent(context, TrackingService::class.java).setAction(TrackingService.ACTION_STOP),
    )
  }
}
