package com.looks.app.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import com.looks.app.data.EventsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class AlertItem(
  val id: String,
  val circleId: String,
  val circleName: String,
  val type: String,
  val actorName: String,
  val placeName: String?,
  val createdAtMs: Long,
)

data class AlertsUiState(
  val loading: Boolean = true,
  val items: List<AlertItem> = emptyList(),
  val error: String? = null,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class AlertsViewModel(
  repository: CirclesRepository = CirclesRepository(),
  auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val eventsRepository: EventsRepository = EventsRepository(),
) : ViewModel() {
  private val uid = auth.currentUser?.uid
  private val circlesFlow = if (uid == null) flowOf(emptyList()) else repository.circles(uid)

  val uiState: StateFlow<AlertsUiState> = circlesFlow
    .flatMapLatest { circles ->
      if (circles.isEmpty()) {
        flowOf(AlertsUiState(loading = false))
      } else {
        combine(circles.map { circle -> alertsFor(circle, repository) }) { perCircle ->
          AlertsUiState(
            loading = false,
            items = perCircle
              .flatMap { it }
              .sortedByDescending { it.createdAtMs }
              .take(100),
          )
        }
      }
    }
    .catch { error ->
      emit(
        AlertsUiState(
          loading = false,
          error = error.localizedMessage ?: "Could not load alerts.",
        ),
      )
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = AlertsUiState(),
    )

  private fun alertsFor(
    circle: CircleSummary,
    repository: CirclesRepository,
  ): Flow<List<AlertItem>> = combine(
    eventsRepository.events(circle.id),
    repository.members(circle.id).catch { emit(emptyList()) },
  ) { events, members ->
    val names = members.associate { it.uid to it.displayName }
    events.mapNotNull { event ->
      if (event.type != "enter" && event.type != "exit") return@mapNotNull null
      if (event.expiresAtMs < System.currentTimeMillis()) return@mapNotNull null
      AlertItem(
        id = event.id,
        circleId = circle.id,
        circleName = circle.name,
        type = event.type,
        actorName = names[event.actorUid] ?: "A member",
        placeName = event.placeName,
        createdAtMs = event.createdAtMs,
      )
    }
  }
}
