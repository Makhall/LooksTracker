package com.looks.app.data

import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class LiveMember(
    val uid: String,
    val lat: Double?,
    val lng: Double?,
    val accuracyMeters: Float?,
    val battery: Int?,
    val charging: Boolean,
    val online: Boolean,
    val liveMode: Boolean,
    val liveUntil: Long?,
    val updatedAt: Long,
    val speedMps: Float?,
    val heading: Float?,
    val provider: String?,
    val network: String?,
    val motion: String?,
    val mock: Boolean,
) {
    val hasLocation: Boolean
        get() = lat != null && lng != null

    fun isStale(now: Long = System.currentTimeMillis()): Boolean =
        !online || updatedAt <= 0L || now - updatedAt > STALE_AFTER_MS

    companion object {
        const val STALE_AFTER_MS = 3 * 60_000L
    }
}

class LiveLocationRepository(
    private val database: FirebaseDatabase = FirebaseDatabaseProvider.get(),
) {
    fun observeCircle(cid: String): Flow<Map<String, LiveMember>> = callbackFlow {
        val reference = database.getReference("live/$cid")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val members = snapshot.children.mapNotNull { child ->
                    val uid = child.key ?: return@mapNotNull null
                    val state = child.child("state")
                    LiveMember(
                        uid = uid,
                        lat = state.child("lat").number()?.toDouble(),
                        lng = state.child("lng").number()?.toDouble(),
                        accuracyMeters = state.child("accuracy").number()?.toFloat(),
                        battery = state.child("battery").number()?.toInt(),
                        charging = state.child("charging").boolean() ?: false,
                        online = child.child("online").boolean() ?: false,
                        liveMode = child.child("liveMode").boolean() ?: false,
                        liveUntil = child.child("liveUntil").number()?.toLong(),
                        updatedAt = state.child("ts").number()?.toLong() ?: 0L,
                        speedMps = state.child("speed").number()?.toFloat(),
                        heading = state.child("heading").number()?.toFloat(),
                        provider = state.child("provider").string(),
                        network = state.child("network").string(),
                        motion = state.child("motion").string(),
                        mock = state.child("mock").boolean() ?: false,
                    )
                }.associateBy { it.uid }

                trySend(members)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }

        reference.addValueEventListener(listener)
        awaitClose { reference.removeEventListener(listener) }
    }
}

private fun DataSnapshot.number(): Number? = value as? Number

private fun DataSnapshot.boolean(): Boolean? = value as? Boolean

private fun DataSnapshot.string(): String? = value as? String
