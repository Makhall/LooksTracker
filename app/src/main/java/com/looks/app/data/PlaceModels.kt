package com.looks.app.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.Date
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class Place(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val radiusM: Float,
    val notifyEnter: Boolean,
    val notifyExit: Boolean,
    val memberUids: List<String>,
    val createdBy: String,
    val createdAtMs: Long,
)

data class PlaceDraft(
    val placeId: String? = null,
    val name: String,
    val lat: Double,
    val lng: Double,
    val radiusM: Float,
    val notifyEnter: Boolean,
    val notifyExit: Boolean,
    val memberUids: List<String>,
    val existing: Place? = null,
)

class PlaceRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    fun observePlaces(cid: String): Flow<List<Place>> = callbackFlow {
        val reference = firestore.collection("circles")
            .document(cid)
            .collection("places")
        val listener = reference
            .orderBy("name", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val places = snapshot?.documents.orEmpty().mapNotNull { document ->
                    parsePlace(document.id, document.data)
                }
                trySend(places)
            }
        awaitClose { listener.remove() }
    }

    suspend fun getPlace(cid: String, placeId: String): Place? {
        val snapshot = firestore.collection("circles")
            .document(cid)
            .collection("places")
            .document(placeId)
            .get()
            .await()
        return if (snapshot.exists()) parsePlace(placeId, snapshot.data) else null
    }

    suspend fun savePlace(cid: String, uid: String, draft: PlaceDraft): String {
        val collection = firestore.collection("circles")
            .document(cid)
            .collection("places")
        val reference = draft.placeId?.let { collection.document(it) }
            ?: collection.document()
        val data = mutableMapOf<String, Any>(
            "name" to draft.name.trim(),
            "lat" to draft.lat,
            "lng" to draft.lng,
            "radiusM" to draft.radiusM,
            "notifyEnter" to draft.notifyEnter,
            "notifyExit" to draft.notifyExit,
            "memberUids" to draft.memberUids,
            "createdBy" to (draft.existing?.createdBy ?: uid),
        )
        if (draft.existing != null && draft.existing.createdAtMs > 0L) {
            data["createdAt"] = Timestamp(Date(draft.existing.createdAtMs))
        } else {
            data["createdAt"] = FieldValue.serverTimestamp()
        }
        reference.set(data).await()
        return reference.id
    }

    suspend fun deletePlace(cid: String, placeId: String) {
        firestore.collection("circles")
            .document(cid)
            .collection("places")
            .document(placeId)
            .delete()
            .await()
    }

    private fun parsePlace(id: String, data: Map<String, Any>?): Place? {
        if (data == null) return null
        val lat = (data["lat"] as? Number)?.toDouble() ?: return null
        val lng = (data["lng"] as? Number)?.toDouble() ?: return null
        val createdAt = (data["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L
        return Place(
            id = id,
            name = (data["name"] as? String).orEmpty().ifBlank { "Place" },
            lat = lat,
            lng = lng,
            radiusM = (data["radiusM"] as? Number)?.toFloat() ?: 150f,
            notifyEnter = data["notifyEnter"] as? Boolean ?: true,
            notifyExit = data["notifyExit"] as? Boolean ?: true,
            memberUids = (data["memberUids"] as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty(),
            createdBy = (data["createdBy"] as? String).orEmpty(),
            createdAtMs = createdAt,
        )
    }
}
