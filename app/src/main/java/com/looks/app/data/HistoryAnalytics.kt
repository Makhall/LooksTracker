package com.looks.app.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object HistoryAnalytics {
    const val SEGMENT_GAP_MS = 15 * 60_000L
    const val STOP_DISTANCE_M = 200.0
    const val MIN_STOP_MS = 8 * 60_000L
    const val MOVING_SPEED_MPS = 1.2

    fun segments(points: List<HistoryPoint>): List<HistorySegment> {
        if (points.isEmpty()) return emptyList()
        val ordered = points.sortedBy { it.timestamp }
        val groups = mutableListOf<MutableList<HistoryPoint>>()
        var current = mutableListOf<HistoryPoint>()

        ordered.forEach { point ->
            val previous = current.lastOrNull()
            if (previous != null && point.timestamp - previous.timestamp > SEGMENT_GAP_MS) {
                groups += current
                current = mutableListOf()
            }
            current += point
        }
        if (current.isNotEmpty()) groups += current
        return groups.flatMap(::splitRuns)
    }

    private fun splitRuns(points: List<HistoryPoint>): List<HistorySegment> {
        if (points.isEmpty()) return emptyList()
        val runs = mutableListOf<Run>()
        var run = mutableListOf(points.first())
        var moving = points.size > 1 && isMoving(points[1], points[0])

        for (index in 1 until points.size) {
            val nextMoving = isMoving(points[index], points[index - 1])
            if (nextMoving != moving) {
                runs += Run(run, moving)
                run = mutableListOf()
            }
            run += points[index]
            moving = nextMoving
        }
        runs += Run(run, moving)

        return runs.map { run ->
            val start = run.points.first()
            val end = run.points.last()
            var distance = 0.0
            for (index in 1 until run.points.size) {
                distance += distanceMeters(run.points[index - 1], run.points[index])
            }
            val duration = (end.timestamp - start.timestamp).coerceAtLeast(0L)
            val kind = when {
                run.moving && run.points.size >= 2 -> HistorySegmentKind.Trip
                duration >= MIN_STOP_MS -> HistorySegmentKind.Stop
                else -> HistorySegmentKind.Point
            }
            HistorySegment(
                kind = kind,
                startTs = start.timestamp,
                endTs = end.timestamp,
                points = run.points,
                distanceMeters = distance,
                representative = start,
            )
        }
    }

    private fun isMoving(point: HistoryPoint, previous: HistoryPoint): Boolean {
        val reported = point.speedMps
        val speed = if (reported != null && reported >= 0f) {
            reported.toDouble()
        } else {
            val seconds = (point.timestamp - previous.timestamp).coerceAtLeast(0L) / 1000.0
            if (seconds <= 0.0) 0.0 else distanceMeters(previous, point) / seconds
        }
        return speed > MOVING_SPEED_MPS
    }

    fun distanceMeters(a: HistoryPoint, b: HistoryPoint): Double {
        val earthRadius = 6_371_000.0
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLat = lat2 - lat1
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1) * cos(lat2) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * earthRadius * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    private data class Run(
        val points: List<HistoryPoint>,
        val moving: Boolean,
    )
}
