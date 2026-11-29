package com.looks.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRateLimiterTest {
    private var now = 1_000_000L
    private val limiter = CommandRateLimiter(clock = { now })

    @Test
    fun ringAllowsOnePerMinuteAndThreePerHour() {
        assertTrue(limiter.canRing("maya"))
        limiter.markRing("maya")

        now += 30_000L
        assertFalse(limiter.canRing("maya"))
        assertTrue(limiter.ringCooldownRemaining("maya") > 0L)

        now += 31_000L
        assertTrue(limiter.canRing("maya"))
        limiter.markRing("maya")

        now += 61_000L
        assertTrue(limiter.canRing("maya"))
        limiter.markRing("maya")

        now += 61_000L
        assertFalse(limiter.canRing("maya"))

        now += 60 * 60_000L
        assertTrue(limiter.canRing("maya"))
    }

    @Test
    fun locateIsLimitedPerTargetForTenMinutes() {
        assertTrue(limiter.canLocate("maya"))
        limiter.markLocate("maya")

        now += 5 * 60_000L
        assertFalse(limiter.canLocate("maya"))
        assertTrue(limiter.locateRemaining("maya") > 0L)

        now += 6 * 60_000L
        assertTrue(limiter.canLocate("maya"))
    }

    @Test
    fun targetsHaveIndependentLimits() {
        limiter.markRing("maya")
        assertFalse(limiter.canRing("maya"))
        assertTrue(limiter.canRing("alex"))
    }
}
