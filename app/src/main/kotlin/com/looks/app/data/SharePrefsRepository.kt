package com.looks.app.data

import android.os.Handler
import android.os.Looper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class SharePrefs(
  val liveEnabled: Boolean,
  val expiresAtMs: Long,
  val historyRecordEnabled: Boolean = false,
  val historyVisible: Boolean = false,
)

data class LiveLocation(
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
  val batteryPct: Int,
  val charging: Boolean,
  val motion: String,
  val updatedAtMs: Long,
  val seq: Long,
  val degraded: Boolean = false,
)

class SharePrefsRepository(
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val db: FirebaseDatabase = FirebaseDatabase.getInstance(),
) {
  fun sharePrefs(circleId: String): Flow<SharePrefs?> = callbackFlow {
    val uid = auth.currentUser?.uid
    if (uid == null) {
      trySend(null)
      close()
      return@callbackFlow
    }

    val ref = db.getReference("sharePrefs/$circleId/$uid")
    val handler = Handler(Looper.getMainLooper())
    val listener = object : ValueEventListener {
      override fun onDataChange(snapshot: DataSnapshot) {
        handler.removeCallbacksAndMessages(null)
        if (!snapshot.exists()) {
          trySend(null)
          return
        }
        trySend(
          SharePrefs(
            liveEnabled = snapshot.child("liveEnabled").getValue(Boolean::class.java) == true,
            expiresAtMs = snapshot.child("expiresAtMs").getValue(Long::class.java) ?: 0L,
            historyRecordEnabled =
              snapshot.child("historyRecordEnabled").getValue(Boolean::class.java) == true,
            historyVisible =
              snapshot.child("historyVisible").getValue(Boolean::class.java) == true,
          ),
        )
      }

      override fun onCancelled(error: DatabaseError) {
        // Auth can briefly race the first listener after sign-in. Retry so the
        // sharing state recovers without reopening the screen.
        trySend(null)
        ref.removeEventListener(this)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ ref.addValueEventListener(this) }, 1_500)
      }
    }

    ref.addValueEventListener(listener)
    awaitClose {
      handler.removeCallbacksAndMessages(null)
      ref.removeEventListener(listener)
    }
  }

  suspend fun updatePrefs(
    circleId: String,
    liveEnabled: Boolean,
    expiresAtMs: Long,
    historyRecordEnabled: Boolean,
    historyVisible: Boolean,
  ) {
    val uid = auth.currentUser?.uid ?: error("Not signed in")
    db.getReference("sharePrefs/$circleId/$uid").setValue(
      mapOf(
        "liveEnabled" to liveEnabled,
        "expiresAtMs" to expiresAtMs,
        "historyRecordEnabled" to historyRecordEnabled,
        "historyVisible" to historyVisible,
        "updatedAtMs" to System.currentTimeMillis(),
      ),
    ).await()
  }
}

fun DataSnapshot.toLiveLocation(): LiveLocation? {
  if (!exists()) return null
  val lat = (child("lat").value as? Number)?.toDouble() ?: return null
  val lng = (child("lng").value as? Number)?.toDouble() ?: return null
  val accuracy = (child("accuracyM").value as? Number)?.toDouble() ?: 0.0
  val battery = (child("batteryPct").value as? Number)?.toInt() ?: 0
  val charging = child("charging").getValue(Boolean::class.java) ?: false
  val motion = child("motion").getValue(String::class.java) ?: "unknown"
  val updatedAt = (child("updatedAtMs").value as? Number)?.toLong() ?: 0L
  val seq = (child("seq").value as? Number)?.toLong() ?: 0L
  val degraded = child("degraded").getValue(Boolean::class.java) ?: false

  return LiveLocation(
    lat = lat,
    lng = lng,
    accuracyM = accuracy,
    batteryPct = battery,
    charging = charging,
    motion = motion,
    updatedAtMs = updatedAt,
    seq = seq,
    degraded = degraded,
  )
}
