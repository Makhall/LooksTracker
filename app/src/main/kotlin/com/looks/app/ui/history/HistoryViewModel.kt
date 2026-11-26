package com.looks.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleMember
import com.looks.app.data.CirclesRepository
import com.looks.app.data.HistoryRepository
import com.looks.app.data.HistorySample
import com.looks.app.data.Place
import com.looks.app.data.PlacesRepository
import com.looks.app.tracking.haversineMeters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryDay(
  val key: String,
  val label: String,
)

data class HistoryTimelineEntry(
  val startMs: Long,
  val endMs: Long,
  val lat: Double,
  val lng: Double,
  val distanceM: Double,
  val isStop: Boolean,
  val placeName: String?,
)

data class HistoryUiState(
  val loading: Boolean = true,
  val members: List<CircleMember> = emptyList(),
  val selectedUid: String? = null,
  val myUid: String? = null,
  val days: List<HistoryDay> = emptyList(),
  val selectedDay: String = "",
  val samples: List<HistorySample> = emptyList(),
  val segments: List<List<HistorySample>> = emptyList(),
  val timeline: List<HistoryTimelineEntry> = emptyList(),
  val places: List<Place> = emptyList(),
  val distanceMeters: Double = 0.0,
  val busy: Boolean = false,
  val error: String? = null,
  val message: String? = null,
)

class HistoryViewModel(
  private val circleId: String,
  private val circlesRepository: CirclesRepository = CirclesRepository(),
  private val historyRepository: HistoryRepository = HistoryRepository(),
  private val placesRepository: PlacesRepository = PlacesRepository(),
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {

  private val myUid = auth.currentUser?.uid
  private val days = buildDays()
  private var loadJob: Job? = null

  private val _state = MutableStateFlow(
    HistoryUiState(
      myUid = myUid,
      days = days,
      selectedDay = days.first().key,
      selectedUid = myUid,
    ),
  )
  val uiState: StateFlow<HistoryUiState> = _state.asStateFlow()

  init {
    viewModelScope.launch {
      circlesRepository.members(circleId)
        .catch { error ->
          _state.update {
            it.copy(loading = false, error = error.localizedMessage ?: "Could not load members.")
          }
        }
        .collect { members ->
          _state.update { state ->
            val selected = state.selectedUid ?: myUid ?: members.firstOrNull()?.uid
            state.copy(members = members, selectedUid = selected)
          }
          load()
        }
    }

    viewModelScope.launch {
      placesRepository.places(circleId)
        .catch { emit(emptyList()) }
        .collect { places ->
          _state.update { state ->
            state.copy(
              places = places,
              timeline = buildTimeline(state.samples, places),
            )
          }
        }
    }
  }

  fun selectMember(uid: String) {
    _state.update { it.copy(selectedUid = uid) }
    load()
  }

  fun selectDay(day: String) {
    _state.update { it.copy(selectedDay = day) }
    load()
  }

  fun clearMessages() {
    _state.update { it.copy(error = null, message = null) }
  }

  private fun load() {
    val uid = _state.value.selectedUid ?: return
    val day = _state.value.selectedDay
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
      _state.update { it.copy(loading = true, error = null) }
      try {
        val samples = historyRepository.load(circleId, uid, day)
        val segments = splitSegments(samples)
        val distance = segments.sumOf { segment ->
          segment.zipWithNext().sumOf { (a, b) ->
            haversineMeters(a.lat, a.lng, b.lat, b.lng)
          }
        }
        _state.update {
          it.copy(
            loading = false,
            samples = samples,
            segments = segments,
            timeline = buildTimeline(samples, it.places),
            distanceMeters = distance,
          )
        }
      } catch (t: Throwable) {
        _state.update {
          it.copy(
            loading = false,
            samples = emptyList(),
            segments = emptyList(),
            timeline = emptyList(),
            distanceMeters = 0.0,
            error = "History is not shared with you or could not be loaded.",
          )
        }
      }
    }
  }

  private fun buildTimeline(
    samples: List<HistorySample>,
    places: List<Place>,
  ): List<HistoryTimelineEntry> {
    if (samples.isEmpty()) return emptyList()

    val groups = mutableListOf<MutableList<HistorySample>>()
    var current = mutableListOf<HistorySample>()
    var previous: HistorySample? = null
    for (sample in samples) {
      if (previous != null) {
        val gap = sample.updatedAtMs - previous.updatedAtMs
        val moved = haversineMeters(previous.lat, previous.lng, sample.lat, sample.lng)
        if (gap > 5 * 60_000 || moved > 150) {
          if (current.isNotEmpty()) groups.add(current)
          current = mutableListOf()
        }
      }
      current.add(sample)
      previous = sample
    }
    if (current.isNotEmpty()) groups.add(current)

    return groups.map { group ->
      val distance = group.zipWithNext().sumOf { (a, b) ->
        haversineMeters(a.lat, a.lng, b.lat, b.lng)
      }
      val startMs = group.first().updatedAtMs
      val endMs = group.last().updatedAtMs
      val lat = group.sumOf { it.lat } / group.size
      val lng = group.sumOf { it.lng } / group.size
      val isStop = distance < 200.0 || group.size == 1
      val place = places
        .map { place -> place to haversineMeters(place.lat, place.lng, lat, lng) }
        .filter { (place, distanceM) -> distanceM <= place.radiusM }
        .minByOrNull { (_, distanceM) -> distanceM }
        ?.first
      HistoryTimelineEntry(
        startMs = startMs,
        endMs = endMs,
        lat = lat,
        lng = lng,
        distanceM = distance,
        isStop = isStop,
        placeName = place?.name,
      )
    }.takeLast(12)
  }

  private fun splitSegments(samples: List<HistorySample>): List<List<HistorySample>> {
    if (samples.isEmpty()) return emptyList()
    val result = mutableListOf<MutableList<HistorySample>>()
    var current = mutableListOf<HistorySample>()
    var previous: HistorySample? = null

    for (sample in samples) {
      if (previous != null && sample.updatedAtMs - previous.updatedAtMs > 5 * 60_000) {
        if (current.isNotEmpty()) result.add(current)
        current = mutableListOf()
      }
      current.add(sample)
      previous = sample
    }
    if (current.isNotEmpty()) result.add(current)
    return result
  }

  private fun buildDays(): List<HistoryDay> {
    val keyFormat = SimpleDateFormat("yyyyMMdd", Locale.US)
    val labelFormat = SimpleDateFormat("EEE d", Locale.getDefault())
    val calendar = Calendar.getInstance()
    return buildList {
      repeat(7) {
        val date = calendar.time
        add(HistoryDay(keyFormat.format(date), labelFormat.format(date)))
        calendar.add(Calendar.DAY_OF_YEAR, -1)
      }
    }
  }
}
