package com.looks.app.ui.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.looks.app.data.CircleSummary
import com.looks.app.data.CirclesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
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
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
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
    eventsFor(circle),
    repository.members(circle.id).catch { emit(emptyList()) },
  ) { events, members ->
    val names = members.associate { it.uid to it.displayName }
    events.mapNotNull { event ->
      val actor = names[event["actorUid"]] ?: "A member"
      val type = event["type"] ?: return@mapNotNull null
      val createdAt = event["createdAtMs"]?.toLongOrNull() ?: return@mapNotNull null
      val expiresAt = event["expiresAtMs"]?.toLongOrNull() ?: Long.MAX_VALUE
      if (expiresAt < System.currentTimeMillis()) return@mapNotNull null
      AlertItem(
        id = event["id"] ?: return@mapNotNull null,
        circleId = circle.id,
        circleName = circle.name,
        type = type,
        actorName = actor,
        placeName = event["placeName"],
        createdAtMs = createdAt,
      )
    }
  }

  private fun eventsFor(circle: CircleSummary): Flow<List<Map<String, String>>> = callbackFlow {
    val ref = db.getReference("events/${circle.id}")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val events = snapshot.children.mapNotNull { child ->
          val id = child.key ?: return@mapNotNull null
          val event = linkedMapOf<String, String>()
          event["id"] = id
          child.child("type").getValue(String::class.java)?.let { event["type"] = it }
          child.child("actorUid").getValue(String::class.java)?.let { event["actorUid"] = it }
          child.child("placeName").getValue(String::class.java)?.let { event["placeName"] = it }
          child.child("createdAtMs").getValue(Number::class.java)?.let {
            event["createdAtMs"] = it.toString()
          }
          child.child("expiresAtMs").getValue(Number::class.java)?.let {
            event["expiresAtMs"] = it.toString()
          }
          event
        }
        trySend(events)
      }

      override fun onCancelled(error: DatabaseError) {
        close(error.toException())
      }
    }
    ref.addValueEventListener(listener)
    awaitClose { ref.removeEventListener(listener) }
  }
}
