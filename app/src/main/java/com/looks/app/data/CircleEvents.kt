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
    val targetUid: String?,
    val placeId: String?,
    val placeName: String?,
    val lat: Double?,
    val lng: Double?,
    val timestamp: Long,
) {
    val isArrival: Boolean
        get() = type == "geofence_enter"
}

class CircleEventsRepository(
    private val database: FirebaseDatabase = FirebaseDatabaseProvider.get(),
) {
    fun observeRecent(cid: String, limit: Int = 20): Flow<List<CircleEvent>> = callbackFlow {
        val reference = database.getReference("events/$cid").limitToLast(limit)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val events = snapshot.children.mapNotNull { child ->
                    val id = child.key ?: return@mapNotNull null
                    val data = child.value as? Map<*, *> ?: return@mapNotNull null
                    val eventData = data["data"] as? Map<*, *>
                    CircleEvent(
                        id = id,
                        type = data["type"] as? String ?: return@mapNotNull null,
                        actorUid = data["actorUid"] as? String ?: return@mapNotNull null,
                        targetUid = data["targetUid"] as? String,
                        placeId = data["placeId"] as? String,
                        placeName = eventData?.get("placeName") as? String,
                        lat = (eventData?.get("lat") as? Number)?.toDouble(),
                        lng = (eventData?.get("lng") as? Number)?.toDouble(),
                        timestamp = (data["ts"] as? Number)?.toLong() ?: 0L,
                    )
                }.sortedByDescending { it.timestamp }
                trySend(events)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }
}
