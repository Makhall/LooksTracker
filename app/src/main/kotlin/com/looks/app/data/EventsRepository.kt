package com.looks.app.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class CircleEvent(
  val id: String,
  val type: String,
  val actorUid: String,
  val placeName: String?,
  val createdAtMs: Long,
  val expiresAtMs: Long,
)

class EventsRepository(
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
) {
  fun events(circleId: String): Flow<List<CircleEvent>> = callbackFlow {
    val ref = db.getReference("events/$circleId")
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        val events = snapshot.children.mapNotNull { child ->
          val id = child.key ?: return@mapNotNull null
          val type = child.child("type").getValue(String::class.java)
            ?: return@mapNotNull null
          val actorUid = child.child("actorUid").getValue(String::class.java)
            ?: return@mapNotNull null
          val createdAtMs = child.longValue("createdAtMs") ?: return@mapNotNull null
          CircleEvent(
            id = id,
            type = type,
            actorUid = actorUid,
            placeName = child.child("placeName").getValue(String::class.java),
            createdAtMs = createdAtMs,
            expiresAtMs = child.longValue("expiresAtMs") ?: Long.MAX_VALUE,
          )
        }
        trySend(events.sortedByDescending { it.createdAtMs })
      }

      override fun onCancelled(error: DatabaseError) {
        close(error.toException())
      }
    }
    ref.addValueEventListener(listener)
    awaitClose { ref.removeEventListener(listener) }
  }
}

private fun DataSnapshot.longValue(key: String): Long? = when (val value = child(key).value) {
  is Number -> value.toLong()
  is String -> value.toLongOrNull()
  else -> null
}
