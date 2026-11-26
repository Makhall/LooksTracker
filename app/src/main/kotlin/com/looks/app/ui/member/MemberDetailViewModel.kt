package com.looks.app.ui.member

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.looks.app.data.CircleEvent
import com.looks.app.data.EventsRepository
import com.looks.app.data.LiveLocation
import com.looks.app.data.toLiveLocation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MemberDetailUiState(
  val location: LiveLocation? = null,
  val events: List<CircleEvent> = emptyList(),
)

class MemberDetailViewModel(
  private val circleId: String,
  private val memberUid: String,
  eventsRepository: EventsRepository = EventsRepository(),
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
) : ViewModel() {
  private val _state = MutableStateFlow(MemberDetailUiState())
  val uiState: StateFlow<MemberDetailUiState> = _state.asStateFlow()

  private val locationRef = db.getReference("live/$circleId/$memberUid")
  private val locationListener = object : ValueEventListener {
    override fun onDataChange(snapshot: DataSnapshot) {
      _state.update { it.copy(location = snapshot.toLiveLocation()) }
    }

    override fun onCancelled(error: DatabaseError) = Unit
  }

  init {
    locationRef.addValueEventListener(locationListener)
    viewModelScope.launch {
      eventsRepository.events(circleId)
        .catch { emit(emptyList()) }
        .collect { events ->
          _state.update { state ->
            state.copy(
              events = events
                .filter { it.actorUid == memberUid }
                .filter { it.expiresAtMs >= System.currentTimeMillis() }
                .take(20),
            )
          }
        }
    }
  }

  override fun onCleared() {
    locationRef.removeEventListener(locationListener)
    super.onCleared()
  }
}
