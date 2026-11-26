package com.looks.app.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class UserSettingsRepository(
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
  fun ringOptIn(): Flow<Boolean> = callbackFlow {
    val uid = auth.currentUser?.uid
    if (uid == null) {
      trySend(false)
      close()
      return@callbackFlow
    }

    val registration = firestore.collection("users").document(uid)
      .addSnapshotListener { snapshot, error ->
        if (error != null) {
          close(error)
          return@addSnapshotListener
        }
        trySend(snapshot?.getBoolean("ringOptIn") == true)
      }
    awaitClose { registration.remove() }
  }

  suspend fun setRingOptIn(enabled: Boolean) {
    val uid = auth.currentUser?.uid ?: return
    firestore.collection("users").document(uid).set(
      mapOf(
        "ringOptIn" to enabled,
        "updatedAt" to FieldValue.serverTimestamp(),
      ),
      SetOptions.merge(),
    ).await()
  }
}
