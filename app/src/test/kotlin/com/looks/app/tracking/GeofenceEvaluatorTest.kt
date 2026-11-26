package com.looks.app.tracking

import com.looks.app.data.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeofenceEvaluatorTest {

  private fun place(
    radiusM: Double = 200.0,
    alertOnEnter: Boolean = true,
    alertOnExit: Boolean = true,
    dwellSeconds: Int = 0,
  ) = Place(
    id = "p1",
    circleId = "c1",
    name = "Home",
    lat = 0.0,
    lng = 0.0,
    radiusM = radiusM,
    alertOnEnter = alertOnEnter,
    alertOnExit = alertOnExit,
    dwellSeconds = dwellSeconds,
  )

  private fun sample(lat: Double, lng: Double, atMs: Long) =
    LocationSample(lat, lng, 10.0, speedMps = null, capturedAtMs = atMs)

  private val inside = sample(0.0, 0.0, 1_000)
  private val outside = sample(0.0, 0.003, 100_000)

  @Test
  fun twoInsideFixesEmitEnter() {
    val evaluator = GeofenceEvaluator()
    val places = listOf(place())

    assertTrue(evaluator.onFix(places, inside).isEmpty())
    val transitions = evaluator.onFix(places, sample(0.0, 0.0, 11_000))
    assertEquals(1, transitions.size)
    assertEquals("enter", transitions[0].type)
  }

  @Test
  fun dwellDelaysEnter() {
    val evaluator = GeofenceEvaluator()
    val places = listOf(place(dwellSeconds = 60))

    assertTrue(evaluator.onFix(places, inside).isEmpty())
    assertTrue(evaluator.onFix(places, sample(0.0, 0.0, 21_000)).isEmpty())
    val transitions = evaluator.onFix(places, sample(0.0, 0.0, 71_000))
    assertEquals(1, transitions.size)
    assertEquals("enter", transitions[0].type)
  }

  @Test
  fun twoOutsideFixesEmitExit() {
    val evaluator = GeofenceEvaluator()
    val places = listOf(place())

    evaluator.onFix(places, inside)
    evaluator.onFix(places, sample(0.0, 0.0, 11_000))
    assertTrue(evaluator.onFix(places, outside).isEmpty())
    val transitions = evaluator.onFix(places, sample(0.0, 0.0031, 321_000))
    assertEquals(1, transitions.size)
    assertEquals("exit", transitions[0].type)
  }

  @Test
  fun hysteresisBandDoesNotToggle() {
    val evaluator = GeofenceEvaluator()
    val places = listOf(place(radiusM = 200.0))

    evaluator.onFix(places, inside)
    evaluator.onFix(places, sample(0.0, 0.0, 11_000))

    // ~200 m: inside the radius but inside the hysteresis band.
    val band = sample(0.0, 0.0018, 100_000)
    assertTrue(evaluator.onFix(places, band).isEmpty())
    assertTrue(evaluator.onFix(places, band.copy(capturedAtMs = 110_000)).isEmpty())

    val transitions = evaluator.onFix(places, sample(0.0, 0.003, 120_000))
    assertTrue(transitions.isEmpty())
  }

  @Test
  fun cooldownSuppressesRepeatedTransitions() {
    val evaluator = GeofenceEvaluator(cooldownMs = 300_000)
    val places = listOf(place())

    evaluator.onFix(places, inside)
    evaluator.onFix(places, sample(0.0, 0.0, 11_000))

    assertTrue(evaluator.onFix(places, outside).isEmpty())
    assertTrue(evaluator.onFix(places, sample(0.0, 0.003, 111_000)).isEmpty())

    assertTrue(evaluator.onFix(places, sample(0.0, 0.003, 310_000)).isEmpty())
    val transitions = evaluator.onFix(places, sample(0.0, 0.003, 321_000))
    assertEquals(1, transitions.size)
    assertEquals("exit", transitions[0].type)
  }

  @Test
  fun alertFlagsAreRespected() {
    val evaluator = GeofenceEvaluator()
    val places = listOf(place(alertOnEnter = false, alertOnExit = false))

    evaluator.onFix(places, inside)
    assertTrue(evaluator.onFix(places, sample(0.0, 0.0, 11_000)).isEmpty())
  }
}
