package com.looks.app.data

data class HistoryPoint(
    val id: String,
    val uid: String,
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float?,
    val speedMps: Float?,
    val battery: Int?,
    val charging: Boolean,
    val timestamp: Long,
)

enum class HistorySegmentKind {
    Point,
    Stop,
    Trip,
}

data class HistorySegment(
    val kind: HistorySegmentKind,
    val startTs: Long,
    val endTs: Long,
    val points: List<HistoryPoint>,
    val distanceMeters: Double,
    val representative: HistoryPoint,
) {
    val durationMs: Long
        get() = (endTs - startTs).coerceAtLeast(0L)
}
