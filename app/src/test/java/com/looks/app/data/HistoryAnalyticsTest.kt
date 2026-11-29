package com.looks.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryAnalyticsTest {

    @Test
    fun emptyHistoryHasNoSegments() {
        assertTrue(HistoryAnalytics.segments(emptyList()).isEmpty())
    }

    @Test
    fun gapSplitsSegments() {
        val points = listOf(
            point(ts = 0L, lat = 53.3600),
            point(ts = 60_000L, lat = 53.3601),
            point(ts = 60 * 60_000L, lat = 53.3610),
        )

        val segments = HistoryAnalytics.segments(points)

        assertEquals(2, segments.size)
        assertEquals(2, segments[0].points.size)
        assertEquals(1, segments[1].points.size)
    }

    @Test
    fun mostlyStationaryGroupBecomesStop() {
        val points = (0..5).map { index ->
            point(
                ts = index * 2 * 60_000L,
                lat = 53.3600 + index * 0.000001,
            )
        }

        val segment = HistoryAnalytics.segments(points).single()

        assertEquals(HistorySegmentKind.Stop, segment.kind)
        assertTrue(segment.distanceMeters < HistoryAnalytics.STOP_DISTANCE_M)
    }

    @Test
    fun movingGroupBecomesTrip() {
        val points = (0..5).map { index ->
            point(
                ts = index * 2 * 60_000L,
                lat = 53.3600 + index * 0.001,
                speed = 4f,
            )
        }

        val segment = HistoryAnalytics.segments(points).single()

        assertEquals(HistorySegmentKind.Trip, segment.kind)
        assertTrue(segment.distanceMeters > 500)
    }

    @Test
    fun stopTripStopProducesThreeSegments() {
        val points = buildList {
            repeat(6) { index ->
                add(point(ts = index * 2 * 60_000L, lat = 53.3600))
            }
            repeat(6) { index ->
                add(
                    point(
                        ts = (6 + index) * 2 * 60_000L,
                        lat = 53.3600 + (index + 1) * 0.001,
                        speed = 4f,
                    ),
                )
            }
            repeat(6) { index ->
                add(
                    point(
                        ts = (12 + index) * 2 * 60_000L,
                        lat = 53.3660,
                    ),
                )
            }
        }

        val segments = HistoryAnalytics.segments(points)

        assertEquals(3, segments.size)
        assertEquals(HistorySegmentKind.Stop, segments[0].kind)
        assertEquals(HistorySegmentKind.Trip, segments[1].kind)
        assertEquals(HistorySegmentKind.Stop, segments[2].kind)
    }

    private fun point(
        ts: Long,
        lat: Double,
        lng: Double = -6.2600,
        speed: Float = 0f,
    ) = HistoryPoint(
        id = "$ts",
        uid = "u1",
        lat = lat,
        lng = lng,
        accuracyMeters = 5f,
        speedMps = speed,
        battery = 80,
        charging = false,
        timestamp = ts,
    )
}
