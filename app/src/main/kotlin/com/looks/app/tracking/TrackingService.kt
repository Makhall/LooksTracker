package com.looks.app.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.looks.app.data.Place
import com.looks.app.data.WorkerClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class TrackingService : Service(), LocationListener {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val db by lazy { FirebaseDatabase.getInstance() }
  private val auth by lazy { FirebaseAuth.getInstance() }
  private val firestore by lazy { FirebaseFirestore.getInstance() }
  private val cadence = CadenceController()
  private val geofence = GeofenceEvaluator()
  private val worker = WorkerClient()

  private lateinit var locationManager: LocationManager
  private lateinit var powerManager: PowerManager

  @Volatile private var uid: String? = null
  @Volatile private var activeCircles: Set<String> = emptySet()
  @Volatile private var placesByCircle: Map<String, List<Place>> = emptyMap()
  @Volatile private var lastPlacesRefresh = 0L
  private val historyCircles = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
  private val expiresAtByCircle = java.util.concurrent.ConcurrentHashMap<String, Long>()
  private val lastHistoryAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
  private val lastHistoryLocation =
    java.util.concurrent.ConcurrentHashMap<String, Location>()
  private val lastPruneDay = java.util.concurrent.ConcurrentHashMap<String, String>()
  private val dayFormat = SimpleDateFormat("yyyyMMdd", Locale.US)
  @Volatile private var connected = false
  @Volatile private var boosted = false
  @Volatile private var degraded = false
  @Volatile private var boostStartedAt = 0L
  @Volatile private var boostExhausted = false
  @Volatile private var stopping = false

  @Volatile private var currentIntervalMs = -1L
  @Volatile private var updatesRequested = false
  @Volatile private var lastLocation: Location? = null
  @Volatile private var lastPublishedAt = 0L
  @Volatile private var seq = 0L
  private var currentMode = TrackingStatusMode.LIVE

  private val viewerListeners =
    java.util.concurrent.ConcurrentHashMap<String, Pair<DatabaseReference, ValueEventListener>>()
  private val viewerSnapshots =
    java.util.concurrent.ConcurrentHashMap<String, DataSnapshot>()
  private var connectionListener: ValueEventListener? = null
  private var providerReceiver: BroadcastReceiver? = null

  override fun onCreate() {
    super.onCreate()
    locationManager = getSystemService(LocationManager::class.java)
    powerManager = getSystemService(PowerManager::class.java)
    createChannel()
    TrackingState.running.value = true
    registerProviderReceiver()
    listenConnection()
    startTicker()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        scope.launch { stopTracking() }
        return START_NOT_STICKY
      }
      else -> {
        uid = auth.currentUser?.uid
        if (uid == null) {
          scope.launch { stopTracking(TrackingStatusMode.INTERRUPTED, "Not signed in") }
          return START_NOT_STICKY
        }

        ServiceCompat.startForeground(
          this,
          NOTIFICATION_ID,
          buildNotification("Starting location sharing"),
          ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
        )

        if (currentIntervalMs < 0) {
          currentIntervalMs = 10_000L
          requestLocationUpdates(currentIntervalMs)
        }

        scope.launch {
          val refreshed = refreshActiveCircles()
          if (refreshed && activeCircles.isEmpty()) {
            stopTracking()
          } else {
            recompute()
          }
        }
      }
    }
    return START_NOT_STICKY
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onDestroy() {
    scope.cancel()
    if (updatesRequested) runCatching { locationManager.removeUpdates(this) }
    providerReceiver?.let { runCatching { unregisterReceiver(it) } }
    connectionListener?.let {
      db.getReference(".info/connected").removeEventListener(it)
    }
    viewerListeners.values.forEach { (ref, listener) -> ref.removeEventListener(listener) }
    viewerListeners.clear()

    TrackingState.running.value = false
    if (TrackingState.status.value.mode != TrackingStatusMode.INTERRUPTED) {
      TrackingState.status.value =
        TrackingStatus(false, TrackingStatusMode.OFF, "Location sharing off")
    }
    super.onDestroy()
  }

  private fun startTicker() {
    scope.launch {
      while (isActive) {
        delay(5_000)
        recompute()
        val now = System.currentTimeMillis()
        if (expiresAtByCircle.any { (_, expiresAt) -> expiresAt in 1..now }) {
          val refreshed = refreshActiveCircles()
          if (refreshed && activeCircles.isEmpty()) {
            stopTracking()
            return@launch
          }
        }
        if (now - lastPlacesRefresh > 60_000L) {
          refreshPlaces()
        }
      }
    }
  }

  private fun listenConnection() {
    val ref = db.getReference(".info/connected")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        connected = snapshot.getValue(Boolean::class.java) == true
        Log.i(TAG, "connected=$connected")
        if (connected) {
          lastLocation?.let { location ->
            val age = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
            if (age <= 120_000) publish(location, force = true)
          }
          scope.launch { refreshPresence() }
          recompute()
        } else {
          updateStatus(currentMode, "No network - updates paused")
        }
      }

      override fun onCancelled(error: DatabaseError) {
        connected = false
      }
    }
    ref.addValueEventListener(listener)
    connectionListener = listener
  }

  private fun registerProviderReceiver() {
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        recompute()
      }
    }
    ContextCompat.registerReceiver(
      this,
      receiver,
      IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
      ContextCompat.RECEIVER_NOT_EXPORTED,
    )
    providerReceiver = receiver
  }

  private fun recompute() {
    if (uid == null) return

    if (!hasLocationPermission()) {
      scope.launch {
        stopTracking(TrackingStatusMode.INTERRUPTED, "Location permission removed")
      }
      return
    }

    if (!providersEnabled()) {
      updateStatus(TrackingStatusMode.INTERRUPTED, "Location is off - not updating")
      return
    }

    val (batteryPct, charging) = batteryState()
    val nowDegraded = (batteryPct in 1..14 && !charging) || thermalDegraded()
    if (nowDegraded != degraded) {
      degraded = nowDegraded
      Log.i(
        TAG,
        "degraded=$degraded battery=$batteryPct charging=$charging thermal=${powerManager.currentThermalStatus}",
      )
    }

    val nowBoosted = computeBoost()
    if (nowBoosted != boosted) {
      boosted = nowBoosted
      Log.i(TAG, "boost=$boosted")
    }

    if (!connected) {
      updateStatus(currentMode, "No network - updates paused")
      return
    }

    applyDecision(cadence.decide(boosted, degraded))
  }

  private fun applyDecision(decision: CadenceState) {
    if (decision.intervalMs != currentIntervalMs) {
      requestLocationUpdates(decision.intervalMs)
      Log.i(
        TAG,
        "cadence mode=${decision.mode} interval=${decision.intervalMs} boost=${decision.boosted} degraded=${decision.degraded}",
      )
    }
    currentMode = when (decision.mode) {
      TrackingMode.BOOST -> TrackingStatusMode.BOOST
      TrackingMode.MOVING, TrackingMode.STILL -> TrackingStatusMode.LIVE
      TrackingMode.POWER_SAVE -> TrackingStatusMode.POWER_SAVE
    }
    updateStatus(
      currentMode,
      "${decision.mode.label} (${decision.intervalMs / 1000} s)",
    )
  }

  private fun requestLocationUpdates(intervalMs: Long) {
    if (!hasLocationPermission()) return
    if (updatesRequested) {
      runCatching { locationManager.removeUpdates(this) }
    }
    try {
      locationManager.requestLocationUpdates(
        LocationManager.GPS_PROVIDER,
        intervalMs,
        0f,
        this,
        Looper.getMainLooper(),
      )
      locationManager.requestLocationUpdates(
        LocationManager.NETWORK_PROVIDER,
        maxOf(intervalMs, 30_000L),
        0f,
        this,
        Looper.getMainLooper(),
      )
      updatesRequested = true
      currentIntervalMs = intervalMs
    } catch (_: SecurityException) {
      scope.launch {
        stopTracking(TrackingStatusMode.INTERRUPTED, "Location permission removed")
      }
    }
  }

  override fun onLocationChanged(location: Location) {
    if (uid == null) return
    if (!validFix(location)) return

    lastLocation = location
    val sample = LocationSample(
      lat = location.latitude,
      lng = location.longitude,
      accuracyM = location.accuracy.toDouble(),
      speedMps = if (location.hasSpeed()) location.speed else null,
      capturedAtMs = location.time,
    )
    val baseMode = cadence.onFix(sample)

    val geofencePlaces = placesByCircle.values.flatten()
    if (geofencePlaces.isNotEmpty()) {
      for (transition in geofence.onFix(geofencePlaces, sample)) {
        scope.launch { sendGeofence(transition) }
      }
    }

    recordHistory(location)

    if (!connected) {
      updateStatus(currentMode, "No network - updates paused")
      return
    }

    val decision = cadence.decide(boosted, degraded)
    applyDecision(decision)

    val now = System.currentTimeMillis()
    if (now - lastPublishedAt < decision.intervalMs) return
    publish(location, force = false, moving = baseMode == TrackingMode.MOVING)
  }

  private fun validFix(location: Location): Boolean {
    if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) return false
    if (!location.hasAccuracy() || location.accuracy > 250f) return false
    val ageMs =
      (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000
    return ageMs <= 120_000
  }

  private fun publish(location: Location, force: Boolean, moving: Boolean = false) {
    if (!connected) return
    val user = uid ?: return
    val now = System.currentTimeMillis()
    if (!force && now - lastPublishedAt < currentIntervalMs) return

    seq += 1
    val (batteryPct, charging) = batteryState()
    val motion = when {
      moving -> "moving"
      location.hasSpeed() && location.speed >= 0.8f -> "moving"
      else -> "still"
    }

    val payload = mapOf(
      "lat" to location.latitude,
      "lng" to location.longitude,
      "accuracyM" to location.accuracy.toDouble(),
      "speedMps" to if (location.hasSpeed()) location.speed.toDouble() else 0.0,
      "batteryPct" to batteryPct,
      "charging" to charging,
      "motion" to motion,
      "updatedAtMs" to location.time,
      "serverUpdatedAtMs" to ServerValue.TIMESTAMP,
      "degraded" to degraded,
      "cadenceSec" to (currentIntervalMs / 1000).toInt(),
      "seq" to seq,
    )

    for (circleId in activeCircles) {
      db.getReference("live/$circleId/$user").setValue(payload).addOnFailureListener {
        Log.w(TAG, "publish failed for $circleId")
      }
    }
    lastPublishedAt = now
    Log.d(TAG, "published seq=$seq acc=${location.accuracy} circles=${activeCircles.size}")
  }

  private suspend fun refreshActiveCircles(): Boolean {
    val user = uid ?: return false
    val active = mutableSetOf<String>()
    val history = mutableSetOf<String>()
    val expiries = mutableMapOf<String, Long>()
    try {
      val circles = firestore.collection("users").document(user)
        .collection("circleIndex").get().await()
      for (doc in circles.documents) {
        val prefs = db.getReference("sharePrefs/${doc.id}/$user").get().await()
        val enabled = prefs.child("liveEnabled").getValue(Boolean::class.java) == true
        val expiresAt = prefs.child("expiresAtMs").getValue(Long::class.java) ?: 0L
        val historyEnabled = prefs.child("historyRecordEnabled").getValue(Boolean::class.java) == true
        if (enabled && (expiresAt == 0L || expiresAt > System.currentTimeMillis())) {
          active.add(doc.id)
          expiries[doc.id] = expiresAt
          if (historyEnabled) history.add(doc.id)
        }
      }
    } catch (_: Exception) {
      Log.w(TAG, "failed to refresh active circles")
      return false
    }

    val previous = activeCircles
    val removed = previous - active
    for (circleId in removed) {
      db.getReference("live/$circleId/$user").removeValue()
      val presence = db.getReference("presence/$circleId/$user")
      presence.onDisconnect().cancel()
      presence.setValue(
        mapOf("connected" to false, "lastSeenAtMs" to System.currentTimeMillis()),
      )
    }

    activeCircles = active
    expiresAtByCircle.clear()
    expiresAtByCircle.putAll(expiries)
    historyCircles.clear()
    historyCircles.addAll(history)
    syncViewerListeners(active)
    refreshPresence()
    refreshPlaces()
    return true
  }

  private suspend fun refreshPlaces() {
    val updated = mutableMapOf<String, List<Place>>()
    for (circleId in activeCircles) {
      try {
        val docs = firestore.collection("circles").document(circleId)
          .collection("places").get().await()
        updated[circleId] = docs.documents.mapNotNull { doc ->
          val lat = doc.getDouble("lat") ?: return@mapNotNull null
          val lng = doc.getDouble("lng") ?: return@mapNotNull null
          Place(
            id = doc.id,
            circleId = circleId,
            name = doc.getString("name") ?: "Place",
            lat = lat,
            lng = lng,
            radiusM = doc.getDouble("radiusM") ?: 200.0,
            alertOnEnter = doc.getBoolean("alertOnEnter") ?: true,
            alertOnExit = doc.getBoolean("alertOnExit") ?: true,
            dwellSeconds = (doc.getLong("dwellSeconds") ?: 60L).toInt(),
          )
        }
      } catch (_: Exception) {
        placesByCircle[circleId]?.let { updated[circleId] = it }
      }
    }
    placesByCircle = updated
    lastPlacesRefresh = System.currentTimeMillis()
  }
  private fun syncViewerListeners(active: Set<String>) {
    val removed = viewerListeners.keys - active
    removed.forEach { circleId ->
      viewerListeners.remove(circleId)?.let { (ref, listener) ->
        ref.removeEventListener(listener)
      }
      viewerSnapshots.remove(circleId)
    }

    for (circleId in active) {
      if (viewerListeners.containsKey(circleId)) continue
      val ref = db.getReference("viewerSessions/$circleId")
      val listener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
          viewerSnapshots[circleId] = snapshot
          recompute()
        }

        override fun onCancelled(error: DatabaseError) {
          viewerSnapshots.remove(circleId)
        }
      }
      ref.addValueEventListener(listener)
      viewerListeners[circleId] = ref to listener
    }
  }

  private fun computeBoost(): Boolean {
    val user = uid ?: return false
    val now = System.currentTimeMillis()
    val hasViewer = viewerSnapshots.values.any { snapshot ->
      snapshot.children.any { child ->
        val viewerUid = child.key
        val expiresAt = (child.child("expiresAtMs").value as? Number)?.toLong() ?: 0L
        viewerUid != null && viewerUid != user && expiresAt > now
      }
    }

    if (!hasViewer) {
      boostStartedAt = 0L
      boostExhausted = false
      return false
    }

    if (boostStartedAt == 0L) boostStartedAt = now
    if (now - boostStartedAt > 120_000L) boostExhausted = true
    return !boostExhausted
  }

  private suspend fun refreshPresence() {
    val user = uid ?: return
    for (circleId in activeCircles) {
      val presence = db.getReference("presence/$circleId/$user")
      presence.onDisconnect().setValue(
        mapOf("connected" to false, "lastSeenAtMs" to System.currentTimeMillis()),
      )
      presence.setValue(
        mapOf("connected" to true, "lastSeenAtMs" to System.currentTimeMillis()),
      )
    }
  }

  private suspend fun sendGeofence(transition: GeofenceTransition) {
    try {
      worker.sendGeofenceEvent(
        eventId = transition.eventId,
        circleId = transition.place.circleId,
        placeId = transition.place.id,
        type = transition.type,
        atMs = transition.atMs,
        lat = transition.lat,
        lng = transition.lng,
        accuracyM = transition.accuracyM,
      )
      Log.i(TAG, "geofence ${transition.type} ${transition.place.name}")
    } catch (t: Throwable) {
      Log.w(TAG, "geofence send failed: ${t.message}")
    }
  }

  private fun recordHistory(location: Location) {
    if (historyCircles.isEmpty()) return
    val user = uid ?: return
    val now = System.currentTimeMillis()
    val day = dayFormat.format(Date(now))

    for (circleId in historyCircles) {
      val lastAt = lastHistoryAt[circleId] ?: 0L
      val lastLocation = lastHistoryLocation[circleId]
      val elapsed = now - lastAt
      if (elapsed < 30_000L) continue
      val moved = lastLocation?.distanceTo(location)?.toDouble() ?: Double.MAX_VALUE
      if (elapsed < 60_000L && moved < 75.0) continue

      val sampleId = now.toString()
      db.getReference("history/$circleId/$user/$day/$sampleId")
        .setValue(
          mapOf(
            "lat" to location.latitude,
            "lng" to location.longitude,
            "accuracyM" to location.accuracy.toDouble(),
            "updatedAtMs" to location.time,
          ),
        )
        .addOnFailureListener { Log.w(TAG, "history write failed for $circleId") }

      lastHistoryAt[circleId] = now
      lastHistoryLocation[circleId] = location
      pruneHistory(circleId, user, now)
    }
  }

  private fun pruneHistory(circleId: String, user: String, now: Long) {
    val today = dayFormat.format(Date(now))
    if (lastPruneDay[circleId] == today) return
    lastPruneDay[circleId] = today
    val oldDay = dayFormat.format(Date(now - 7 * 24 * 3600_000L))
    db.getReference("history/$circleId/$user/$oldDay").removeValue()
  }

  private fun updateStatus(mode: TrackingStatusMode, detail: String) {
    val current = TrackingState.status.value
    if (current.mode == mode && current.detail == detail) return
    currentMode = mode
    TrackingState.status.value = TrackingStatus(true, mode, detail)
    getSystemService(NotificationManager::class.java)
      .notify(NOTIFICATION_ID, buildNotification(detail))
  }

  private suspend fun stopTracking(
    finalMode: TrackingStatusMode = TrackingStatusMode.OFF,
    detail: String = "Location sharing off",
  ) {
    if (stopping) return
    stopping = true

    val user = uid
    if (user != null) {
      withTimeoutOrNull(4_000) {
        for (circleId in activeCircles) {
          try {
            val prefs = db.getReference("sharePrefs/$circleId/$user").get().await()
            val historyRecord =
              prefs.child("historyRecordEnabled").getValue(Boolean::class.java) == true
            val historyVisible =
              prefs.child("historyVisible").getValue(Boolean::class.java) == true
            db.getReference("sharePrefs/$circleId/$user").setValue(
              mapOf(
                "liveEnabled" to false,
                "historyRecordEnabled" to historyRecord,
                "historyVisible" to historyVisible,
                "expiresAtMs" to 0L,
                "updatedAtMs" to System.currentTimeMillis(),
              ),
            ).await()
          } catch (_: Exception) {
            // Best effort; the server-side read rules still block expired sharing.
          }
          runCatching { db.getReference("live/$circleId/$user").removeValue().await() }
          val presence = db.getReference("presence/$circleId/$user")
          presence.onDisconnect().cancel()
          runCatching {
            presence.setValue(
              mapOf("connected" to false, "lastSeenAtMs" to System.currentTimeMillis()),
            ).await()
          }
        }
      }
    }
    historyCircles.clear()
    activeCircles = emptySet()
    viewerListeners.values.forEach { (ref, listener) -> ref.removeEventListener(listener) }
    viewerListeners.clear()
    viewerSnapshots.clear()

    if (updatesRequested) {
      runCatching { locationManager.removeUpdates(this) }
      updatesRequested = false
    }

    TrackingState.status.value = TrackingStatus(false, finalMode, detail)
    ServiceCompat.stopForeground(this, Service.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun hasLocationPermission(): Boolean {
    val fine = ContextCompat.checkSelfPermission(
      this,
      android.Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      this,
      android.Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  private fun providersEnabled(): Boolean =
    locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
      locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

  private fun thermalDegraded(): Boolean =
    Build.VERSION.SDK_INT >= 29 &&
      powerManager.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE

  private fun batteryState(): Pair<Int, Boolean> {
    val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) level * 100 / scale else 0
    val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    val charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_FULL
    return pct to charging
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
    private const val TAG = "LooksTracking"
  }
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
