package com.looks.app.data

import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

object WorkerConfig {
  const val BASE_URL = "https://looks-worker.siddiqmakhalli17.workers.dev"
}

class WorkerException(val status: Int, val code: String) : IOException("Worker $status: $code")

@Serializable
data class CircleCreated(
  val circleId: String,
  val name: String,
  val role: String,
)

@Serializable
data class InviteCreated(
  val code: String,
  val circleId: String,
  val expiresAt: String,
  val maxUses: Int,
)

@Serializable
data class RedeemResult(
  val circleId: String,
  val circleName: String,
  val role: String,
  val alreadyMember: Boolean = false,
)

@Serializable
data class PlaceCreated(
  val placeId: String,
  val name: String,
  val lat: Double,
  val lng: Double,
  val radiusM: Double,
  val alertOnEnter: Boolean,
  val alertOnExit: Boolean,
  val dwellSeconds: Int,
)

@Serializable
data class RingResult(
  val commandId: String,
  val expiresAtMs: Long,
  val sent: Int,
)

@Serializable
data class SosResult(
  val eventId: String,
  val sent: Int,
)

@Serializable
private data class NameRequest(val name: String)

@Serializable
private data class InviteRequest(val maxUses: Int, val expiresHours: Int)

@Serializable
private data class CodeRequest(val code: String)

@Serializable
private data class PlaceRequest(
  val placeId: String? = null,
  val name: String,
  val lat: Double,
  val lng: Double,
  val radiusM: Double,
  val alertOnEnter: Boolean,
  val alertOnExit: Boolean,
  val dwellSeconds: Int,
)

@Serializable
private data class GeofenceEventRequest(
  val eventId: String,
  val circleId: String,
  val placeId: String,
  val type: String,
  val atMs: Long,
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
)

@Serializable
private data class RingRequest(val circleId: String, val targetUid: String)

@Serializable
private data class SosRequest(
  val eventId: String,
  val circleId: String,
  val atMs: Long,
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
)

@Serializable
private data class SosAckRequest(val circleId: String, val eventId: String)

class WorkerClient(
  private val baseUrl: String = WorkerConfig.BASE_URL,
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
  private val client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .build(),
) {
  private val json = Json { ignoreUnknownKeys = true }
  private val mediaType = "application/json".toMediaType()

  suspend fun createCircle(name: String): CircleCreated =
    json.decodeFromString(
      CircleCreated.serializer(),
      post("/v1/circles", json.encodeToString(NameRequest.serializer(), NameRequest(name))),
    )

  suspend fun createInvite(
    circleId: String,
    maxUses: Int = 5,
    expiresHours: Int = 24,
  ): InviteCreated =
    json.decodeFromString(
      InviteCreated.serializer(),
      post(
        "/v1/circles/$circleId/invites",
        json.encodeToString(InviteRequest.serializer(), InviteRequest(maxUses, expiresHours)),
      ),
    )

  suspend fun redeem(code: String): RedeemResult =
    json.decodeFromString(
      RedeemResult.serializer(),
      post("/v1/invites/redeem", json.encodeToString(CodeRequest.serializer(), CodeRequest(code))),
    )

  suspend fun leave(circleId: String) {
    post("/v1/circles/$circleId/leave", "{}")
  }

  suspend fun removeMember(circleId: String, uid: String) {
    post("/v1/circles/$circleId/members/$uid/remove", "{}")
  }

  suspend fun createPlace(
    circleId: String,
    name: String,
    lat: Double,
    lng: Double,
    radiusM: Double,
    alertOnEnter: Boolean = true,
    alertOnExit: Boolean = true,
    dwellSeconds: Int = 0,
  ): PlaceCreated = upsertPlace(
    circleId = circleId,
    placeId = null,
    name = name,
    lat = lat,
    lng = lng,
    radiusM = radiusM,
    alertOnEnter = alertOnEnter,
    alertOnExit = alertOnExit,
    dwellSeconds = dwellSeconds,
  )

  suspend fun upsertPlace(
    circleId: String,
    placeId: String?,
    name: String,
    lat: Double,
    lng: Double,
    radiusM: Double,
    alertOnEnter: Boolean = true,
    alertOnExit: Boolean = true,
    dwellSeconds: Int = 0,
  ): PlaceCreated = json.decodeFromString(
    PlaceCreated.serializer(),
    post(
      "/v1/circles/$circleId/places",
      json.encodeToString(
        PlaceRequest.serializer(),
        PlaceRequest(
          placeId = placeId,
          name = name,
          lat = lat,
          lng = lng,
          radiusM = radiusM,
          alertOnEnter = alertOnEnter,
          alertOnExit = alertOnExit,
          dwellSeconds = dwellSeconds,
        ),
      ),
    ),
  )

  suspend fun deletePlace(circleId: String, placeId: String) {
    post("/v1/circles/$circleId/places/$placeId/delete", "{}")
  }

  suspend fun sendGeofenceEvent(
    eventId: String,
    circleId: String,
    placeId: String,
    type: String,
    atMs: Long,
    lat: Double,
    lng: Double,
    accuracyM: Double,
  ) {
    post(
      "/v1/events/geofence",
      json.encodeToString(
        GeofenceEventRequest.serializer(),
        GeofenceEventRequest(eventId, circleId, placeId, type, atMs, lat, lng, accuracyM),
      ),
    )
  }

  suspend fun ring(circleId: String, targetUid: String): RingResult =
    json.decodeFromString(
      RingResult.serializer(),
      post(
        "/v1/commands/ring",
        json.encodeToString(RingRequest.serializer(), RingRequest(circleId, targetUid)),
      ),
    )

  suspend fun sendSos(
    eventId: String,
    circleId: String,
    atMs: Long,
    lat: Double,
    lng: Double,
    accuracyM: Double,
  ): SosResult =
    json.decodeFromString(
      SosResult.serializer(),
      post(
        "/v1/events/sos",
        json.encodeToString(
          SosRequest.serializer(),
          SosRequest(eventId, circleId, atMs, lat, lng, accuracyM),
        ),
      ),
    )

  suspend fun ackSos(circleId: String, eventId: String) {
    post(
      "/v1/events/sos/ack",
      json.encodeToString(SosAckRequest.serializer(), SosAckRequest(circleId, eventId)),
    )
  }

  private suspend fun post(path: String, body: String): String = withContext(Dispatchers.IO) {
    val token = auth.currentUser?.getIdToken(false)?.await()?.token
      ?: throw WorkerException(401, "unauthorized")

    val request = Request.Builder()
      .url(baseUrl + path)
      .header("Authorization", "Bearer $token")
      .post(body.toRequestBody(mediaType))
      .build()

    client.newCall(request).execute().use { response ->
      val text = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        val code = runCatching {
          json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.content
        }.getOrNull() ?: "error"
        throw WorkerException(response.code, code)
      }
      text
    }
  }
}
