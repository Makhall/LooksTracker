package com.looks.app.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CadenceControllerTest {

  private fun sample(lat: Double, lng: Double, atMs: Long, speed: Float? = null) =
    LocationSample(lat = lat, lng = lng, accuracyM = 15.0, speedMps = speed, capturedAtMs = atMs)

  @Test
  fun startsStill() {
    val controller = CadenceController()
    controller.onFix(sample(0.0, 0.0, 0L))
    val decision = controller.decide(boost = false, degraded = false)
    assertEquals(TrackingMode.STILL, decision.mode)
    assertEquals(30_000L, decision.intervalMs)
  }

  @Test
  fun twoMovingFixesSwitchToTenSeconds() {
    val controller = CadenceController()
    controller.onFix(sample(0.0, 0.0, 0L))
    controller.onFix(sample(0.0, 0.0002, 10_000L))
    controller.onFix(sample(0.0, 0.0004, 20_000L))
    val decision = controller.decide(boost = false, degraded = false)
    assertEquals(TrackingMode.MOVING, decision.mode)
    assertEquals(10_000L, decision.intervalMs)
  }

  @Test
  fun threeStillFixesReturnToThirtySeconds() {
    val controller = CadenceController()
    controller.onFix(sample(0.0, 0.0, 0L))
    controller.onFix(sample(0.0, 0.0002, 10_000L))
    controller.onFix(sample(0.0, 0.0004, 20_000L))
    controller.onFix(sample(0.0, 0.0004, 30_000L))
    controller.onFix(sample(0.0, 0.0004, 40_000L))
    controller.onFix(sample(0.0, 0.0004, 50_000L))
    val decision = controller.decide(boost = false, degraded = false)
    assertEquals(TrackingMode.STILL, decision.mode)
    assertEquals(30_000L, decision.intervalMs)
  }

  @Test
  fun boostUsesFiveSeconds() {
    val controller = CadenceController()
    controller.onFix(sample(0.0, 0.0, 0L))
    val decision = controller.decide(boost = true, degraded = false)
    assertEquals(TrackingMode.BOOST, decision.mode)
    assertEquals(5_000L, decision.intervalMs)
    assertTrue(decision.boosted)
  }

  @Test
  fun degradedForcesPowerSaveAndDisablesBoost() {
    val controller = CadenceController()
    controller.onFix(sample(0.0, 0.0, 0L))
    val decision = controller.decide(boost = true, degraded = true)
    assertEquals(TrackingMode.POWER_SAVE, decision.mode)
    assertEquals(60_000L, decision.intervalMs)
    assertTrue(decision.degraded)
    assertFalse(decision.boosted)
  }

  @Test
  fun haversineMatchesKnownDistance() {
    val meters = haversineMeters(0.0, 0.0, 0.0, 0.001)
    assertTrue("expected about 111 m, got $meters", meters in 105.0..117.0)
  }
}
