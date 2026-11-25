package com.looks.app.tracking

import kotlinx.coroutines.flow.MutableStateFlow

enum class TrackingStatusMode {
  OFF,
  LIVE,
  BOOST,
  POWER_SAVE,
  INTERRUPTED,
}

data class TrackingStatus(
  val running: Boolean,
  val mode: TrackingStatusMode,
  val detail: String,
)

object TrackingState {
  val running = MutableStateFlow(false)
  val status = MutableStateFlow(
    TrackingStatus(
      running = false,
      mode = TrackingStatusMode.OFF,
      detail = "Location sharing off",
    ),
  )
}
