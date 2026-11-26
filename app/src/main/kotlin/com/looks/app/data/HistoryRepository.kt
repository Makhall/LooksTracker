package com.looks.app.data

import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await

data class HistorySample(
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
  val updatedAtMs: Long,
)

class HistoryRepository(
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
) {
  suspend fun load(circleId: String, uid: String, day: String): List<HistorySample> {
    val snapshot = db.getReference("history/$circleId/$uid/$day").get().await()
    return snapshot.children.mapNotNull { child ->
      val lat = (child.child("lat").value as? Number)?.toDouble() ?: return@mapNotNull null
      val lng = (child.child("lng").value as? Number)?.toDouble() ?: return@mapNotNull null
      val accuracy = (child.child("accuracyM").value as? Number)?.toDouble() ?: 0.0
      val updated = (child.child("updatedAtMs").value as? Number)?.toLong() ?: 0L
      HistorySample(lat, lng, accuracy, updated)
    }.sortedBy { it.updatedAtMs }
  }

  suspend fun deleteDay(circleId: String, uid: String, day: String) {
    db.getReference("history/$circleId/$uid/$day").removeValue().await()
  }
}
