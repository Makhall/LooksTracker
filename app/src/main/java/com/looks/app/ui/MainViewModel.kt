package com.looks.app.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import com.looks.app.BuildConfig
import com.looks.app.data.CircleApi
import com.looks.app.data.CircleApiException
import com.looks.app.data.CircleCommand
import com.looks.app.data.CircleData
import com.looks.app.data.CircleEvent
import com.looks.app.data.CircleEventsRepository
import com.looks.app.data.CircleMember
import com.looks.app.data.CircleRepository
import com.looks.app.data.CircleSummary
import com.looks.app.data.CommandRateLimiter
import com.looks.app.data.CommandRepository
import com.looks.app.data.CommandTypes
import com.looks.app.data.DeviceTokens
import com.looks.app.data.FirebaseDatabaseProvider
import com.looks.app.data.HistoryAnalytics
import com.looks.app.data.HistoryPoint
import com.looks.app.data.HistoryRepository
import com.looks.app.data.HistorySegment
import com.looks.app.data.InviteInfo
import com.looks.app.data.LiveLocationRepository
import com.looks.app.data.LiveMember
import com.looks.app.data.Place
import com.looks.app.data.PlaceDraft
import com.looks.app.data.PlaceRepository
import com.looks.app.data.ProfileRepository
import com.looks.app.data.UserProfile
import com.looks.app.location.AddressResolver
import com.looks.app.location.GeofenceManager
import com.looks.app.location.PlaceNotifications
import com.looks.app.location.RingCoordinator
import com.looks.app.location.RingPermissions
import com.looks.app.location.TrackingPreferences
import com.looks.app.location.TrackingService
import com.looks.app.location.TrackingStatus
import com.looks.app.ui.theme.ThemeMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class AppStage {
    Loading,
    Welcome,
    Identity,
    Permissions,
    Home,
    Map,
    History,
    Places,
    PlaceEditor,
    CircleSetup,
    CircleManage,
    Settings,
    Error,
}

data class PermissionSnapshot(
    val notifications: Boolean = false,
    val fineLocation: Boolean = false,
    val backgroundLocation: Boolean = false,
    val activityRecognition: Boolean = false,
    val dndAccess: Boolean = false,
    val fullScreenIntent: Boolean = true,
)

data class MainUiState(
    val stage: AppStage = AppStage.Loading,
    val uid: String? = null,
    val profile: UserProfile? = null,
    val circle: CircleSummary? = null,
    val members: List<CircleMember> = emptyList(),
    val invite: InviteInfo? = null,
    val circleBusy: Boolean = false,
    val circleError: String? = null,
    val projectId: String = FirebaseApp.getInstance().options.projectId.orEmpty(),
    val rtdbConnected: Boolean = false,
    val appCheckProvider: String = if (BuildConfig.DEBUG) "Not enforced (debug)" else "Play Integrity",
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val tracking: TrackingStatus = TrackingStatus(),
    val liveMembers: Map<String, LiveMember> = emptyMap(),
    val selectedMemberUid: String? = null,
    val selectedAddress: String? = null,
    val addressLoading: Boolean = false,
    val liveWatchTargets: Set<String> = emptySet(),
    val liveCircleUntil: Long? = null,
    val watchError: String? = null,
    val ringNotice: String? = null,
    val ringError: String? = null,
    val ringSending: Boolean = false,
    val locateNotice: String? = null,
    val locateRequestedAt: Map<String, Long> = emptyMap(),
    val locateSending: Set<String> = emptySet(),
    val historyMemberUid: String? = null,
    val historyDayStart: Long = 0L,
    val historyPoints: List<HistoryPoint> = emptyList(),
    val historySegments: List<HistorySegment> = emptyList(),
    val historyLoading: Boolean = false,
    val historyError: String? = null,
    val historyNotice: String? = null,
    val historySelectedPointId: String? = null,
    val historySelectedAddress: String? = null,
    val historyAddressLoading: Boolean = false,
    val historyPlaying: Boolean = false,
    val historyPlaybackSpeed: Float = 1f,
    val historyPlaybackIndex: Int = 0,
    val historyRetentionDays: Int = 7,
    val places: List<Place> = emptyList(),
    val placesLoading: Boolean = false,
    val placesError: String? = null,
    val editingPlace: Place? = null,
    val placeSaving: Boolean = false,
    val placeError: String? = null,
    val recentEvents: List<CircleEvent> = emptyList(),
    val isBusy: Boolean = false,
    val error: String? = null,
) {
    val isOwner: Boolean
        get() = circle != null && uid == circle.ownerUid
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val auth = FirebaseAuth.getInstance()
    private val database = FirebaseDatabaseProvider.get()
    private val profileRepository = ProfileRepository()
    private val circleRepository = CircleRepository()
    private val circleApi = CircleApi()
    private val liveLocationRepository = LiveLocationRepository()
    private val historyRepository = HistoryRepository()
    private val placeRepository = PlaceRepository()
    private val circleEventsRepository = CircleEventsRepository()
    private val addressResolver = AddressResolver(appContext)
    private val preferences = appContext.getSharedPreferences("looks", Context.MODE_PRIVATE)

    private var liveJob: Job? = null
    private var addressJob: Job? = null
    private var historyJob: Job? = null
    private var historyAddressJob: Job? = null
    private var historyPlaybackJob: Job? = null
    private var placeJob: Job? = null
    private var eventJob: Job? = null
    private var commandJob: Job? = null
    private var commandStartAt = 0L
    private val handledCommands = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val commandRepository = CommandRepository()
    private val commandRateLimiter = CommandRateLimiter(
        appContext.getSharedPreferences("looks_commands", Context.MODE_PRIVATE),
    )
    private var watchJob: Job? = null
    private val watchSessions = mutableMapOf<String, WatchSession>()
    private var selectedAddressAt: Long = 0L

    private val _themeMode = MutableStateFlow(
        ThemeMode.from(preferences.getString("theme_mode", null)),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        handleAuthState(firebaseAuth.currentUser?.uid)
    }

    private val connectedListener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
            _uiState.update {
                it.copy(rtdbConnected = snapshot.getValue(Boolean::class.java) == true)
            }
        }

        override fun onCancelled(error: DatabaseError) {
            _uiState.update {
                it.copy(rtdbConnected = false, error = error.message)
            }
        }
    }

    init {
        auth.addAuthStateListener(authListener)
        database.getReference(".info/connected").addValueEventListener(connectedListener)
        _uiState.update {
            it.copy(tracking = TrackingPreferences.readStatus(appContext))
        }
        viewModelScope.launch {
            TrackingService.status.collect { status ->
                _uiState.update { state ->
                    val merged = when {
                        status.running -> status
                        status.lastFixAt > 0L -> status
                        status.error != null -> state.tracking.copy(
                            running = false,
                            connected = false,
                            error = status.error,
                        )
                        else -> state.tracking
                    }
                    state.copy(tracking = merged)
                }
            }
        }
        refreshPermissions()
    }

    fun onGetStarted() {
        if (auth.currentUser != null) {
            loadProfile(auth.currentUser!!.uid)
            return
        }

        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                auth.signInAnonymously().await()
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        stage = AppStage.Welcome,
                        isBusy = false,
                        error = error.localizedMessage
                            ?: "Anonymous sign-in failed. Enable Anonymous in Firebase Auth.",
                    )
                }
            }
        }
    }

    fun saveProfile(displayName: String, avatarEmoji: String, avatarColor: String) {
        val uid = _uiState.value.uid ?: return
        val name = displayName.trim()
        if (name.isEmpty()) {
            _uiState.update { it.copy(error = "Enter a display name.") }
            return
        }

        val safeName = name.take(30)
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            try {
                val isNew = _uiState.value.profile == null
                profileRepository.saveProfile(
                    uid = uid,
                    displayName = safeName,
                    avatarEmoji = avatarEmoji,
                    avatarColor = avatarColor,
                    isNew = isNew,
                )
                _uiState.update {
                    it.copy(
                        profile = UserProfile(
                            uid = uid,
                            displayName = safeName,
                            avatarEmoji = avatarEmoji,
                            avatarColor = avatarColor,
                        ),
                        stage = AppStage.Permissions,
                        isBusy = false,
                        error = null,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        error = error.localizedMessage ?: "Could not save your profile.",
                    )
                }
            }
        }
    }

    fun onPermissionsContinue() {
        _uiState.update { it.copy(stage = AppStage.Home) }
    }

    fun startTracking() {
        val profile = _uiState.value.profile
        val cid = _uiState.value.circle?.id
        if (profile == null || cid == null) {
            setTrackingError("Create or join a circle before sharing your location.")
            return
        }

        val permissions = readPermissions()
        if (!permissions.fineLocation) {
            setTrackingError("Allow location access before starting.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !permissions.notifications
        ) {
            setTrackingError(
                "Allow notifications so Android can show the location-sharing notice.",
            )
            return
        }

        startTrackingInternal(profile, cid)
    }

    fun stopTracking() {
        TrackingService.stop(appContext)
        _uiState.update {
            it.copy(
                tracking = it.tracking.copy(
                    running = false,
                    connected = false,
                    error = null,
                ),
            )
        }
    }

    private fun startTrackingInternal(profile: UserProfile, cid: String) {
        try {
            val shareHistory = _uiState.value.members
                .firstOrNull { it.uid == profile.uid }
                ?.shareHistory
                ?: true
            TrackingService.start(
                context = appContext,
                cid = cid,
                uid = profile.uid,
                displayName = profile.displayName,
                shareHistory = shareHistory,
            )
            _uiState.update {
                it.copy(tracking = it.tracking.copy(error = null))
            }
        } catch (error: Exception) {
            TrackingPreferences.setEnabled(appContext, false)
            setTrackingError(
                error.localizedMessage
                    ?: "Android did not allow the location service to start.",
            )
        }
    }

    private fun setTrackingError(message: String) {
        _uiState.update {
            it.copy(tracking = it.tracking.copy(error = message))
        }
    }

    private fun maybeResumeTracking(profile: UserProfile, cid: String) {
        if (!TrackingPreferences.isEnabled(appContext)) return
        if (TrackingService.status.value.running) return
        val permissions = readPermissions()
        if (!permissions.fineLocation) {
            setTrackingError("Sharing is paused. Allow location access to resume.")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !permissions.notifications
        ) {
            setTrackingError("Sharing is paused. Allow notifications to resume.")
            return
        }
        startTrackingInternal(profile, cid)
    }

    fun openMap() {
        if (_uiState.value.circle == null) return
        _uiState.update {
            it.copy(stage = AppStage.Map, watchError = null)
        }
    }

    fun closeMap() {
        stopAllLiveWatches()
        _uiState.update {
            it.copy(
                stage = AppStage.Home,
                selectedMemberUid = null,
                selectedAddress = null,
                addressLoading = false,
                watchError = null,
            )
        }
    }

    fun openHistory(memberUid: String? = null) {
        val state = _uiState.value
        if (state.circle == null) return
        val targetUid = memberUid ?: state.uid ?: return
        stopHistoryPlayback(resolveAddress = false)
        historyJob?.cancel()
        _uiState.update {
            it.copy(
                stage = AppStage.History,
                historyMemberUid = targetUid,
                historyDayStart = dayStart(LocalDate.now()),
                historyRetentionDays = state.profile?.historyRetentionDays ?: 7,
                historyError = null,
                historyNotice = null,
                historyPlaying = false,
            )
        }
        loadHistory()
    }

    fun closeHistory() {
        stopHistoryPlayback(resolveAddress = false)
        historyJob?.cancel()
        historyJob = null
        historyAddressJob?.cancel()
        historyAddressJob = null
        _uiState.update {
            it.copy(
                stage = AppStage.Map,
                historyPlaying = false,
                historyAddressLoading = false,
            )
        }
    }

    fun openPlaces() {
        if (_uiState.value.circle == null) return
        _uiState.update {
            it.copy(
                stage = AppStage.Places,
                placesError = null,
                placesLoading = placeJob?.isActive != true,
            )
        }
    }

    fun closePlaces() {
        _uiState.update { it.copy(stage = AppStage.Home) }
    }

    fun openPlaceEditor(placeId: String? = null) {
        val place = placeId?.let { id -> _uiState.value.places.firstOrNull { it.id == id } }
        _uiState.update {
            it.copy(
                stage = AppStage.PlaceEditor,
                editingPlace = place,
                placeError = null,
            )
        }
    }

    fun closePlaceEditor() {
        _uiState.update {
            it.copy(
                stage = AppStage.Places,
                editingPlace = null,
                placeError = null,
            )
        }
    }

    fun savePlace(draft: PlaceDraft) {
        val cid = _uiState.value.circle?.id ?: return
        val uid = _uiState.value.uid ?: return
        val name = draft.name.trim()
        if (name.isEmpty()) {
            _uiState.update { it.copy(placeError = "Enter a place name.") }
            return
        }
        if (draft.radiusM < 100f || draft.radiusM > 1000f) {
            _uiState.update { it.copy(placeError = "Radius must be 100-1000 m.") }
            return
        }

        _uiState.update { it.copy(placeSaving = true, placeError = null) }
        viewModelScope.launch {
            try {
                placeRepository.savePlace(
                    cid = cid,
                    uid = uid,
                    draft = draft.copy(name = name.take(40)),
                )
                _uiState.update {
                    it.copy(
                        placeSaving = false,
                        stage = AppStage.Places,
                        editingPlace = null,
                        placeError = null,
                        placesLoading = true,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        placeSaving = false,
                        placeError = error.userMessage(),
                    )
                }
            }
        }
    }

    fun deletePlace(place: Place) {
        val cid = _uiState.value.circle?.id ?: return
        viewModelScope.launch {
            try {
                placeRepository.deletePlace(cid, place.id)
                _uiState.update { it.copy(placesError = null) }
            } catch (error: Exception) {
                _uiState.update { it.copy(placesError = error.userMessage()) }
            }
        }
    }

    fun testPlace(place: Place) {
        PlaceNotifications.showTest(appContext, place)
    }

    private fun startPlaceObserver(cid: String) {
        val uid = _uiState.value.uid ?: return
        placeJob?.cancel()
        eventJob?.cancel()
        _uiState.update { it.copy(placesLoading = true) }

        placeJob = viewModelScope.launch {
            placeRepository.observePlaces(cid)
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            placesLoading = false,
                            placesError = error.userMessage(),
                        )
                    }
                }
                .collect { places ->
                    _uiState.update {
                        it.copy(
                            places = places,
                            placesLoading = false,
                            placesError = null,
                        )
                    }
                    GeofenceManager.sync(appContext, cid, uid, places)
                }
        }

        eventJob = viewModelScope.launch {
            circleEventsRepository.observeRecent(cid)
                .catch { error ->
                    _uiState.update {
                        it.copy(placesError = "Circle activity: ${error.userMessage()}")
                    }
                }
                .collect { events ->
                    _uiState.update { it.copy(recentEvents = events) }
                }
        }
    }

    private fun stopPlaceObserver() {
        placeJob?.cancel()
        eventJob?.cancel()
        placeJob = null
        eventJob = null
        _uiState.update {
            it.copy(
                places = emptyList(),
                placesLoading = false,
                editingPlace = null,
                placeSaving = false,
                recentEvents = emptyList(),
            )
        }
    }

    fun selectHistoryMember(uid: String) {
        _uiState.update {
            it.copy(
                historyMemberUid = uid,
                historyError = null,
                historyNotice = null,
            )
        }
        loadHistory()
    }

    fun selectHistoryDay(dayStartMs: Long) {
        _uiState.update {
            it.copy(
                historyDayStart = dayStartMs,
                historyError = null,
                historyNotice = null,
            )
        }
        loadHistory()
    }

    fun selectHistoryPoint(pointId: String) {
        val state = _uiState.value
        val index = state.historyPoints.indexOfFirst { it.id == pointId }
        if (index < 0) return
        stopHistoryPlayback(resolveAddress = false)
        _uiState.update {
            it.copy(
                historySelectedPointId = pointId,
                historyPlaybackIndex = index,
                historySelectedAddress = null,
                historyAddressLoading = true,
            )
        }
        resolveHistoryAddress(state.historyPoints[index])
    }

    fun selectHistorySegment(segment: HistorySegment) {
        selectHistoryPoint(segment.representative.id)
    }

    fun setHistoryPlaybackIndex(index: Int) {
        val points = _uiState.value.historyPoints
        if (points.isEmpty()) return
        val safeIndex = index.coerceIn(0, points.lastIndex)
        _uiState.update {
            it.copy(
                historyPlaybackIndex = safeIndex,
                historySelectedPointId = points[safeIndex].id,
            )
        }
    }

    fun setHistoryPlaybackSpeed(speed: Float) {
        _uiState.update {
            it.copy(historyPlaybackSpeed = speed.coerceIn(1f, 4f))
        }
    }

    fun toggleHistoryPlayback() {
        if (_uiState.value.historyPlaying) {
            stopHistoryPlayback(resolveAddress = true)
        } else {
            startHistoryPlayback()
        }
    }

    fun deleteMyHistory() {
        val state = _uiState.value
        val cid = state.circle?.id ?: return
        val uid = state.uid ?: return
        _uiState.update {
            it.copy(historyLoading = true, historyError = null, historyNotice = null)
        }
        viewModelScope.launch {
            try {
                historyRepository.deleteAllForUser(cid, uid)
                _uiState.update {
                    it.copy(
                        historyNotice = "Your history for this circle was deleted.",
                        historySelectedPointId = null,
                        historySelectedAddress = null,
                    )
                }
                loadHistory()
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        historyLoading = false,
                        historyError = error.userMessage(),
                    )
                }
            }
        }
    }

    fun saveHistoryRetention(days: Int) {
        val uid = _uiState.value.uid ?: return
        val safeDays = days.coerceIn(7, 90)
        viewModelScope.launch {
            try {
                profileRepository.saveHistoryRetention(uid, safeDays)
                _uiState.update { state ->
                    state.copy(
                        profile = state.profile?.copy(historyRetentionDays = safeDays),
                        historyRetentionDays = safeDays,
                    )
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(error = error.userMessage()) }
            }
        }
    }

    private fun loadHistory() {
        val state = _uiState.value
        val cid = state.circle?.id ?: return
        val uid = state.historyMemberUid ?: return
        val start = state.historyDayStart
        if (start <= 0L) return

        historyJob?.cancel()
        stopHistoryPlayback(resolveAddress = false)
        historyAddressJob?.cancel()
        historyAddressJob = null
        val zone = ZoneId.systemDefault()
        val end = Instant.ofEpochMilli(start)
            .atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

        _uiState.update {
            it.copy(
                historyLoading = true,
                historyError = null,
                historyPoints = emptyList(),
                historySegments = emptyList(),
                historySelectedPointId = null,
                historySelectedAddress = null,
                historyAddressLoading = false,
                historyPlaybackIndex = 0,
                historyPlaying = false,
            )
        }

        historyJob = viewModelScope.launch {
            try {
                val points = historyRepository.loadDay(cid, uid, start, end)
                val segments = HistoryAnalytics.segments(points)
                val first = points.firstOrNull()
                _uiState.update {
                    it.copy(
                        historyLoading = false,
                        historyPoints = points,
                        historySegments = segments,
                        historyPlaybackIndex = 0,
                        historySelectedPointId = first?.id,
                        historyAddressLoading = first != null,
                        historyError = null,
                    )
                }
                first?.let(::resolveHistoryAddress)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        historyLoading = false,
                        historyError = error.userMessage(),
                    )
                }
            }
        }
    }

    private fun startHistoryPlayback() {
        val state = _uiState.value
        val points = state.historyPoints
        if (points.isEmpty()) return
        if (state.historyPlaybackIndex >= points.lastIndex) {
            setHistoryPlaybackIndex(0)
        }
        _uiState.update { it.copy(historyPlaying = true) }
        historyPlaybackJob?.cancel()
        historyPlaybackJob = viewModelScope.launch {
            while (isActive) {
                val current = _uiState.value
                if (!current.historyPlaying) break
                delay((1_000f / current.historyPlaybackSpeed).toLong().coerceAtLeast(80L))
                val latest = _uiState.value
                if (!latest.historyPlaying) break
                val next = latest.historyPlaybackIndex + 1
                if (next > latest.historyPoints.lastIndex) {
                    _uiState.update { it.copy(historyPlaying = false) }
                    resolveHistoryAddress(latest.historyPoints.lastOrNull() ?: break)
                    break
                }
                setHistoryPlaybackIndex(next)
            }
        }
    }

    private fun stopHistoryPlayback(resolveAddress: Boolean) {
        historyPlaybackJob?.cancel()
        historyPlaybackJob = null
        val wasPlaying = _uiState.value.historyPlaying
        _uiState.update { it.copy(historyPlaying = false) }
        if (resolveAddress && wasPlaying) {
            val state = _uiState.value
            state.historyPoints.getOrNull(state.historyPlaybackIndex)
                ?.let(::resolveHistoryAddress)
        }
    }

    private fun resolveHistoryAddress(point: HistoryPoint) {
        historyAddressJob?.cancel()
        _uiState.update {
            it.copy(historySelectedAddress = null, historyAddressLoading = true)
        }
        historyAddressJob = viewModelScope.launch {
            val address = addressResolver.resolve(point.lat, point.lng)
            if (_uiState.value.historySelectedPointId != point.id) return@launch
            _uiState.update {
                it.copy(
                    historySelectedAddress = address
                        ?: String.format(Locale.US, "%.5f, %.5f", point.lat, point.lng),
                    historyAddressLoading = false,
                )
            }
        }
    }

    private fun dayStart(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun cleanupHistoryIfNeeded(cid: String, uid: String, retentionDays: Int) {
        val now = System.currentTimeMillis()
        val last = preferences.getLong("history_cleanup_at", 0L)
        if (now - last < 24 * 60 * 60_000L) return
        preferences.edit().putLong("history_cleanup_at", now).apply()
        viewModelScope.launch {
            runCatching {
                historyRepository.deleteOlderThan(
                    cid = cid,
                    uid = uid,
                    cutoffMs = now - retentionDays * 24L * 60L * 60_000L,
                )
            }
        }
    }

    fun openCircleSetup() {
        _uiState.update {
            it.copy(stage = AppStage.CircleSetup, circleError = null)
        }
    }

    fun openCircleManage() {
        if (_uiState.value.circle == null) return
        refreshCircle()
        _uiState.update { it.copy(stage = AppStage.CircleManage, circleError = null) }
    }

    fun selectMember(uid: String) {
        _uiState.update {
            it.copy(
                selectedMemberUid = uid,
                selectedAddress = null,
                addressLoading = true,
                watchError = null,
                ringNotice = null,
                ringError = null,
                locateNotice = null,
            )
        }
        selectedAddressAt = 0L
        resolveSelectedAddress()
    }

    fun clearSelection() {
        addressJob?.cancel()
        addressJob = null
        selectedAddressAt = 0L
        _uiState.update {
            it.copy(
                selectedMemberUid = null,
                selectedAddress = null,
                addressLoading = false,
            )
        }
    }

    fun toggleLiveWatch(uid: String) {
        if (_uiState.value.liveWatchTargets.contains(uid)) {
            stopLiveWatch(uid)
        } else {
            startLiveWatch(uid)
        }
    }

    fun toggleLiveCircle() {
        if (_uiState.value.liveCircleUntil != null) {
            stopLiveCircle()
        } else {
            startLiveCircle()
        }
    }

    fun stopAllLiveWatches() {
        watchSessions.values.toList().forEach { session ->
            session.reference.onDisconnect().cancel()
            session.reference.removeValue()
        }
        watchSessions.clear()
        watchJob?.cancel()
        watchJob = null
        _uiState.update {
            it.copy(
                liveWatchTargets = emptySet(),
                liveCircleUntil = null,
            )
        }
    }

    fun retryRealtime() {
        val database = FirebaseDatabaseProvider.get()
        runCatching {
            database.goOffline()
            database.goOnline()
        }
        runCatching { FirebaseFirestore.getInstance().enableNetwork() }
    }

    fun retryRealtimeIfNeeded() {
        if (!_uiState.value.tracking.connected) retryRealtime()
    }

    fun ringMember(uid: String) {
        val state = _uiState.value
        val circle = state.circle ?: return
        val me = state.uid ?: return
        if (uid == me) {
            _uiState.update { it.copy(ringError = "You cannot ring this device.") }
            return
        }
        if (state.ringSending) return
        val member = state.members.firstOrNull { it.uid == uid } ?: return
        if (!commandRateLimiter.canRing(uid)) {
            val remaining = commandRateLimiter.ringCooldownRemaining(uid)
            val message = if (remaining > 0L) {
                "Wait ${(remaining + 999) / 1000}s before ringing again."
            } else {
                "Ring limit reached. Try again later."
            }
            _uiState.update {
                it.copy(ringNotice = null, ringError = message)
            }
            return
        }

        val fromName = state.profile?.displayName ?: "A circle member"
        _uiState.update {
            it.copy(ringSending = true, ringError = null, ringNotice = null)
        }
        viewModelScope.launch {
            try {
                val cmdId = commandRepository.send(
                    targetUid = uid,
                    fromUid = me,
                    fromName = fromName,
                    cid = circle.id,
                    type = CommandTypes.RING,
                )
                commandRateLimiter.markRing(uid)
                _uiState.update {
                    it.copy(
                        ringSending = false,
                        ringNotice = "Ringing ${member.displayName}.",
                    )
                }
                runCatching { circleApi.ring(circle.id, uid, cmdId) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        ringSending = false,
                        ringNotice = null,
                        ringError = error.userMessage(),
                    )
                }
            }
        }
    }

    fun locateMember(uid: String) {
        val state = _uiState.value
        val circle = state.circle ?: return
        val me = state.uid ?: return
        if (uid == me) return
        val member = state.members.firstOrNull { it.uid == uid } ?: return
        if (uid in state.locateSending) return
        if (!commandRateLimiter.canLocate(uid)) {
            val remaining = commandRateLimiter.locateRemaining(uid)
            _uiState.update {
                it.copy(
                    locateNotice = "Locate now is available again in " +
                        "${(remaining + 59_999) / 60_000} min.",
                )
            }
            return
        }

        val fromName = state.profile?.displayName ?: "A circle member"
        _uiState.update { it.copy(locateSending = it.locateSending + uid) }
        viewModelScope.launch {
            try {
                val cmdId = commandRepository.send(
                    targetUid = uid,
                    fromUid = me,
                    fromName = fromName,
                    cid = circle.id,
                    type = CommandTypes.LOCATE_NOW,
                )
                commandRateLimiter.markLocate(uid)
                _uiState.update {
                    it.copy(
                        locateNotice = "Locate now requested from ${member.displayName}.",
                        locateRequestedAt = it.locateRequestedAt + (uid to System.currentTimeMillis()),
                    )
                }
                runCatching { circleApi.locate(circle.id, uid, cmdId) }
            } catch (error: Exception) {
                _uiState.update { it.copy(locateNotice = error.userMessage()) }
            } finally {
                _uiState.update {
                    it.copy(locateSending = it.locateSending - uid)
                }
            }
        }
    }

    private fun startLiveWatch(uid: String) {
        val state = _uiState.value
        val circle = state.circle ?: return
        val viewerUid = state.uid ?: return
        val member = state.members.firstOrNull { it.uid == uid }
        if (member == null || !member.liveWatchAllowed) {
            setWatchError("Live Watch is unavailable for this member.")
            return
        }
        if (!member.shareLocation) {
            setWatchError("${member.displayName} is not sharing their location.")
            return
        }
        val live = state.liveMembers[uid]
        if (live == null || !live.hasLocation || live.isStale()) {
            setWatchError("${member.displayName} has no recent location for Live Watch.")
            return
        }
        val existing = watchSessions[uid]
        if (existing != null) return

        val reference = database.getReference("watch/${circle.id}/$uid/$viewerUid")
        reference.onDisconnect().removeValue()
        watchSessions[uid] = WatchSession(
            reference = reference,
            startedAt = System.currentTimeMillis(),
            durationMs = LIVE_WATCH_DURATION_MS,
            circleSession = false,
        )
        _uiState.update { it.copy(watchError = null) }
        publishWatch()
        ensureWatchLoop()
        updateWatchState()
    }

    private fun stopLiveWatch(uid: String) {
        watchSessions.remove(uid)?.let { session ->
            session.reference.onDisconnect().cancel()
            session.reference.removeValue()
        }
        if (watchSessions.isEmpty()) {
            watchJob?.cancel()
            watchJob = null
        }
        updateWatchState()
    }

    private fun startLiveCircle() {
        val state = _uiState.value
        val circle = state.circle ?: return
        val viewerUid = state.uid ?: return
        val eligible = state.members.filter {
            it.shareLocation &&
                it.liveWatchAllowed &&
                state.liveMembers[it.uid]?.let { live ->
                    live.hasLocation && !live.isStale()
                } == true
        }
        if (eligible.isEmpty()) {
            setWatchError("No one in the circle is sharing location right now.")
            return
        }

        val now = System.currentTimeMillis()
        eligible.forEach { member ->
            if (watchSessions.containsKey(member.uid)) return@forEach
            val reference = database.getReference(
                "watch/${circle.id}/${member.uid}/$viewerUid",
            )
            reference.onDisconnect().removeValue()
            watchSessions[member.uid] = WatchSession(
                reference = reference,
                startedAt = now,
                durationMs = LIVE_CIRCLE_DURATION_MS,
                circleSession = true,
            )
        }
        _uiState.update { it.copy(watchError = null) }
        publishWatch()
        ensureWatchLoop()
        updateWatchState()
    }

    private fun stopLiveCircle() {
        val circleSessions = watchSessions.filterValues { it.circleSession }
        circleSessions.forEach { (uid, session) ->
            session.reference.onDisconnect().cancel()
            session.reference.removeValue()
            watchSessions.remove(uid)
        }
        if (watchSessions.isEmpty()) {
            watchJob?.cancel()
            watchJob = null
        }
        updateWatchState()
    }

    private fun ensureWatchLoop() {
        if (watchJob?.isActive == true) return
        watchJob = viewModelScope.launch {
            while (isActive) {
                delay(WATCH_HEARTBEAT_MS)
                publishWatch()
            }
        }
    }

    private fun publishWatch() {
        val now = System.currentTimeMillis()
        val iterator = watchSessions.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val session = entry.value
            if (now - session.startedAt >= session.durationMs) {
                session.reference.onDisconnect().cancel()
                session.reference.removeValue()
                iterator.remove()
                continue
            }
            session.reference.setValue(
                mapOf(
                    "ts" to now,
                    "expiresAt" to now + WATCH_ENTRY_TTL_MS,
                ),
            )
        }
        if (watchSessions.isEmpty()) {
            watchJob?.cancel()
            watchJob = null
        }
        updateWatchState()
    }

    private fun updateWatchState() {
        val circleUntil = watchSessions.values
            .filter { it.circleSession }
            .maxOfOrNull { it.startedAt + it.durationMs }
        _uiState.update {
            it.copy(
                liveWatchTargets = watchSessions.keys.toSet(),
                liveCircleUntil = circleUntil,
            )
        }
    }

    private fun setWatchError(message: String) {
        _uiState.update { it.copy(watchError = message) }
    }

    fun createCircle(name: String) {
        val uid = _uiState.value.uid ?: return
        val circleName = name.trim()
        if (circleName.isEmpty()) {
            _uiState.update { it.copy(circleError = "Enter a circle name.") }
            return
        }

        _uiState.update { it.copy(circleBusy = true, circleError = null) }
        viewModelScope.launch {
            try {
                val created = circleApi.createCircle(circleName.take(40))
                val profile = profileRepository.getProfile(uid)
                val data = circleRepository.loadCircle(created.id)
                _uiState.update {
                    it.copy(
                        profile = profile,
                        circle = data?.circle ?: created,
                        members = data?.members.orEmpty(),
                        stage = AppStage.CircleManage,
                        circleBusy = false,
                        circleError = null,
                    )
                }
                startLiveObserver(created.id)
                startPlaceObserver(created.id)
                _uiState.value.uid?.let { startCommandObserver(created.id, it) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        circleBusy = false,
                        circleError = error.userMessage(),
                    )
                }
            }
        }
    }

    fun joinCircle(pin: String) {
        val uid = _uiState.value.uid ?: return
        val code = pin.trim()
        if (!Regex("^\\d{6}$").matches(code)) {
            _uiState.update { it.copy(circleError = "Enter the 6-digit PIN.") }
            return
        }

        _uiState.update { it.copy(circleBusy = true, circleError = null) }
        viewModelScope.launch {
            try {
                val joined = circleApi.joinCircle(code)
                val profile = profileRepository.getProfile(uid)
                val data = circleRepository.loadCircle(joined.id)
                _uiState.update {
                    it.copy(
                        profile = profile,
                        circle = data?.circle ?: joined,
                        members = data?.members.orEmpty(),
                        stage = AppStage.CircleManage,
                        circleBusy = false,
                        circleError = null,
                    )
                }
                startLiveObserver(joined.id)
                startPlaceObserver(joined.id)
                _uiState.value.uid?.let { startCommandObserver(joined.id, it) }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        circleBusy = false,
                        circleError = error.userMessage(),
                    )
                }
            }
        }
    }

    fun createInvite() {
        val cid = _uiState.value.circle?.id ?: return
        _uiState.update { it.copy(circleBusy = true, circleError = null) }
        viewModelScope.launch {
            try {
                val invite = circleApi.createInvite(cid)
                _uiState.update {
                    it.copy(invite = invite, circleBusy = false, circleError = null)
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(circleBusy = false, circleError = error.userMessage())
                }
            }
        }
    }

    fun leaveCircle() {
        val uid = _uiState.value.uid ?: return
        val cid = _uiState.value.circle?.id ?: return
        _uiState.update { it.copy(circleBusy = true, circleError = null) }
        viewModelScope.launch {
            try {
                circleApi.leaveCircle(cid)
                stopAllLiveWatches()
                stopLiveObserver()
                stopPlaceObserver()
                stopCommandObserver()
                stopHistoryPlayback(resolveAddress = false)
                historyJob?.cancel()
                historyJob = null
                historyAddressJob?.cancel()
                historyAddressJob = null
                TrackingService.stop(appContext)
                TrackingService.resetStatus()
                TrackingPreferences.clearLastState(appContext)
                val profile = profileRepository.getProfile(uid)
                _uiState.update {
                    it.copy(
                        profile = profile,
                        circle = null,
                        members = emptyList(),
                        invite = null,
                        tracking = TrackingStatus(),
                        liveMembers = emptyMap(),
                        selectedMemberUid = null,
                        selectedAddress = null,
                        addressLoading = false,
                        liveWatchTargets = emptySet(),
                        liveCircleUntil = null,
                        historyMemberUid = null,
                        historyPoints = emptyList(),
                        historySegments = emptyList(),
                        historySelectedPointId = null,
                        historySelectedAddress = null,
                        historyPlaying = false,
                        stage = AppStage.Home,
                        circleBusy = false,
                        circleError = null,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(circleBusy = false, circleError = error.userMessage())
                }
            }
        }
    }

    fun removeMember(targetUid: String) {
        val cid = _uiState.value.circle?.id ?: return
        _uiState.update { it.copy(circleBusy = true, circleError = null) }
        viewModelScope.launch {
            try {
                circleApi.removeMember(cid, targetUid)
                val data = circleRepository.loadCircle(cid)
                _uiState.update {
                    it.copy(
                        circle = data?.circle ?: it.circle,
                        members = data?.members.orEmpty(),
                        circleBusy = false,
                        circleError = null,
                    )
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(circleBusy = false, circleError = error.userMessage())
                }
            }
        }
    }

    fun refreshCircle() {
        val cid = _uiState.value.circle?.id
            ?: _uiState.value.profile?.circleIds?.firstOrNull()
            ?: return
        viewModelScope.launch {
            try {
                val data = circleRepository.loadCircle(cid)
                if (data != null) {
                    _uiState.update {
                        it.copy(
                            circle = data.circle,
                            members = data.members,
                            circleError = null,
                        )
                    }
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(circleError = error.userMessage()) }
            }
        }
    }

    private fun startCommandObserver(cid: String, uid: String) {
        commandJob?.cancel()
        handledCommands.clear()
        commandStartAt = System.currentTimeMillis()
        viewModelScope.launch {
            DeviceTokens.register(appContext, uid)
        }
        commandJob = viewModelScope.launch {
            commandRepository.observeFor(uid)
                .catch { }
                .collect { commands ->
                    commands
                        .filter { command ->
                            command.cid == cid &&
                                command.status != "done" &&
                                command.timestamp >= commandStartAt - 5_000L &&
                                handledCommands.add(command.id)
                        }
                        .forEach { command ->
                            when (command.type) {
                                CommandTypes.RING -> {
                                    RingCoordinator.handle(appContext, command)
                                }
                                CommandTypes.LOCATE_NOW -> {
                                    if (!TrackingService.status.value.running) {
                                        TrackingService.requestLocateNow(appContext)
                                    }
                                }
                            }
                        }
                }
        }
    }

    private fun stopCommandObserver() {
        commandJob?.cancel()
        commandJob = null
        handledCommands.clear()
        _uiState.update {
            it.copy(
                ringNotice = null,
                ringError = null,
                ringSending = false,
                locateNotice = null,
                locateSending = emptySet(),
            )
        }
    }

    private fun startLiveObserver(cid: String) {
        liveJob?.cancel()
        _uiState.update { it.copy(liveMembers = emptyMap()) }
        liveJob = viewModelScope.launch {
            liveLocationRepository.observeCircle(cid)
                .catch { error ->
                    _uiState.update {
                        it.copy(watchError = "Live updates: ${error.userMessage()}")
                    }
                }
                .collect { members ->
                    _uiState.update { it.copy(liveMembers = members) }
                    resolveSelectedAddress()
                }
        }
    }

    private fun stopLiveObserver() {
        liveJob?.cancel()
        liveJob = null
        _uiState.update {
            it.copy(
                liveMembers = emptyMap(),
                selectedMemberUid = null,
                selectedAddress = null,
                addressLoading = false,
            )
        }
    }

    private fun resolveSelectedAddress(force: Boolean = false) {
        val state = _uiState.value
        val uid = state.selectedMemberUid ?: return
        val live = state.liveMembers[uid]
        if (live == null || !live.hasLocation) {
            _uiState.update { it.copy(addressLoading = false) }
            return
        }

        val lat = live.lat ?: return
        val lng = live.lng ?: return
        val now = System.currentTimeMillis()
        if (!force &&
            state.selectedAddress != null &&
            now - selectedAddressAt < ADDRESS_REFRESH_MS
        ) {
            return
        }

        selectedAddressAt = now
        addressJob?.cancel()
        addressJob = viewModelScope.launch {
            val address = addressResolver.resolve(lat, lng)
            if (_uiState.value.selectedMemberUid != uid) return@launch
            _uiState.update {
                it.copy(
                    selectedAddress = address
                        ?: String.format(Locale.US, "%.5f, %.5f", lat, lng),
                    addressLoading = false,
                )
            }
        }
        _uiState.update { it.copy(addressLoading = true) }
    }

    fun openSettings() {
        if (_uiState.value.profile != null) {
            _uiState.update { it.copy(stage = AppStage.Settings) }
        }
    }

    fun back() {
        when (_uiState.value.stage) {
            AppStage.History -> closeHistory()
            AppStage.Map -> closeMap()
            AppStage.Places -> closePlaces()
            AppStage.PlaceEditor -> closePlaceEditor()
            AppStage.Settings,
            AppStage.Permissions,
            AppStage.CircleSetup,
            AppStage.CircleManage -> _uiState.update { it.copy(stage = AppStage.Home) }
            else -> Unit
        }
    }

    fun refreshPermissions() {
        _uiState.update { it.copy(permissions = readPermissions()) }
        val profile = _uiState.value.profile
        val cid = _uiState.value.circle?.id
        if (profile != null && cid != null) {
            maybeResumeTracking(profile, cid)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.edit().putString("theme_mode", mode.name).apply()
        _themeMode.value = mode
    }

    fun retry() {
        val uid = _uiState.value.uid
        if (uid != null) {
            loadProfile(uid)
        } else {
            _uiState.update { it.copy(stage = AppStage.Welcome) }
            onGetStarted()
        }
    }

    private fun handleAuthState(uid: String?) {
        if (uid == null) {
            stopAllLiveWatches()
            stopLiveObserver()
            stopPlaceObserver()
            stopCommandObserver()
            stopHistoryPlayback(resolveAddress = false)
            historyJob?.cancel()
            historyAddressJob?.cancel()
            _uiState.update {
                it.copy(
                    stage = AppStage.Welcome,
                    uid = null,
                    profile = null,
                    circle = null,
                    members = emptyList(),
                    invite = null,
                    tracking = TrackingStatus(),
                    liveMembers = emptyMap(),
                    liveWatchTargets = emptySet(),
                    liveCircleUntil = null,
                    historyMemberUid = null,
                    historyPoints = emptyList(),
                    historySegments = emptyList(),
                    historySelectedPointId = null,
                    historySelectedAddress = null,
                    historyPlaying = false,
                    isBusy = false,
                )
            }
            return
        }

        if (_uiState.value.uid == uid && _uiState.value.profile != null) {
            return
        }

        _uiState.update { it.copy(uid = uid) }
        loadProfile(uid)
    }

    private fun loadProfile(uid: String) {
        _uiState.update {
            it.copy(stage = AppStage.Loading, isBusy = true, error = null)
        }
        viewModelScope.launch {
            try {
                val profile = profileRepository.getProfile(uid)
                if (profile == null) {
                    _uiState.update {
                        it.copy(
                            profile = null,
                            circle = null,
                            members = emptyList(),
                            stage = AppStage.Identity,
                            isBusy = false,
                            error = null,
                        )
                    }
                    return@launch
                }

                val cid = profile.circleIds.firstOrNull()
                val circleData = if (cid != null) {
                    runCatching { circleRepository.loadCircle(cid) }.getOrNull()
                } else {
                    null
                }

                _uiState.update {
                    it.copy(
                        profile = profile,
                        circle = circleData?.circle,
                        members = circleData?.members.orEmpty(),
                        historyRetentionDays = profile.historyRetentionDays,
                        stage = AppStage.Home,
                        isBusy = false,
                        error = null,
                    )
                }
                if (cid != null && circleData?.circle != null) {
                    startLiveObserver(cid)
                    startPlaceObserver(cid)
                    startCommandObserver(cid, uid)
                    cleanupHistoryIfNeeded(cid, uid, profile.historyRetentionDays)
                    maybeResumeTracking(profile, cid)
                } else {
                    stopLiveObserver()
                    stopPlaceObserver()
                    stopCommandObserver()
                }
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        stage = AppStage.Error,
                        isBusy = false,
                        error = error.localizedMessage ?: "Could not load your profile.",
                    )
                }
            }
        }
    }

    private fun readPermissions(): PermissionSnapshot {
        val fine = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        val background = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            fine
        }
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
        val activity = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasPermission(Manifest.permission.ACTIVITY_RECOGNITION)
        } else {
            true
        }

        return PermissionSnapshot(
            notifications = notifications,
            fineLocation = fine,
            backgroundLocation = background,
            activityRecognition = activity,
            dndAccess = RingPermissions.isDndAccessGranted(appContext),
            fullScreenIntent = RingPermissions.canUseFullScreenIntent(appContext),
        )
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) ==
            PackageManager.PERMISSION_GRANTED

    private fun Throwable.userMessage(): String {
        if (this is CircleApiException && message.isNotBlank()) return message
        return localizedMessage ?: "The request failed. Try again."
    }

    override fun onCleared() {
        stopAllLiveWatches()
        stopHistoryPlayback(resolveAddress = false)
        liveJob?.cancel()
        placeJob?.cancel()
        eventJob?.cancel()
        addressJob?.cancel()
        commandJob?.cancel()
        historyJob?.cancel()
        historyAddressJob?.cancel()
        auth.removeAuthStateListener(authListener)
        database.getReference(".info/connected").removeEventListener(connectedListener)
        super.onCleared()
    }

    private data class WatchSession(
        val reference: DatabaseReference,
        val startedAt: Long,
        val durationMs: Long,
        val circleSession: Boolean,
    )

    private companion object {
        const val LIVE_WATCH_DURATION_MS = 30 * 60_000L
        const val LIVE_CIRCLE_DURATION_MS = 5 * 60_000L
        const val WATCH_HEARTBEAT_MS = 30_000L
        const val WATCH_ENTRY_TTL_MS = 90_000L
        const val ADDRESS_REFRESH_MS = 60_000L
    }
}
