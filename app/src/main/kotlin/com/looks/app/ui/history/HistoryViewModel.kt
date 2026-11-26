package com.looks.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleMember
import com.looks.app.data.CirclesRepository
import com.looks.app.data.HistoryRepository
import com.looks.app.data.HistorySample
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

data class HistoryUiState(
  val loading: Boolean = true,
  val members: List<CircleMember> = emptyList(),
  val selectedUid: String? = null,
  val myUid: String? = null,
  val days: List<HistoryDay> = emptyList(),
  val selectedDay: String = "",
  val samples: List<HistorySample> = emptyList(),
  val segments: List<List<HistorySample>> = emptyList(),
  val distanceMeters: Double = 0.0,
  val busy: Boolean = false,
  val error: String? = null,
  val message: String? = null,
)

class HistoryViewModel(
  private val circleId: String,
  private val circlesRepository: CirclesRepository = CirclesRepository(),
  private val historyRepository: HistoryRepository = HistoryRepository(),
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
  }

  fun selectMember(uid: String) {
    _state.update { it.copy(selectedUid = uid) }
    load()
  }

  fun selectDay(day: String) {
    _state.update { it.copy(selectedDay = day) }
    load()
  }

  fun deleteSelectedDay() {
    val state = _state.value
    val uid = state.selectedUid ?: return
    if (uid != myUid) {
      _state.update { it.copy(error = "You can only delete your own history.") }
      return
    }

    viewModelScope.launch {
      _state.update { it.copy(busy = true, error = null, message = null) }
      try {
        historyRepository.deleteDay(circleId, uid, state.selectedDay)
        _state.update { it.copy(busy = false, message = "History deleted for this day.") }
        load()
      } catch (t: Throwable) {
        _state.update {
          it.copy(busy = false, error = t.localizedMessage ?: "Could not delete history.")
        }
      }
    }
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
            distanceMeters = distance,
          )
        }
      } catch (t: Throwable) {
        _state.update {
          it.copy(
            loading = false,
            samples = emptyList(),
            segments = emptyList(),
            distanceMeters = 0.0,
            error = "History is not shared with you or could not be loaded.",
          )
        }
      }
    }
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
