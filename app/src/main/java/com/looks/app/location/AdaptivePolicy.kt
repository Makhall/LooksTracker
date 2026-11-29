package com.looks.app.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Chooses a location request and decides when a fix is worth publishing.
 *
 * The policy is deliberately independent of Android classes so the state
 * machine can be unit tested on the JVM.
 */
class AdaptivePolicy(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var motion: MotionState = MotionState.Unknown
        private set

    var profile: TrackingProfile = TrackingProfiles.Starting
        private set

    private var lastSample: LocationSample? = null
    private var lastUploadSample: LocationSample? = null
    private var lastUploadAt: Long = 0L
    private var lastHistoryAt: Long = 0L
    private var lastMotionChangeAt: Long = 0L
    private var stationarySince: Long = 0L
    private var candidateMotion: MotionState? = null
    private var candidateReadings: Int = 0
    private var lowBattery: Boolean = false
    private var charging: Boolean = false
    private var liveUntil: Long = 0L

    fun setLiveUntil(untilMs: Long, now: Long = clock()): Boolean {
        liveUntil = untilMs
        return refreshProfile(now)
    }

    fun updateBattery(
        level: Int?,
        charging: Boolean,
        now: Long = clock(),
    ): Boolean {
        this.charging = charging
        lowBattery = level != null && level <= LOW_BATTERY_THRESHOLD && !charging
        return refreshProfile(now)
    }

    fun onFix(sample: LocationSample, now: Long = clock()): PolicyResult {
        val derivedMotion = classify(sample)
        if (derivedMotion != null) {
            updateMotion(derivedMotion, now)
        }

        val profileChanged = refreshProfile(now)
        lastSample = sample

        val shouldUpload = shouldUpload(sample, now)
        val shouldWriteHistory = lastHistoryAt == 0L ||
            now - lastHistoryAt >= historyIntervalMs()

        return PolicyResult(
            profile = profile,
            profileChanged = profileChanged,
            shouldUpload = shouldUpload,
            shouldWriteHistory = shouldWriteHistory,
        )
    }

    fun markUploaded(sample: LocationSample, now: Long = clock()) {
        lastUploadSample = sample
        lastUploadAt = now
    }

    fun markHistoryWritten(now: Long = clock()) {
        lastHistoryAt = now
    }

    fun isLive(now: Long = clock()): Boolean = now < liveUntil

    private fun classify(sample: LocationSample): MotionState? {
        val reportedSpeed = sample.speedMps
        val speed = when {
            reportedSpeed != null && reportedSpeed >= 0f -> reportedSpeed
            else -> lastSample?.let { previous ->
                val elapsedSeconds =
                    (sample.timestampMs - previous.timestampMs).coerceAtLeast(0L) / 1000.0
                if (elapsedSeconds <= 0.0) {
                    null
                } else {
                    (distanceMeters(previous, sample) / elapsedSeconds).toFloat()
                }
            }
        } ?: return null

        return when {
            speed > 5f -> MotionState.Vehicle
            speed >= 1.5f -> MotionState.Walking
            else -> MotionState.Stationary
        }
    }

    private fun updateMotion(next: MotionState, now: Long) {
        if (motion == MotionState.Unknown) {
            enterMotion(next, now)
            return
        }

        if (next == motion) {
            candidateMotion = null
            candidateReadings = 0
            return
        }

        if (candidateMotion == next) {
            candidateReadings += 1
        } else {
            candidateMotion = next
            candidateReadings = 1
        }

        val cooldownComplete = now - lastMotionChangeAt >= PROFILE_COOLDOWN_MS
        if (candidateReadings >= MOTION_CONFIRMATIONS && cooldownComplete) {
            enterMotion(next, now)
        }
    }

    private fun enterMotion(next: MotionState, now: Long) {
        motion = next
        candidateMotion = null
        candidateReadings = 0
        lastMotionChangeAt = now
        stationarySince = if (next == MotionState.Stationary) now else 0L
    }

    private fun refreshProfile(now: Long): Boolean {
        val next = effectiveProfile(now)
        val changed = next != profile
        profile = next
        return changed
    }

    private fun effectiveProfile(now: Long): TrackingProfile = when {
        isLive(now) -> TrackingProfiles.Live
        lowBattery && !charging -> TrackingProfiles.LowBattery
        motion == MotionState.Vehicle -> TrackingProfiles.Vehicle
        motion == MotionState.Walking -> TrackingProfiles.Walking
        motion == MotionState.Stationary &&
            stationarySince > 0L &&
            now - stationarySince >= DOZE_AFTER_MS -> TrackingProfiles.Dozing
        motion == MotionState.Stationary -> TrackingProfiles.Stationary
        else -> TrackingProfiles.Starting
    }

    private fun shouldUpload(sample: LocationSample, now: Long): Boolean {
        if (profile.kind == ProfileKind.Live) return true
        if (lastUploadAt == 0L) return true

        val moved = lastUploadSample?.let {
            distanceMeters(it, sample) >= profile.uploadDistanceM
        } ?: true
        val intervalElapsed = now - lastUploadAt >= profile.uploadIntervalMs
        return moved || intervalElapsed
    }

    private fun historyIntervalMs(): Long =
        if (profile.kind == ProfileKind.Live) LIVE_HISTORY_INTERVAL_MS else HISTORY_INTERVAL_MS

    companion object {
        const val LOW_BATTERY_THRESHOLD = 15
        const val MOTION_CONFIRMATIONS = 2
        const val PROFILE_COOLDOWN_MS = 30_000L
        const val DOZE_AFTER_MS = 10 * 60_000L
        const val HISTORY_INTERVAL_MS = 120_000L
        const val LIVE_HISTORY_INTERVAL_MS = 60_000L

        fun distanceMeters(a: LocationSample, b: LocationSample): Double {
            val earthRadius = 6_371_000.0
            val lat1 = Math.toRadians(a.latitude)
            val lat2 = Math.toRadians(b.latitude)
            val dLat = lat2 - lat1
            val dLng = Math.toRadians(b.longitude - a.longitude)
            val h = sin(dLat / 2) * sin(dLat / 2) +
                cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
            return 2 * earthRadius * asin(sqrt(h.coerceIn(0.0, 1.0)))
        }
    }
}
