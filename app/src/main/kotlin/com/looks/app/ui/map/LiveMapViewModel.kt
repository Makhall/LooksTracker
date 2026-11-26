package com.looks.app.ui.map

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.looks.app.data.CircleMember
import com.looks.app.data.CirclesRepository
import com.looks.app.data.LiveLocation
import com.looks.app.data.Place
import com.looks.app.data.PlacesRepository
import com.looks.app.data.SharePrefsRepository
import com.looks.app.data.WorkerClient
import com.looks.app.data.WorkerException
import com.looks.app.data.toLiveLocation
import com.looks.app.tracking.TrackingController
import com.looks.app.tracking.TrackingState
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MemberLive(
  val uid: String,
  val displayName: String,
  val role: String,
  val location: LiveLocation?,
  val isSelf: Boolean,
)

data class LiveMapUiState(
  val loading: Boolean = true,
  val members: List<MemberLive> = emptyList(),
  val places: List<Place> = emptyList(),
  val sharing: Boolean = false,
  val liveEnabledRaw: Boolean = false,
  val expiresAtMs: Long = 0L,
  val historyRecordEnabled: Boolean = false,
  val historyVisible: Boolean = false,
  val busy: Boolean = false,
  val error: String? = null,
  val message: String? = null,
  val now: Long = System.currentTimeMillis(),
)

class LiveMapViewModel(
  private val circleId: String,
  private val appContext: Context,
  private val circlesRepository: CirclesRepository = CirclesRepository(),
  private val sharePrefsRepository: SharePrefsRepository = SharePrefsRepository(),
  private val placesRepository: PlacesRepository = PlacesRepository(),
  private val worker: WorkerClient = WorkerClient(),
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
) : ViewModel() {

  private val myUid = auth.currentUser?.uid
  private val listeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()
  private val retryAfter = mutableMapOf<String, Long>()
  private var ringAckRef: DatabaseReference? = null
  private var ringAckListener: ValueEventListener? = null
  private var baseMembers: List<CircleMember> = emptyList()
  private val live = mutableMapOf<String, LiveLocation?>()

  private val _state = MutableStateFlow(LiveMapUiState())
  val uiState: StateFlow<LiveMapUiState> = _state.asStateFlow()

  init {
    viewModelScope.launch {
      circlesRepository.members(circleId)
        .catch { error ->
          _state.update {
            it.copy(
              loading = false,
              error = error.localizedMessage ?: "Could not load circle members.",
            )
          }
        }
        .collect { members ->
          baseMembers = members
          syncListeners(members)
          publishMembers()
        }
    }

    viewModelScope.launch {
      sharePrefsRepository.sharePrefs(circleId).collect { prefs ->
        val now = System.currentTimeMillis()
        val liveEnabled = prefs?.liveEnabled == true
        val expiresAt = prefs?.expiresAtMs ?: 0L
        val sharing = liveEnabled && (expiresAt == 0L || expiresAt > now)
        _state.update {
          it.copy(
            sharing = sharing,
            liveEnabledRaw = liveEnabled,
            expiresAtMs = expiresAt,
            historyRecordEnabled = prefs?.historyRecordEnabled == true,
            historyVisible = prefs?.historyVisible == true,
          )
        }
        if (!sharing) {
          myUid?.let { uid ->
            live[uid] = null
            publishMembers()
          }
        }
        if (sharing && !TrackingState.running.value) {
          TrackingController.start(appContext)
        }
      }
    }

    viewModelScope.launch {
      placesRepository.places(circleId)
        .catch { error ->
          _state.update {
            it.copy(error = error.localizedMessage ?: "Could not load places.")
          }
        }
        .collect { places ->
          _state.update { it.copy(places = places) }
        }
    }

    viewModelScope.launch {
      while (true) {
        delay(5_000)
        val due = retryAfter.filterValues { it <= System.currentTimeMillis() }.keys.toList()
        if (due.isNotEmpty()) {
          due.forEach { retryAfter.remove(it) }
          syncListeners(baseMembers)
        }
        val now = System.currentTimeMillis()
        _state.update { state ->
          state.copy(
            now = now,
            sharing = state.liveEnabledRaw &&
              (state.expiresAtMs == 0L || state.expiresAtMs > now),
          )
        }
      }
    }
  }

  fun setSharing(enabled: Boolean) {
    val state = _state.value
    updatePrefs(
      liveEnabled = enabled,
      expiresAtMs = 0L,
      historyRecord = state.historyRecordEnabled,
      historyVisible = state.historyVisible,
      startService = enabled,
    )
  }

  fun setTemporaryShare(minutes: Int) {
    val state = _state.value
    val expiresAt = System.currentTimeMillis() + minutes * 60_000L
    updatePrefs(
      liveEnabled = true,
      expiresAtMs = expiresAt,
      historyRecord = state.historyRecordEnabled,
      historyVisible = state.historyVisible,
      startService = true,
    )
  }

  fun setHistoryRecording(enabled: Boolean) {
    val state = _state.value
    updatePrefs(
      liveEnabled = state.liveEnabledRaw,
      expiresAtMs = state.expiresAtMs,
      historyRecord = enabled,
      historyVisible = state.historyVisible,
      startService = state.sharing,
    )
  }

  fun setHistoryVisible(enabled: Boolean) {
    val state = _state.value
    updatePrefs(
      liveEnabled = state.liveEnabledRaw,
      expiresAtMs = state.expiresAtMs,
      historyRecord = state.historyRecordEnabled,
      historyVisible = enabled,
      startService = false,
    )
  }

  private fun updatePrefs(
    liveEnabled: Boolean,
    expiresAtMs: Long,
    historyRecord: Boolean,
    historyVisible: Boolean,
    startService: Boolean,
  ) {
    viewModelScope.launch {
      _state.update { it.copy(busy = true, error = null, message = null) }
      try {
        sharePrefsRepository.updatePrefs(
          circleId = circleId,
          liveEnabled = liveEnabled,
          expiresAtMs = expiresAtMs,
          historyRecordEnabled = historyRecord,
          historyVisible = historyVisible,
        )
        if (startService) {
          TrackingController.start(appContext)
        } else {
          TrackingController.refresh(appContext)
        }
        _state.update {
          it.copy(
            busy = false,
            message = when {
              expiresAtMs > 0 -> "Temporary sharing enabled."
              liveEnabled -> "Sharing your location in this circle."
              else -> "Location sharing paused."
            },
          )
        }
      } catch (t: Throwable) {
        _state.update {
          it.copy(busy = false, error = t.localizedMessage ?: "Could not update sharing.")
        }
      }
    }
  }

  fun showError(message: String) {
    _state.update { it.copy(error = message, message = null) }
  }

  fun addPlace(name: String, radiusM: Double) {
    val self = _state.value.members.firstOrNull { it.isSelf }?.location
    if (self == null) {
      showError("Waiting for your location before saving a place.")
      return
    }
    if (name.isBlank()) {
      showError("Enter a place name.")
      return
    }
    if (radiusM < 50 || radiusM > 1000) {
      showError("Radius must be between 50 and 1000 meters.")
      return
    }

    viewModelScope.launch {
      _state.update { it.copy(busy = true, error = null, message = null) }
      try {
        worker.createPlace(
          circleId = circleId,
          name = name.trim(),
          lat = self.lat,
          lng = self.lng,
          radiusM = radiusM,
        )
        _state.update { it.copy(busy = false, message = "Place saved.") }
      } catch (t: Throwable) {
        _state.update {
          it.copy(busy = false, error = t.localizedMessage ?: "Could not save place.")
        }
      }
    }
  }

  fun ring(targetUid: String) {
    viewModelScope.launch {
      _state.update { it.copy(busy = true, error = null, message = null) }
      try {
        val result = worker.ring(circleId, targetUid)
        _state.update {
          it.copy(
            busy = false,
            message = "Ring requested (sent to ${result.sent} device(s)).",
          )
        }
        listenForRingAck(targetUid, result.commandId)
      } catch (t: Throwable) {
        _state.update { it.copy(busy = false, error = actionError(t)) }
      }
    }
  }

  fun sendSos() {
    val self = _state.value.members.firstOrNull { it.isSelf }?.location
    if (self == null) {
      showError("Waiting for your location before sending SOS.")
      return
    }

    viewModelScope.launch {
      _state.update { it.copy(busy = true, error = null, message = null) }
      try {
        val result = worker.sendSos(
          eventId = UUID.randomUUID().toString(),
          circleId = circleId,
          atMs = System.currentTimeMillis(),
          lat = self.lat,
          lng = self.lng,
          accuracyM = self.accuracyM,
        )
        _state.update {
          it.copy(
            busy = false,
            message = if (result.sent > 0) {
              "SOS sent to ${result.sent} member device(s)."
            } else {
              "SOS recorded, but no other device received it."
            },
          )
        }
      } catch (t: Throwable) {
        _state.update {
          it.copy(
            busy = false,
            error = "SOS relay failed - call directly. ${actionError(t)}",
          )
        }
      }
    }
  }

  private fun listenForRingAck(targetUid: String, commandId: String) {
    ringAckRef?.let { ref ->
      ringAckListener?.let { listener -> ref.removeEventListener(listener) }
    }
    val ref = db.getReference("commandAcks/$targetUid/$commandId")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val state = snapshot.child("state").getValue(String::class.java) ?: return
        _state.update { it.copy(message = "Ring: $state") }
      }

      override fun onCancelled(error: DatabaseError) = Unit
    }
    ref.addValueEventListener(listener)
    ringAckRef = ref
    ringAckListener = listener
  }

  private fun actionError(t: Throwable): String = when (t) {
    is WorkerException -> when (t.code) {
      "target_not_opted_in" -> "This person has not enabled ringing."
      "cooldown" -> "Please wait a minute before trying again."
      "target_not_member" -> "That person is no longer in this circle."
      "not_member" -> "You are no longer a member of this circle."
      "cannot_ring_self" -> "You cannot ring yourself."
      else -> "Request failed (${t.code})."
    }
    else -> t.localizedMessage ?: "Request failed."
  }

  fun clearMessages() {
    _state.update { it.copy(error = null, message = null) }
  }

  override fun onCleared() {
    listeners.values.forEach { (ref, listener) -> ref.removeEventListener(listener) }
    listeners.clear()
    ringAckRef?.let { ref ->
      ringAckListener?.let { listener -> ref.removeEventListener(listener) }
    }
    super.onCleared()
  }

  private fun syncListeners(members: List<CircleMember>) {
    val wanted = members.map { it.uid }.toSet()
    val removed = listeners.keys - wanted
    removed.forEach { uid ->
      listeners.remove(uid)?.let { (ref, listener) -> ref.removeEventListener(listener) }
      live.remove(uid)
      retryAfter.remove(uid)
    }

    members.forEach { member ->
      if (listeners.containsKey(member.uid)) return@forEach
      val ref = db.getReference("live/$circleId/${member.uid}")
      val listener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
          live[member.uid] = snapshot.toLiveLocation()
          publishMembers()
        }

        override fun onCancelled(error: DatabaseError) {
          // Denied while the member is not sharing. Retry later so a member
          // who enables sharing shows up without reopening the screen.
          listeners.remove(member.uid)?.let { (ref, listener) ->
            ref.removeEventListener(listener)
          }
          live[member.uid] = null
          retryAfter[member.uid] = System.currentTimeMillis() + 20_000
          publishMembers()
        }
      }
      ref.addValueEventListener(listener)
      listeners[member.uid] = ref to listener
    }
  }

  private fun publishMembers() {
    val snapshot = live.toMap()
    _state.update { state ->
      state.copy(
        loading = false,
        members = baseMembers.map { member ->
          MemberLive(
            uid = member.uid,
            displayName = member.displayName,
            role = member.role,
            location = snapshot[member.uid],
            isSelf = member.uid == myUid,
          )
        },
      )
    }
  }
}
