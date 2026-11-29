package com.looks.app.data

import com.google.firebase.auth.FirebaseAuth
import com.looks.app.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class CircleApi(
    private val baseUrl: String = BuildConfig.WORKER_BASE_URL,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun createCircle(name: String): CircleSummary {
        val response = post(
            path = "/v1/circles",
            body = json.encodeToString(CreateCircleRequest(name)),
        )
        return json.decodeFromString<CircleEnvelope>(response).circle.toSummary()
    }

    suspend fun createInvite(cid: String): InviteInfo {
        val response = post(
            path = "/v1/invites",
            body = json.encodeToString(CircleIdRequest(cid)),
        )
        val dto = json.decodeFromString<InviteDto>(response)
        return InviteInfo(
            code = dto.code,
            expiresAt = dto.expiresAt,
            expiresInSeconds = dto.expiresInSeconds,
        )
    }

    suspend fun joinCircle(code: String): CircleSummary {
        val response = post(
            path = "/v1/join",
            body = json.encodeToString(JoinCircleRequest(code)),
        )
        return json.decodeFromString<CircleEnvelope>(response).circle.toSummary()
    }

    suspend fun leaveCircle(cid: String) {
        post(
            path = "/v1/leave",
            body = json.encodeToString(CircleIdRequest(cid)),
        )
    }

    suspend fun removeMember(cid: String, targetUid: String) {
        post(
            path = "/v1/members/remove",
            body = json.encodeToString(RemoveMemberRequest(cid, targetUid)),
        )
    }

    suspend fun ring(cid: String, targetUid: String, cmdId: String) {
        post(
            path = "/v1/ring",
            body = json.encodeToString(CommandRequest(cid, targetUid, cmdId)),
        )
    }

    suspend fun locate(cid: String, targetUid: String, cmdId: String) {
        post(
            path = "/v1/locate",
            body = json.encodeToString(CommandRequest(cid, targetUid, cmdId)),
        )
    }

    private suspend fun post(path: String, body: String): String {
        val firebaseUser = auth.currentUser
            ?: throw CircleApiException("UNAUTHENTICATED", "Sign in again to continue.")
        val token = firebaseUser.getIdToken(false).await().token
            ?: throw CircleApiException("UNAUTHENTICATED", "Could not get a session token.")

        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("Authorization", "Bearer $token")
            .post(body.toRequestBody(mediaType))
            .build()

        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val error = runCatching {
                        json.decodeFromString<ApiErrorDto>(text)
                    }.getOrNull()
                    throw CircleApiException(
                        code = error?.error ?: "HTTP_${response.code}",
                        message = error?.message ?: "The circle request failed.",
                    )
                }
                text
            }
        }
    }
}

private fun CircleDto.toSummary(): CircleSummary = CircleSummary(
    id = id,
    name = name,
    ownerUid = ownerUid,
    memberCount = memberCount,
)
