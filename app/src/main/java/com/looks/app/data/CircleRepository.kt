package com.looks.app.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class CircleRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
) {
    suspend fun loadCircle(cid: String): CircleData? {
        val circleSnapshot = firestore.collection("circles")
            .document(cid)
            .get()
            .await()
        if (!circleSnapshot.exists()) return null

        val membersSnapshot = firestore.collection("circles")
            .document(cid)
            .collection("members")
            .get()
            .await()

        val members = membersSnapshot.documents.mapNotNull { document ->
            val uid = document.getString("uid") ?: document.id
            CircleMember(
                uid = uid,
                displayName = document.getString("displayName").orEmpty().ifBlank { "Member" },
                avatarEmoji = document.getString("avatarEmoji") ?: "🦊",
                avatarColor = document.getString("avatarColor") ?: "#F79009",
                role = document.getString("role") ?: "member",
                shareLocation = document.getBoolean("shareLocation") ?: true,
                shareHistory = document.getBoolean("shareHistory") ?: true,
                liveWatchAllowed = document.getBoolean("liveWatchAllowed") ?: true,
            )
        }.sortedWith(compareByDescending<CircleMember> { it.isOwner }
            .thenBy { it.displayName.lowercase() })

        return CircleData(
            circle = CircleSummary(
                id = cid,
                name = circleSnapshot.getString("name").orEmpty().ifBlank { "Circle" },
                ownerUid = circleSnapshot.getString("ownerUid").orEmpty(),
                memberCount = circleSnapshot.getLong("memberCount")?.toInt() ?: members.size,
            ),
            members = members,
        )
    }
}
