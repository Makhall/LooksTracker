package com.looks.app.tracking

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationSample(
  val lat: Double,
  val lng: Double,
  val accuracyM: Double,
  val speedMps: Float?,
  val capturedAtMs: Long,
)

enum class TrackingMode(val intervalMs: Long, val label: String) {
  BOOST(5_000L, "Live boost"),
  MOVING(10_000L, "Live"),
  STILL(30_000L, "Live"),
  POWER_SAVE(60_000L, "Power save"),
}

data class CadenceState(
  val mode: TrackingMode,
  val intervalMs: Long,
  val boosted: Boolean,
  val degraded: Boolean,
)

/**
 * Pure movement/interval policy. No Android dependencies so it can be unit
 * tested. Requested intervals are hints for the OS, not guarantees.
 */
class CadenceController {
  private var last: LocationSample? = null
  private var movingSignals = 0
  private var stillSignals = 0
  private var baseMode = TrackingMode.STILL
  private var lastMovementAt = 0L

  fun onFix(sample: LocationSample): TrackingMode {
    val previous = last
    if (previous == null) {
      last = sample
      lastMovementAt = sample.capturedAtMs
      if ((sample.speedMps ?: 0f) >= 0.8f) {
        movingSignals = 2
        baseMode = TrackingMode.MOVING
      }
      return baseMode
    }

    val elapsedSeconds = ((sample.capturedAtMs - previous.capturedAtMs).coerceAtLeast(1)) / 1000.0
    val distance = haversineMeters(previous.lat, previous.lng, sample.lat, sample.lng)
    val derivedSpeed = distance / elapsedSeconds
    val speed = sample.speedMps?.takeIf { it >= 0f }?.toDouble() ?: derivedSpeed

    if (speed >= 0.8 || distance >= 30.0) {
      movingSignals += 1
      stillSignals = 0
      lastMovementAt = sample.capturedAtMs
      if (movingSignals >= 2) baseMode = TrackingMode.MOVING
    } else {
      stillSignals += 1
      movingSignals = 0
      val idleMs = sample.capturedAtMs - lastMovementAt
      if (stillSignals >= 3 || idleMs >= 120_000L) baseMode = TrackingMode.STILL
    }

    last = sample
    return baseMode
  }

  fun decide(boost: Boolean, degraded: Boolean): CadenceState {
    val mode = when {
      degraded -> TrackingMode.POWER_SAVE
      boost -> TrackingMode.BOOST
      else -> baseMode
    }
    return CadenceState(
      mode = mode,
      intervalMs = mode.intervalMs,
      boosted = boost && !degraded,
      degraded = degraded,
    )
  }
}

/** Great-circle distance in meters. */
internal fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
  val earthRadius = 6_371_000.0
  val dLat = Math.toRadians(lat2 - lat1)
  val dLng = Math.toRadians(lng2 - lng1)
  val a = sin(dLat / 2) * sin(dLat / 2) +
    cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
    sin(dLng / 2) * sin(dLng / 2)
  return earthRadius * 2 * asin(min(1.0, sqrt(a)))
}
