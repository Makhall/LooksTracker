package com.looks.app.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class Place(
  val id: String,
  val circleId: String,
  val name: String,
  val lat: Double,
  val lng: Double,
  val radiusM: Double,
  val alertOnEnter: Boolean,
  val alertOnExit: Boolean,
  val dwellSeconds: Int,
)

class PlacesRepository(
  private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
  fun places(circleId: String): Flow<List<Place>> = callbackFlow {
    val registration = firestore
      .collection("circles").document(circleId).collection("places")
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          close(error)
          return@addSnapshotListener
        }
        val places = snapshot?.documents.orEmpty().mapNotNull { doc ->
          val lat = doc.getDouble("lat") ?: return@mapNotNull null
          val lng = doc.getDouble("lng") ?: return@mapNotNull null
          Place(
            id = doc.id,
            circleId = circleId,
            name = doc.getString("name") ?: "Place",
            lat = lat,
            lng = lng,
            radiusM = doc.getDouble("radiusM") ?: 200.0,
            alertOnEnter = doc.getBoolean("alertOnEnter") ?: true,
            alertOnExit = doc.getBoolean("alertOnExit") ?: true,
            dwellSeconds = (doc.getLong("dwellSeconds") ?: 60L).toInt(),
          )
        }
        trySend(places)
      }
    awaitClose { registration.remove() }
  }
}
