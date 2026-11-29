package com.looks.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class CircleSummary(
    val id: String,
    val name: String,
    val ownerUid: String,
    val memberCount: Int,
)

data class CircleMember(
    val uid: String,
    val displayName: String,
    val avatarEmoji: String,
    val avatarColor: String,
    val role: String,
    val shareLocation: Boolean,
    val shareHistory: Boolean,
    val liveWatchAllowed: Boolean,
) {
    val isOwner: Boolean
        get() = role == "owner"
}

data class CircleData(
    val circle: CircleSummary,
    val members: List<CircleMember>,
)

data class InviteInfo(
    val code: String,
    val expiresAt: String,
    val expiresInSeconds: Int,
)

@Serializable
data class CircleDto(
    val id: String,
    val name: String,
    val ownerUid: String,
    val memberCount: Int,
    val role: String? = null,
)

@Serializable
data class CircleEnvelope(
    val circle: CircleDto,
)

@Serializable
data class InviteDto(
    val code: String,
    val expiresAt: String,
    val expiresInSeconds: Int,
)

@Serializable
data class ApiErrorDto(
    val error: String? = null,
    val message: String? = null,
)

@Serializable
data class CreateCircleRequest(val name: String)

@Serializable
data class JoinCircleRequest(val code: String)

@Serializable
data class CircleIdRequest(@SerialName("cid") val cid: String)

@Serializable
data class RemoveMemberRequest(
    @SerialName("cid") val cid: String,
    val uid: String,
)

@Serializable
data class CommandRequest(
    @SerialName("cid") val cid: String,
    val uid: String,
    val cmdId: String,
)

class CircleApiException(
    val code: String,
    override val message: String,
) : Exception(message)
