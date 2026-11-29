package com.looks.app.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await

class HistoryRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    suspend fun append(
        cid: String,
        uid: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Float?,
        speedMps: Float?,
        battery: Int?,
        charging: Boolean,
        timestamp: Long,
    ) {
        if (!awaitAuth(uid)) return
        val safeTimestamp = if (timestamp > 0L) timestamp else System.currentTimeMillis()
        val data = mutableMapOf<String, Any>(
            "uid" to uid,
            "lat" to lat,
            "lng" to lng,
            "charging" to charging,
            "ts" to Timestamp(Date(safeTimestamp)),
            "ingestedAt" to FieldValue.serverTimestamp(),
        )
        accuracyMeters?.let { data["accuracy"] = it }
        speedMps?.let { data["speed"] = it }
        battery?.let { data["battery"] = it }

        val reference = firestore.collection("circles")
            .document(cid)
            .collection("historyPoints")
            .document("${uid}_$safeTimestamp")
        try {
            reference.set(data).await()
        } catch (error: FirebaseFirestoreException) {
            if (error.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw error
            // The first write after a process restart can hit a write stream
            // that opened before the anonymous token was restored. Retry once
            // on a fresh stream; the rule permits an idempotent self-update.
            delay(750L)
            reference.set(data).await()
        }
    }

    /**
     * The foreground service can request its first fix before Firebase Auth has
     * restored the anonymous user, which makes Firestore evaluate the write as
     * unauthenticated. Wait briefly for the persisted user instead of dropping
     * the history point.
     */
    private suspend fun awaitAuth(uid: String): Boolean {
        val auth = FirebaseAuth.getInstance()
        repeat(100) {
            if (auth.currentUser?.uid == uid) return true
            delay(100L)
        }
        return false
    }

    suspend fun loadDay(
        cid: String,
        uid: String,
        startMs: Long,
        endMs: Long,
    ): List<HistoryPoint> {
        val points = mutableListOf<HistoryPoint>()
        var lastTimestamp: Timestamp? = null
        var page = 0
        while (page < MAX_PAGES) {
            var query = firestore.collection("circles")
                .document(cid)
                .collection("historyPoints")
                .whereEqualTo("uid", uid)
                .whereGreaterThanOrEqualTo("ts", Timestamp(Date(startMs)))
                .whereLessThan("ts", Timestamp(Date(endMs)))
                .orderBy("ts", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE)

            lastTimestamp?.let { query = query.startAfter(it) }
            val snapshot = query.get().await()
            if (snapshot.isEmpty) break

            snapshot.documents.forEach { document ->
                val ts = document.getTimestamp("ts")?.toDate()?.time ?: return@forEach
                points += HistoryPoint(
                    id = document.id,
                    uid = document.getString("uid") ?: uid,
                    lat = document.getDouble("lat") ?: return@forEach,
                    lng = document.getDouble("lng") ?: return@forEach,
                    accuracyMeters = document.getDouble("accuracy")?.toFloat(),
                    speedMps = document.getDouble("speed")?.toFloat(),
                    battery = document.getLong("battery")?.toInt(),
                    charging = document.getBoolean("charging") ?: false,
                    timestamp = ts,
                )
            }

            lastTimestamp = snapshot.documents.lastOrNull()?.getTimestamp("ts")
            if (snapshot.size().toLong() < PAGE_SIZE || lastTimestamp == null) break
            page += 1
        }
        return points.sortedBy { it.timestamp }
    }

    suspend fun deleteOlderThan(
        cid: String,
        uid: String,
        cutoffMs: Long,
    ): Int {
        var deleted = 0
        repeat(MAX_DELETE_PAGES) {
            val snapshot = firestore.collection("circles")
                .document(cid)
                .collection("historyPoints")
                .whereEqualTo("uid", uid)
                .whereLessThan("ts", Timestamp(Date(cutoffMs)))
                .orderBy("ts", Query.Direction.DESCENDING)
                .limit(DELETE_BATCH_SIZE)
                .get()
                .await()

            if (snapshot.isEmpty) return deleted
            val batch = firestore.batch()
            snapshot.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            deleted += snapshot.size()
            if (snapshot.size().toLong() < DELETE_BATCH_SIZE) return deleted
        }
        return deleted
    }

    suspend fun deleteAllForUser(cid: String, uid: String): Int =
        deleteOlderThan(cid, uid, System.currentTimeMillis() + 60_000L)

    private companion object {
        const val PAGE_SIZE = 300L
        const val MAX_PAGES = 20
        const val DELETE_BATCH_SIZE = 400L
        const val MAX_DELETE_PAGES = 500
    }
}
