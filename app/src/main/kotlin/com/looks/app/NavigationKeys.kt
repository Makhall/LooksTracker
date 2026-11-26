package com.looks.app

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Main : NavKey

@Serializable data object Circles : NavKey

@Serializable data class LiveMap(val circleId: String, val circleName: String) : NavKey

@Serializable data class History(val circleId: String, val circleName: String) : NavKey
