package com.looks.app.data

import com.google.firebase.Timestamp

data class UserProfile(
    val uid: String,
    val displayName: String,
    val avatarEmoji: String,
    val avatarColor: String,
    val createdAt: Timestamp? = null,
    val circleIds: List<String> = emptyList(),
    val historyRetentionDays: Int = 7,
)
