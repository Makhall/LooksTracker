package com.looks.app.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

class ProfileRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    suspend fun getProfile(uid: String): UserProfile? {
        val snapshot = firestore.collection("users").document(uid).get().await()
        if (!snapshot.exists()) return null

        return UserProfile(
            uid = snapshot.getString("uid") ?: uid,
            displayName = snapshot.getString("displayName").orEmpty(),
            avatarEmoji = snapshot.getString("avatarEmoji") ?: "🦊",
            avatarColor = snapshot.getString("avatarColor") ?: "#F79009",
            createdAt = snapshot.getTimestamp("createdAt"),
            circleIds = (snapshot.get("circleIds") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty(),
            historyRetentionDays = (
                (snapshot.get("settings") as? Map<*, *>)?.get("historyRetentionDays") as? Number
                )?.toInt()?.coerceIn(7, 90) ?: 7,
        )
    }

    suspend fun saveHistoryRetention(uid: String, days: Int) {
        firestore.collection("users")
            .document(uid)
            .update("settings.historyRetentionDays", days.coerceIn(7, 90))
            .await()
    }

    suspend fun saveProfile(
        uid: String,
        displayName: String,
        avatarEmoji: String,
        avatarColor: String,
        isNew: Boolean,
    ) {
        val data = mutableMapOf<String, Any>(
            "uid" to uid,
            "displayName" to displayName,
            "avatarEmoji" to avatarEmoji,
            "avatarColor" to avatarColor,
            "updatedAt" to FieldValue.serverTimestamp(),
        )

        if (isNew) {
            data["createdAt"] = FieldValue.serverTimestamp()
            data["settings"] = mapOf(
                "theme" to "system",
                "units" to "metric",
                "shareHistory" to true,
                "historyRetentionDays" to 7,
                "allowLiveWatch" to true,
            )
        }

        firestore.collection("users")
            .document(uid)
            .set(data, SetOptions.merge())
            .await()
    }
}
