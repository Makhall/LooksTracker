package com.looks.app.tracking

import com.looks.app.data.Place
import java.util.UUID
import kotlin.math.min

data class GeofenceTransition(
  val place: Place,
  val type: String,
  val eventId: String,
  val atMs: Long,
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
)

private data class PlaceState(
  var inside: Boolean = false,
  var insideCount: Int = 0,
  var outsideCount: Int = 0,
  var insideSinceMs: Long = 0L,
  var lastEventAtMs: Long = 0L,
)

/**
 * Local geofence evaluator with accuracy-aware hysteresis and dwell.
 * Emits at most one enter/exit transition per place per cooldown window.
 */
class GeofenceEvaluator(
  private val cooldownMs: Long = 5 * 60_000,
) {
  private val states = mutableMapOf<String, PlaceState>()

  fun onFix(places: List<Place>, sample: LocationSample): List<GeofenceTransition> {
    val transitions = mutableListOf<GeofenceTransition>()

    for (place in places) {
      val key = "${place.circleId}/${place.id}"
      val state = states.getOrPut(key) { PlaceState() }
      val distance = haversineMeters(sample.lat, sample.lng, place.lat, place.lng)
      val margin = min(25.0, place.radiusM * 0.25)

      val inside = distance <= place.radiusM - margin
      val outside = distance >= place.radiusM + margin
      val now = sample.capturedAtMs

      if (inside) {
        state.insideCount += 1
        state.outsideCount = 0
        if (state.insideSinceMs == 0L) state.insideSinceMs = now
      } else if (outside) {
        state.outsideCount += 1
        state.insideCount = 0
        state.insideSinceMs = 0L
      }

      val cooldownOver = state.lastEventAtMs == 0L ||
        now - state.lastEventAtMs >= cooldownMs
      val dwellOver = now - state.insideSinceMs >= place.dwellSeconds * 1000L

      if (!state.inside && inside && state.insideCount >= 2 && dwellOver &&
        place.alertOnEnter && cooldownOver
      ) {
        state.inside = true
        state.lastEventAtMs = now
        transitions += transition(place, "enter", sample)
      } else if (state.inside && outside && state.outsideCount >= 2 &&
        place.alertOnExit && cooldownOver
      ) {
        state.inside = false
        state.lastEventAtMs = now
        transitions += transition(place, "exit", sample)
      }
    }

    return transitions
  }

  private fun transition(
    place: Place,
    type: String,
    sample: LocationSample,
  ) = GeofenceTransition(
    place = place,
    type = type,
    eventId = UUID.randomUUID().toString(),
    atMs = sample.capturedAtMs,
    lat = sample.lat,
    lng = sample.lng,
    accuracyM = sample.accuracyM,
  )
}
