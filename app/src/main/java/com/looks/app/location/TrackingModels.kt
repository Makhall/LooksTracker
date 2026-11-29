package com.looks.app.location

enum class MotionState {
    Unknown,
    Stationary,
    Walking,
    Vehicle,
}

enum class ProfileKind {
    Starting,
    Stationary,
    Walking,
    Vehicle,
    Dozing,
    LowBattery,
    Live,
}

data class TrackingProfile(
    val kind: ProfileKind,
    val highAccuracy: Boolean,
    val intervalMs: Long,
    val minDistanceM: Float,
    val maxUpdateDelayMs: Long,
    val uploadIntervalMs: Long,
    val uploadDistanceM: Float,
)

object TrackingProfiles {
    val Starting = TrackingProfile(
        kind = ProfileKind.Starting,
        highAccuracy = true,
        intervalMs = 5_000,
        minDistanceM = 0f,
        maxUpdateDelayMs = 0,
        uploadIntervalMs = 5_000,
        uploadDistanceM = 0f,
    )

    val Vehicle = TrackingProfile(
        kind = ProfileKind.Vehicle,
        highAccuracy = true,
        intervalMs = 5_000,
        minDistanceM = 3f,
        maxUpdateDelayMs = 0,
        uploadIntervalMs = 5_000,
        uploadDistanceM = 3f,
    )

    val Walking = TrackingProfile(
        kind = ProfileKind.Walking,
        highAccuracy = true,
        intervalMs = 10_000,
        minDistanceM = 10f,
        maxUpdateDelayMs = 0,
        uploadIntervalMs = 15_000,
        uploadDistanceM = 15f,
    )

    val Stationary = TrackingProfile(
        kind = ProfileKind.Stationary,
        highAccuracy = false,
        intervalMs = 60_000,
        minDistanceM = 30f,
        maxUpdateDelayMs = 60_000,
        uploadIntervalMs = 90_000,
        uploadDistanceM = 50f,
    )

    val Dozing = TrackingProfile(
        kind = ProfileKind.Dozing,
        highAccuracy = false,
        intervalMs = 120_000,
        minDistanceM = 50f,
        maxUpdateDelayMs = 120_000,
        uploadIntervalMs = 180_000,
        uploadDistanceM = 100f,
    )

    val LowBattery = TrackingProfile(
        kind = ProfileKind.LowBattery,
        highAccuracy = false,
        intervalMs = 60_000,
        minDistanceM = 30f,
        maxUpdateDelayMs = 60_000,
        uploadIntervalMs = 120_000,
        uploadDistanceM = 50f,
    )

    val Live = TrackingProfile(
        kind = ProfileKind.Live,
        highAccuracy = true,
        intervalMs = 5_000,
        minDistanceM = 2f,
        maxUpdateDelayMs = 0,
        uploadIntervalMs = 0,
        uploadDistanceM = 0f,
    )
}

data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float?,
    val bearing: Float?,
    val timestampMs: Long,
    val provider: String,
    val isMock: Boolean,
)

data class PolicyResult(
    val profile: TrackingProfile,
    val profileChanged: Boolean,
    val shouldUpload: Boolean,
    val shouldWriteHistory: Boolean,
)

data class TrackingStatus(
    val running: Boolean = false,
    val connected: Boolean = false,
    val motion: MotionState = MotionState.Unknown,
    val profile: ProfileKind? = null,
    val lastLat: Double? = null,
    val lastLng: Double? = null,
    val lastAccuracy: Float? = null,
    val lastFixAt: Long = 0L,
    val lastUploadAt: Long = 0L,
    val uploadCount: Int = 0,
    val batteryLevel: Int? = null,
    val charging: Boolean = false,
    val network: String = "-",
    val liveMode: Boolean = false,
    val liveUntil: Long? = null,
    val liveViewerCount: Int = 0,
    val startedAt: Long = 0L,
    val error: String? = null,
)
