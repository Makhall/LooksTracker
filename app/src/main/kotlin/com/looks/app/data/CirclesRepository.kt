package com.looks.app.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

data class CircleSummary(
  val id: String,
  val name: String,
  val role: String,
) {
  val isOwner: Boolean get() = role == "owner"
}

data class CircleMember(
  val uid: String,
  val role: String,
  val displayName: String,
) {
  val isOwner: Boolean get() = role == "owner"
}

class CirclesRepository(
  private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
  private val worker: WorkerClient = WorkerClient(),
) {
  fun circles(uid: String): Flow<List<CircleSummary>> = callbackFlow {
    val registration = firestore
      .collection("users").document(uid).collection("circleIndex")
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          close(error)
          return@addSnapshotListener
        }
        val items = snapshot?.documents.orEmpty().mapNotNull { doc ->
          val name = doc.getString("name") ?: return@mapNotNull null
          CircleSummary(
            id = doc.id,
            name = name,
            role = doc.getString("role") ?: "member",
          )
        }
        trySend(items.sortedBy { it.name.lowercase() })
      }
    awaitClose { registration.remove() }
  }

  fun members(circleId: String): Flow<List<CircleMember>> = callbackFlow {
    val registration = firestore
      .collection("circles").document(circleId).collection("members")
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          close(error)
          return@addSnapshotListener
        }
        val items = snapshot?.documents.orEmpty().map { doc ->
          CircleMember(
            uid = doc.id,
            role = doc.getString("role") ?: "member",
            displayName = doc.getString("displayName") ?: doc.id.take(6),
          )
        }
        trySend(items.sortedWith(compareByDescending<CircleMember> { it.isOwner }.thenBy { it.displayName.lowercase() }))
      }
    awaitClose { registration.remove() }
  }

  suspend fun createCircle(name: String): CircleCreated = worker.createCircle(name)

  suspend fun createInvite(
    circleId: String,
    maxUses: Int = 5,
    expiresHours: Int = 24,
  ): InviteCreated = worker.createInvite(circleId, maxUses, expiresHours)

  suspend fun redeem(code: String): RedeemResult = worker.redeem(code)

  suspend fun leave(circleId: String) = worker.leave(circleId)

  suspend fun removeMember(circleId: String, uid: String) = worker.removeMember(circleId, uid)
}
