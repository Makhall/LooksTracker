package com.looks.app.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptivePolicyTest {

    @Test
    fun firstFixUploadsImmediately() {
        val policy = AdaptivePolicy()
        val first = sample(ts = 1_000L, speed = 0f)

        val result = policy.onFix(first, now = 1_000L)

        assertEquals(MotionState.Stationary, policy.motion)
        assertEquals(ProfileKind.Stationary, result.profile.kind)
        assertTrue(result.shouldUpload)
    }

    @Test
    fun stationaryFixesUploadOnIntervalOrMovement() {
        val policy = AdaptivePolicy()
        val first = sample(ts = 1_000L, speed = 0f)
        policy.onFix(first, now = 1_000L)
        policy.markUploaded(first, now = 1_000L)

        val sameAtSixtySeconds = policy.onFix(
            sample(ts = 61_000L, speed = 0f),
            now = 61_000L,
        )
        assertFalse(sameAtSixtySeconds.shouldUpload)

        val sameAtNinetySeconds = policy.onFix(
            sample(ts = 91_000L, speed = 0f),
            now = 91_000L,
        )
        assertTrue(sameAtNinetySeconds.shouldUpload)
        policy.markUploaded(sample(ts = 91_000L, speed = 0f), now = 91_000L)

        val moved = policy.onFix(
            sample(lat = 53.3610, ts = 95_000L, speed = 0f),
            now = 95_000L,
        )
        assertTrue(moved.shouldUpload)
    }

    @Test
    fun motionChangeNeedsTwoReadingsAndCooldown() {
        val policy = AdaptivePolicy()
        policy.onFix(sample(ts = 0L, speed = 10f), now = 0L)
        assertEquals(MotionState.Vehicle, policy.motion)

        policy.onFix(sample(ts = 5_000L, speed = 2f), now = 5_000L)
        policy.onFix(sample(ts = 10_000L, speed = 2f), now = 10_000L)
        assertEquals(MotionState.Vehicle, policy.motion)

        policy.onFix(sample(ts = 35_000L, speed = 2f), now = 35_000L)
        assertEquals(MotionState.Walking, policy.motion)
    }

    @Test
    fun lowBatteryProfileRestoresWhenCharging() {
        val policy = AdaptivePolicy()
        policy.onFix(sample(ts = 1_000L, speed = 0f), now = 1_000L)

        assertTrue(policy.updateBattery(level = 10, charging = false, now = 2_000L))
        assertEquals(ProfileKind.LowBattery, policy.profile.kind)

        assertTrue(policy.updateBattery(level = 80, charging = false, now = 3_000L))
        assertEquals(ProfileKind.Stationary, policy.profile.kind)

        assertFalse(policy.updateBattery(level = 10, charging = true, now = 4_000L))
        assertEquals(ProfileKind.Stationary, policy.profile.kind)
    }

    @Test
    fun liveModeUploadsEveryFixAndExpires() {
        val policy = AdaptivePolicy()
        val first = sample(ts = 1_000L, speed = 0f)
        policy.onFix(first, now = 1_000L)
        policy.markUploaded(first, now = 1_000L)

        assertTrue(policy.setLiveUntil(untilMs = 31_000L, now = 1_000L))
        assertEquals(ProfileKind.Live, policy.profile.kind)

        val liveFix = policy.onFix(sample(ts = 6_000L, speed = 0f), now = 6_000L)
        assertTrue(liveFix.shouldUpload)

        val expired = policy.onFix(sample(ts = 32_000L, speed = 0f), now = 32_000L)
        assertEquals(ProfileKind.Stationary, expired.profile.kind)
    }

    @Test
    fun longStationaryBecomesDozing() {
        val policy = AdaptivePolicy()
        policy.onFix(sample(ts = 1_000L, speed = 0f), now = 1_000L)

        val result = policy.onFix(
            sample(ts = 601_001L, speed = 0f),
            now = 601_001L,
        )

        assertEquals(ProfileKind.Dozing, result.profile.kind)
    }

    @Test
    fun historySamplingIsTwoMinutesAndOneMinuteInLiveMode() {
        val policy = AdaptivePolicy()
        val first = sample(ts = 1_000L, speed = 0f)
        assertTrue(policy.onFix(first, now = 1_000L).shouldWriteHistory)
        policy.markHistoryWritten(now = 1_000L)

        assertFalse(policy.onFix(sample(ts = 61_000L), now = 61_000L).shouldWriteHistory)
        assertTrue(policy.onFix(sample(ts = 121_000L), now = 121_000L).shouldWriteHistory)
        policy.markHistoryWritten(now = 121_000L)

        policy.setLiveUntil(untilMs = 200_000L, now = 121_000L)
        assertTrue(policy.onFix(sample(ts = 181_000L), now = 181_000L).shouldWriteHistory)
    }

    @Test
    fun haversineDistanceIsMeterScale() {
        val distance = AdaptivePolicy.distanceMeters(
            sample(lat = 53.3600),
            sample(lat = 53.3610),
        )

        assertTrue(distance in 105.0..118.0)
    }

    private fun sample(
        lat: Double = 53.3600,
        lng: Double = -6.2600,
        ts: Long = 0L,
        speed: Float? = 0f,
    ) = LocationSample(
        latitude = lat,
        longitude = lng,
        accuracyMeters = 5f,
        speedMps = speed,
        bearing = 0f,
        timestampMs = ts,
        provider = "gps",
        isMock = false,
    )
}
