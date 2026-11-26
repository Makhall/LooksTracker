package com.looks.app.ui.place

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.looks.app.data.CirclesRepository
import com.looks.app.data.LiveLocation
import com.looks.app.data.toLiveLocation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class PlaceMemberLocation(
  val uid: String,
  val displayName: String,
  val lat: Double,
  val lng: Double,
  val updatedAtMs: Long,
)

class PlaceEditViewModel(
  circleId: String,
  private val circlesRepository: CirclesRepository = CirclesRepository(),
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
) : ViewModel() {
  private val _members = MutableStateFlow<List<PlaceMemberLocation>>(emptyList())
  val members: StateFlow<List<PlaceMemberLocation>> = _members.asStateFlow()

  val selfUid: String? = auth.currentUser?.uid
  private val live = mutableMapOf<String, LiveLocation?>()
  private val listeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()

  init {
    viewModelScope.launch {
      circlesRepository.members(circleId)
        .catch { emit(emptyList()) }
        .collect { members ->
          syncListeners(circleId, members.map { it.uid to it.displayName })
        }
    }
  }

  private fun syncListeners(circleId: String, members: List<Pair<String, String>>) {
    val wanted = members.map { it.first }.toSet()
    val removed = listeners.keys - wanted
    removed.forEach { uid ->
      listeners.remove(uid)?.let { (ref, listener) -> ref.removeEventListener(listener) }
      live.remove(uid)
    }

    members.forEach { (uid, name) ->
      if (listeners.containsKey(uid)) return@forEach
      val ref = db.getReference("live/$circleId/$uid")
      val listener = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) {
          live[uid] = snapshot.toLiveLocation()
          publish(members)
        }

        override fun onCancelled(error: DatabaseError) {
          live[uid] = null
          publish(members)
        }
      }
      ref.addValueEventListener(listener)
      listeners[uid] = ref to listener
    }
    publish(members)
  }

  private fun publish(members: List<Pair<String, String>>) {
    _members.value = members.mapNotNull { (uid, name) ->
      val location = live[uid] ?: return@mapNotNull null
      PlaceMemberLocation(
        uid = uid,
        displayName = name,
        lat = location.lat,
        lng = location.lng,
        updatedAtMs = location.updatedAtMs,
      )
    }
  }

  override fun onCleared() {
    listeners.values.forEach { (ref, listener) -> ref.removeEventListener(listener) }
    listeners.clear()
    super.onCleared()
  }
}
