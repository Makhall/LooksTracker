package com.looks.app.location

import android.Manifest
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.looks.app.data.CircleCommand
import com.looks.app.data.CommandRepository
import com.looks.app.data.CommandTypes
import com.looks.app.data.FirebaseDatabaseProvider
import com.looks.app.data.HistoryRepository
import com.looks.app.data.Place
import com.looks.app.data.PlaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fused: FusedLocationProviderClient
    private lateinit var database: FirebaseDatabase
    private var policy = AdaptivePolicy()
    private val historyRepository = HistoryRepository()
    private val placeRepository = PlaceRepository()
    private val commandRepository = CommandRepository()
    @Volatile
    private var places: List<Place> = emptyList()
    private var placeJob: Job? = null
    private var commandJob: Job? = null
    private var commandStartAt = 0L
    private val handledCommands = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var session: TrackingPreferences.Session? = null
    private var locationCallback: LocationCallback? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var connectedListener: ValueEventListener? = null
    private var presenceRef: DatabaseReference? = null
    private var liveRef: DatabaseReference? = null
    private var watchRef: DatabaseReference? = null
    private var watchListener: ValueEventListener? = null
    private var heartbeatJob: Job? = null
    private var initialFixToken: CancellationTokenSource? = null
    private var trackingStarted = false
    private var stopRequestedByUser = false
    private var lastPresenceAt = 0L
    private var lastNotificationText = ""
    private var batteryLevel: Int? = null
    private var charging = false
    private var network = "-"

    override fun onCreate() {
        super.onCreate()
        LooksNotifications.ensureChannels(this)
        database = FirebaseDatabaseProvider.get()
        fused = LocationServices.getFusedLocationProviderClient(this)
        _status.value = TrackingPreferences.readStatus(this)
        _status.value = _status.value.copy(running = false, error = null)

        try {
            ServiceCompat.startForeground(
                this,
                LooksNotifications.TRACKING_NOTIFICATION_ID,
                LooksNotifications.trackingNotification(
                    this,
                    "Starting location sharing...",
                    showStopAction = false,
                ),
                foregroundServiceType(),
            )
        } catch (error: Exception) {
            updateStatus {
                it.copy(
                    running = false,
                    error = "Could not start the location service: ${error.userMessage()}",
                )
            }
            stopSelf()
            return
        }

        if (!hasLocationPermission()) {
            updateStatus {
                it.copy(
                    running = false,
                    error = "Location permission is missing. Allow it, then start sharing again.",
                )
            }
            stopSelf()
            return
        }

        registerBatteryReceiver()
        observeConnection()
        readBattery()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRequestedByUser = true
                stopTracking()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_LOCATE_NOW -> {
                if (!TrackingPreferences.isEnabled(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val saved = TrackingPreferences.session(this)
                if (saved == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (session == null) session = saved
                if (!trackingStarted) beginTracking()
                requestLocateNow()
                return START_STICKY
            }

            ACTION_START, null -> {
                if (!TrackingPreferences.isEnabled(this)) {
                    stopTracking()
                    stopSelf()
                    return START_NOT_STICKY
                }

                val saved = TrackingPreferences.session(this)
                val cid = intent?.getStringExtra(EXTRA_CID) ?: saved?.cid
                val uid = intent?.getStringExtra(EXTRA_UID) ?: saved?.uid
                val displayName = intent?.getStringExtra(EXTRA_DISPLAY_NAME)
                    ?: saved?.displayName
                val shareHistory = intent?.getBooleanExtra(
                    EXTRA_SHARE_HISTORY,
                    saved?.shareHistory ?: true,
                ) ?: saved?.shareHistory ?: true
                if (cid.isNullOrBlank() || uid.isNullOrBlank()) {
                    updateStatus {
                        it.copy(
                            running = false,
                            error = "No active circle. Join or create a circle first.",
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                session = TrackingPreferences.Session(
                    cid = cid,
                    uid = uid,
                    displayName = displayName.orEmpty().ifBlank { "You" },
                    shareHistory = shareHistory,
                )
                TrackingPreferences.saveSession(
                    this,
                    session!!,
                    enabled = true,
                )

                if (!trackingStarted) {
                    beginTracking()
                }
                return START_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun beginTracking() {
        trackingStarted = true
        lastPresenceAt = 0L
        NotificationManagerCompat.from(this)
            .cancel(LooksNotifications.RESUME_NOTIFICATION_ID)
        updateStatus {
            it.copy(
                running = true,
                startedAt = System.currentTimeMillis(),
                error = null,
            )
        }
        readBattery()
        network = readNetwork()
        policy.updateBattery(batteryLevel, charging, System.currentTimeMillis())
        armPresence()
        observeWatch()
        observePlaces()
        observeCommands()
        startHeartbeat()
        requestInitialFix()
        requestUpdates(policy.profile)
        updateNotification()
    }

    private fun requestInitialFix() {
        if (!hasLocationPermission()) return
        val token = CancellationTokenSource().also { initialFixToken = it }
        try {
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token)
                .addOnSuccessListener { location ->
                    if (trackingStarted && location != null) {
                        handleLocation(location)
                    }
                }
                .addOnFailureListener { error ->
                    updateStatus {
                        it.copy(error = "Waiting for a location fix: ${error.userMessage()}")
                    }
                }
        } catch (error: SecurityException) {
            updateStatus {
                it.copy(
                    running = false,
                    error = "Location permission was revoked. Allow it and start again.",
                )
            }
            stopSelf()
        }
    }

    private fun requestUpdates(profile: TrackingProfile) {
        if (!trackingStarted || !hasLocationPermission()) return
        val callback = locationCallback ?: object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let(::handleLocation)
            }
        }.also { locationCallback = it }

        val priority = if (profile.highAccuracy) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }
        val request = LocationRequest.Builder(priority, profile.intervalMs)
            .setMinUpdateDistanceMeters(profile.minDistanceM)
            .setMaxUpdateDelayMillis(profile.maxUpdateDelayMs)
            .setWaitForAccurateLocation(false)
            .build()

        runCatching {
            fused.removeLocationUpdates(callback)
        }
        try {
            fused.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { error ->
                    updateStatus {
                        it.copy(
                            running = false,
                            error = "Location updates stopped: ${error.userMessage()}",
                        )
                    }
                    stopSelf()
                }
        } catch (error: SecurityException) {
            updateStatus {
                it.copy(
                    running = false,
                    error = "Location permission was revoked. Allow it and start again.",
                )
            }
            stopSelf()
        }
    }

    private fun observePlaces() {
        val current = session ?: return
        placeJob?.cancel()
        placeJob = scope.launch {
            while (isActive) {
                try {
                    placeRepository.observePlaces(current.cid)
                        .collect { updated -> places = updated }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    delay(5_000L)
                }
            }
        }
    }

    /**
     * Play Services geofences are best-effort and can be delayed or dropped by
     * OEM battery managers. While the service is receiving fixes, the same
     * transition is evaluated locally and dispatched through the shared path.
     */
    private fun evaluatePlaces(sample: LocationSample) {
        val current = session ?: return
        val results = FloatArray(1)
        places.forEach { place ->
            if (place.memberUids.isNotEmpty() && current.uid !in place.memberUids) {
                return@forEach
            }
            if (!place.notifyEnter && !place.notifyExit) return@forEach

            Location.distanceBetween(
                sample.latitude,
                sample.longitude,
                place.lat,
                place.lng,
                results,
            )
            val distance = results[0]
            val previous = PlaceAlertDispatcher.readInside(this, current.cid, place.id)
            val margin = (sample.accuracyMeters ?: 0f).coerceAtLeast(25f)
            val inside = when (previous) {
                null -> distance <= place.radiusM
                true -> distance <= place.radiusM + margin
                false -> distance <= place.radiusM
            }

            if (previous == null) {
                PlaceAlertDispatcher.writeInside(this, current.cid, place.id, inside)
                return@forEach
            }
            if (inside == previous) return@forEach

            PlaceAlertDispatcher.writeInside(this, current.cid, place.id, inside)
            scope.launch {
                PlaceAlertDispatcher.dispatch(
                    context = this@TrackingService,
                    cid = current.cid,
                    uid = current.uid,
                    place = place,
                    entered = inside,
                    displayName = current.displayName,
                )
            }
        }
    }

    private fun observeCommands() {
        val current = session ?: return
        commandJob?.cancel()
        commandStartAt = System.currentTimeMillis()
        commandJob = scope.launch {
            while (isActive) {
                try {
                    commandRepository.observeFor(current.uid).collect { commands ->
                        commands
                            .filter { command ->
                                command.status != "done" &&
                                    command.timestamp >= commandStartAt - 5_000L
                            }
                            .forEach { command -> handleCommand(command) }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    delay(5_000L)
                }
            }
        }
    }

    private fun handleCommand(command: CircleCommand) {
        val current = session ?: return
        if (command.cid != current.cid) return
        if (!handledCommands.add(command.id)) return
        when (command.type) {
            CommandTypes.RING -> {
                RingCoordinator.handle(this, command)
            }
            CommandTypes.LOCATE_NOW -> {
                requestLocateNow()
            }
        }
        scope.launch {
            runCatching { commandRepository.markDone(current.uid, command.id) }
        }
    }

    private fun requestLocateNow() {
        if (!trackingStarted || !hasLocationPermission()) return
        val token = CancellationTokenSource()
        try {
            fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, token.token)
                .addOnSuccessListener { location ->
                    if (location != null) publishLocateNow(location)
                }
                .addOnFailureListener { error ->
                    updateStatus {
                        it.copy(error = "Locate now failed: ${error.userMessage()}")
                    }
                }
        } catch (error: SecurityException) {
            updateStatus {
                it.copy(error = "Location permission was revoked.")
            }
        }
    }

    private fun publishLocateNow(location: Location) {
        if (!trackingStarted) return
        val sample = location.toSample()
        val now = System.currentTimeMillis()
        readBattery()
        network = readNetwork()
        publishLive(sample, now)
        updateStatus {
            it.copy(
                lastLat = sample.latitude,
                lastLng = sample.longitude,
                lastAccuracy = sample.accuracyMeters,
                lastFixAt = now,
                batteryLevel = batteryLevel,
                charging = charging,
                network = network,
                connected = _status.value.connected,
            )
        }
        updateNotification()
    }

    private fun handleLocation(location: Location) {
        if (!trackingStarted) return
        val sample = location.toSample()
        val now = System.currentTimeMillis()

        readBattery()
        network = readNetwork()
        val batteryChanged = policy.updateBattery(batteryLevel, charging, now)
        val result = policy.onFix(sample, now)
        if (batteryChanged || result.profileChanged) {
            requestUpdates(policy.profile)
        }

        evaluatePlaces(sample)

        if (result.shouldWriteHistory && session?.shareHistory == true) {
            val cid = session?.cid
            val uid = session?.uid
            if (cid != null && uid != null) {
                scope.launch {
                    runCatching {
                        historyRepository.append(
                            cid = cid,
                            uid = uid,
                            lat = sample.latitude,
                            lng = sample.longitude,
                            accuracyMeters = sample.accuracyMeters,
                            speedMps = sample.speedMps,
                            battery = batteryLevel,
                            charging = charging,
                            timestamp = sample.timestampMs,
                        )
                    }.onSuccess {
                        policy.markHistoryWritten(now)
                    }
                }
            }
        }

        if (result.shouldUpload) {
            policy.markUploaded(sample, now)
            publishLive(sample, now)
        } else {
            updateStatus {
                it.copy(
                    lastLat = sample.latitude,
                    lastLng = sample.longitude,
                    lastAccuracy = sample.accuracyMeters,
                    lastFixAt = now,
                    motion = policy.motion,
                    profile = policy.profile.kind,
                    batteryLevel = batteryLevel,
                    charging = charging,
                    network = network,
                    connected = _status.value.connected,
                )
            }
        }
        updateNotification()
    }

    private fun publishLive(sample: LocationSample, now: Long) {
        val current = session ?: return
        val live = liveRef ?: database.getReference("live/${current.cid}/${current.uid}")
            .also { liveRef = it }

        val state = mutableMapOf<String, Any>(
            "lat" to sample.latitude,
            "lng" to sample.longitude,
            "accuracy" to sample.accuracyMeters,
            "ts" to now,
            "fixTs" to sample.timestampMs,
            "provider" to sample.provider,
            "mock" to sample.isMock,
            "charging" to charging,
            "network" to network,
            "motion" to policy.motion.name.lowercase(),
        )
        sample.speedMps?.let { state["speed"] = it }
        sample.bearing?.let { state["heading"] = it }
        batteryLevel?.let { state["battery"] = it }

        live.child("state").setValue(state)
            .addOnFailureListener { error ->
                updateStatus {
                    it.copy(
                        error = "Could not publish your location: ${error.userMessage()}",
                    )
                }
            }
        live.child("online").setValue(true)

        publishPresence(now)

        updateStatus {
            it.copy(
                lastLat = sample.latitude,
                lastLng = sample.longitude,
                lastAccuracy = sample.accuracyMeters,
                lastFixAt = now,
                lastUploadAt = now,
                uploadCount = it.uploadCount + 1,
                motion = policy.motion,
                profile = policy.profile.kind,
                batteryLevel = batteryLevel,
                charging = charging,
                network = network,
                error = null,
            )
        }
    }

    private fun publishPresence(now: Long) {
        if (now - lastPresenceAt < PRESENCE_INTERVAL_MS) return
        val current = session ?: return
        lastPresenceAt = now
        val presence = presenceRef ?: database.getReference("presence/${current.cid}/${current.uid}")
            .also { presenceRef = it }
        presence.updateChildren(
            mapOf(
                "online" to true,
                "lastSeen" to ServerValue.TIMESTAMP,
            ),
        )
    }

    private fun armPresence() {
        val current = session ?: return
        val live = database.getReference("live/${current.cid}/${current.uid}")
            .also { liveRef = it }
        val presence = database.getReference("presence/${current.cid}/${current.uid}")
            .also { presenceRef = it }

        live.child("online").setValue(true)
        live.child("liveMode").setValue(false)
        live.child("online").onDisconnect().setValue(false)
        presence.updateChildren(
            mapOf(
                "online" to true,
                "lastSeen" to ServerValue.TIMESTAMP,
            ),
        )
        presence.onDisconnect().updateChildren(
            mapOf(
                "online" to false,
                "lastSeen" to ServerValue.TIMESTAMP,
            ),
        )
        lastPresenceAt = System.currentTimeMillis()
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(PRESENCE_INTERVAL_MS)
                if (trackingStarted) {
                    publishPresence(System.currentTimeMillis())
                }
            }
        }
    }

    private fun observeConnection() {
        if (connectedListener != null) return
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                updateStatus { it.copy(connected = connected) }
                if (connected && trackingStarted) {
                    armPresence()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                updateStatus {
                    it.copy(
                        connected = false,
                        error = "Realtime Database: ${error.message}",
                    )
                }
            }
        }
        connectedListener = listener
        database.getReference(".info/connected").addValueEventListener(listener)
    }

    private fun observeWatch() {
        val current = session ?: return
        if (watchListener != null) return
        val reference = database.getReference("watch/${current.cid}/${current.uid}")
            .also { watchRef = it }
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val now = System.currentTimeMillis()
                val activeUntil = snapshot.children
                    .mapNotNull { child ->
                        child.child("expiresAt").number()?.toLong()
                    }
                    .filter { it > now }
                    .maxOrNull()
                    ?: 0L
                val active = activeUntil > now
                val viewerCount = snapshot.children.count { child ->
                    (child.child("expiresAt").number()?.toLong() ?: 0L) > now
                }

                val profileChanged = policy.setLiveUntil(activeUntil, now)
                if (profileChanged && trackingStarted) {
                    requestUpdates(policy.profile)
                }

                val live = liveRef
                    ?: database.getReference("live/${current.cid}/${current.uid}")
                        .also { liveRef = it }
                live.child("liveMode").setValue(active)
                if (active) {
                    live.child("liveUntil").setValue(activeUntil)
                } else {
                    live.child("liveUntil").removeValue()
                }

                updateStatus {
                    it.copy(
                        liveMode = active,
                        liveUntil = activeUntil.takeIf { active },
                        liveViewerCount = viewerCount,
                    )
                }
                updateNotification()
            }

            override fun onCancelled(error: DatabaseError) {
                updateStatus {
                    it.copy(error = "Watch status: ${error.message}")
                }
            }
        }
        watchListener = listener
        reference.addValueEventListener(listener)
    }

    private fun registerBatteryReceiver() {
        if (batteryReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                readBattery(intent)
                val changed = policy.updateBattery(
                    batteryLevel,
                    charging,
                    System.currentTimeMillis(),
                )
                if (changed && trackingStarted) {
                    requestUpdates(policy.profile)
                }
                updateStatus {
                    it.copy(
                        batteryLevel = batteryLevel,
                        charging = charging,
                        motion = policy.motion,
                        profile = policy.profile.kind,
                    )
                }
                updateNotification()
            }
        }
        batteryReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun readBattery(intent: Intent? = null) {
        val batteryIntent = intent ?: registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
        )
        if (batteryIntent == null) return
        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        batteryLevel = if (level >= 0 && scale > 0) {
            (level * 100) / scale
        } else {
            null
        }
        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun readNetwork(): String {
        val manager = getSystemService(ConnectivityManager::class.java) ?: return "-"
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
            ?: return "offline"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
            else -> "other"
        }
    }

    private fun updateNotification() {
        val age = ((System.currentTimeMillis() - _status.value.lastFixAt) / 1000L)
            .coerceAtLeast(0L)
        val text = when {
            _status.value.lastFixAt == 0L -> "Finding your location..."
            _status.value.liveMode -> {
                val viewers = _status.value.liveViewerCount
                "Live update - $viewers ${if (viewers == 1) "viewer" else "viewers"}"
            }
            batteryLevel != null -> "Updated ${age}s ago - ${batteryLevel}%"
            else -> "Updated ${age}s ago"
        }
        if (text == lastNotificationText) return
        lastNotificationText = text
        try {
            NotificationManagerCompat.from(this).notify(
                LooksNotifications.TRACKING_NOTIFICATION_ID,
                LooksNotifications.trackingNotification(this, text),
            )
        } catch (_: SecurityException) {
            // Notifications are disabled; the foreground service still runs
            // and Android exposes it in the task manager.
        }
    }

    private fun stopTracking() {
        if (!trackingStarted && session == null) {
            stopForegroundCompat()
            return
        }
        trackingStarted = false
        initialFixToken?.cancel()
        initialFixToken = null
        locationCallback?.let { callback ->
            runCatching { fused.removeLocationUpdates(callback) }
        }
        locationCallback = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        placeJob?.cancel()
        placeJob = null
        commandJob?.cancel()
        commandJob = null
        watchListener?.let { listener ->
            watchRef?.removeEventListener(listener)
        }
        watchListener = null
        watchRef = null

        val current = session
        presenceRef?.onDisconnect()?.cancel()
        liveRef?.child("online")?.onDisconnect()?.cancel()
        if (current != null) {
            database.getReference("presence/${current.cid}/${current.uid}")
                .updateChildren(
                    mapOf(
                        "online" to false,
                        "lastSeen" to ServerValue.TIMESTAMP,
                    ),
                )
            database.getReference("live/${current.cid}/${current.uid}/online")
                .setValue(false)
            database.getReference("live/${current.cid}/${current.uid}/liveMode")
                .setValue(false)
            database.getReference("live/${current.cid}/${current.uid}/liveUntil")
                .removeValue()
        }

        if (stopRequestedByUser) {
            TrackingPreferences.setEnabled(this, false)
            TrackingPreferences.clearSession(this)
        }

        updateStatus {
            it.copy(
                running = false,
                connected = false,
                liveMode = false,
                liveUntil = null,
                liveViewerCount = 0,
                error = null,
            )
        }
        stopForegroundCompat()
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun foregroundServiceType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        } else {
            0
        }

    private fun updateStatus(transform: (TrackingStatus) -> TrackingStatus) {
        val next = transform(_status.value)
        _status.value = next
        TrackingPreferences.saveStatus(this, next)
    }

    override fun onDestroy() {
        initialFixToken?.cancel()
        heartbeatJob?.cancel()
        locationCallback?.let { callback ->
            runCatching { fused.removeLocationUpdates(callback) }
        }
        connectedListener?.let { listener ->
            runCatching {
                database.getReference(".info/connected").removeEventListener(listener)
            }
        }
        batteryReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        batteryReceiver = null
        connectedListener = null
        locationCallback = null
        stopTracking()
        scope.cancel()
        super.onDestroy()
    }

    private fun Location.toSample(): LocationSample {
        @Suppress("DEPRECATION")
        val mock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isMock
        } else {
            isFromMockProvider
        }
        return LocationSample(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracy,
            speedMps = if (hasSpeed()) speed else null,
            bearing = if (hasBearing()) bearing else null,
            timestampMs = if (time > 0L) time else System.currentTimeMillis(),
            provider = provider ?: "unknown",
            isMock = mock,
        )
    }

    private fun Throwable.userMessage(): String =
        localizedMessage?.takeIf { it.isNotBlank() } ?: "Unknown error."

    private fun DataSnapshot.number(): Number? = value as? Number

    companion object {
        const val ACTION_START = "com.looks.app.action.START_TRACKING"
        const val ACTION_STOP = "com.looks.app.action.STOP_TRACKING"
        const val ACTION_LOCATE_NOW = "com.looks.app.action.LOCATE_NOW"
        const val EXTRA_CID = "cid"
        const val EXTRA_UID = "uid"
        const val EXTRA_DISPLAY_NAME = "display_name"
        const val EXTRA_SHARE_HISTORY = "share_history"

        private const val PRESENCE_INTERVAL_MS = 60_000L

        private val _status = MutableStateFlow(TrackingStatus())
        val status: StateFlow<TrackingStatus> = _status.asStateFlow()

        fun requestLocateNow(context: Context) {
            if (!TrackingPreferences.isEnabled(context)) return
            val intent = Intent(context, TrackingService::class.java).apply {
                action = ACTION_LOCATE_NOW
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun start(
            context: Context,
            cid: String,
            uid: String,
            displayName: String,
            shareHistory: Boolean = true,
        ) {
            TrackingPreferences.saveSession(
                context,
                TrackingPreferences.Session(cid, uid, displayName, shareHistory),
                enabled = true,
            )
            val intent = Intent(context, TrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_CID, cid)
                putExtra(EXTRA_UID, uid)
                putExtra(EXTRA_DISPLAY_NAME, displayName)
                putExtra(EXTRA_SHARE_HISTORY, shareHistory)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            TrackingPreferences.setEnabled(context, false)
            TrackingPreferences.clearSession(context)
            NotificationManagerCompat.from(context)
                .cancel(LooksNotifications.RESUME_NOTIFICATION_ID)
            context.stopService(Intent(context, TrackingService::class.java))
        }

        fun resetStatus() {
            _status.value = TrackingStatus()
        }
    }
}
