package com.looks.app.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class MapTabUiState(
  val loading: Boolean = true,
  val circles: List<CircleSummary> = emptyList(),
  val selected: CircleSummary? = null,
  val error: String? = null,
)

class MapTabViewModel(
  repository: CirclesRepository = CirclesRepository(),
  auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : ViewModel() {
  private val selectedId = MutableStateFlow<String?>(null)
  private val uid = auth.currentUser?.uid
  private val circlesFlow = if (uid == null) flowOf(emptyList()) else repository.circles(uid)

  val uiState: StateFlow<MapTabUiState> = combine(circlesFlow, selectedId) { circles, id ->
    MapTabUiState(
      loading = false,
      circles = circles,
      selected = circles.firstOrNull { it.id == id } ?: circles.firstOrNull(),
    )
  }
    .catch { error ->
      emit(
        MapTabUiState(
          loading = false,
          error = error.localizedMessage ?: "Could not load circles.",
        ),
      )
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = MapTabUiState(),
    )

  fun select(circle: CircleSummary) {
    selectedId.value = circle.id
  }
}
