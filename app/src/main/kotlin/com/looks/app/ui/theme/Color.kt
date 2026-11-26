package com.looks.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Brand palette from docs/DESIGN_SPEC.md. M3 roles are assembled in Theme.kt.

val BrandPrimaryDark = Color(0xFFA8C7FA)
val BrandOnPrimaryDark = Color(0xFF00315B)
val BrandPrimaryContainerDark = Color(0xFF0E4A8A)
val BrandOnPrimaryContainerDark = Color(0xFFD6E3FF)
val BrandSecondaryDark = Color(0xFFBFC6DC)
val BrandOnSecondaryDark = Color(0xFF293042)
val BrandSecondaryContainerDark = Color(0xFF3F4759)
val BrandOnSecondaryContainerDark = Color(0xFFDCE2F9)
val BrandTertiaryDark = Color(0xFFD0BCFF)
val BrandOnTertiaryDark = Color(0xFF3C0091)
val BrandTertiaryContainerDark = Color(0xFF4F378B)
val BrandOnTertiaryContainerDark = Color(0xFFEADDFF)
val BrandBackgroundDark = Color(0xFF0B0F14)
val BrandOnBackgroundDark = Color(0xFFE6EAF0)
val BrandSurfaceDark = Color(0xFF0F141A)
val BrandOnSurfaceDark = Color(0xFFE6EAF0)
val BrandSurfaceVariantDark = Color(0xFF2A313B)
val BrandOnSurfaceVariantDark = Color(0xFFAEB6C4)
val BrandSurfaceContainerLowestDark = Color(0xFF080B0F)
val BrandSurfaceContainerLowDark = Color(0xFF121820)
val BrandSurfaceContainerDark = Color(0xFF161D26)
val BrandSurfaceContainerHighDark = Color(0xFF1C2530)
val BrandSurfaceContainerHighestDark = Color(0xFF222C38)
val BrandOutlineDark = Color(0xFF6E7887)
val BrandOutlineVariantDark = Color(0xFF3A4350)
val BrandErrorDark = Color(0xFFFFB4AB)
val BrandOnErrorDark = Color(0xFF690005)
val BrandErrorContainerDark = Color(0xFF93000A)
val BrandOnErrorContainerDark = Color(0xFFFFDAD6)
val BrandInverseSurfaceDark = Color(0xFFE6EAF0)
val BrandInverseOnSurfaceDark = Color(0xFF2D3133)
val BrandInversePrimaryDark = Color(0xFF0B57D0)
val BrandSurfaceDimDark = Color(0xFF0B0F14)
val BrandSurfaceBrightDark = Color(0xFF222C38)
val BrandScrim = Color(0xFF000000)

val BrandPrimaryLight = Color(0xFF0B57D0)
val BrandOnPrimaryLight = Color(0xFFFFFFFF)
val BrandPrimaryContainerLight = Color(0xFFD6E3FF)
val BrandOnPrimaryContainerLight = Color(0xFF001B3F)
val BrandSecondaryLight = Color(0xFF565E71)
val BrandOnSecondaryLight = Color(0xFFFFFFFF)
val BrandSecondaryContainerLight = Color(0xFFDAE2F9)
val BrandOnSecondaryContainerLight = Color(0xFF131C2B)
val BrandTertiaryLight = Color(0xFF6B5778)
val BrandOnTertiaryLight = Color(0xFFFFFFFF)
val BrandTertiaryContainerLight = Color(0xFFF2DAFF)
val BrandOnTertiaryContainerLight = Color(0xFF251431)
val BrandBackgroundLight = Color(0xFFF8F9FC)
val BrandOnBackgroundLight = Color(0xFF171C22)
val BrandSurfaceLight = Color(0xFFFFFFFF)
val BrandOnSurfaceLight = Color(0xFF171C22)
val BrandSurfaceVariantLight = Color(0xFFE1E2EC)
val BrandOnSurfaceVariantLight = Color(0xFF414853)
val BrandSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val BrandSurfaceContainerLowLight = Color(0xFFF7F8FB)
val BrandSurfaceContainerLight = Color(0xFFF0F3F8)
val BrandSurfaceContainerHighLight = Color(0xFFE9EDF4)
val BrandSurfaceContainerHighestLight = Color(0xFFDDE2EA)
val BrandOutlineLight = Color(0xFF717784)
val BrandOutlineVariantLight = Color(0xFFDDE2EA)
val BrandErrorLight = Color(0xFFBA1A1A)
val BrandOnErrorLight = Color(0xFFFFFFFF)
val BrandErrorContainerLight = Color(0xFFFFDAD6)
val BrandOnErrorContainerLight = Color(0xFF410002)
val BrandInverseSurfaceLight = Color(0xFF2D3133)
val BrandInverseOnSurfaceLight = Color(0xFFF0F1F3)
val BrandInversePrimaryLight = Color(0xFFA8C7FA)
val BrandSurfaceDimLight = Color(0xFFDDE2EA)
val BrandSurfaceBrightLight = Color(0xFFFFFFFF)

@Immutable
data class LooksExtendedColors(
  val success: Color,
  val onSuccess: Color,
  val successContainer: Color,
  val onSuccessContainer: Color,
  val warning: Color,
  val onWarning: Color,
  val warningContainer: Color,
  val onWarningContainer: Color,
  val peer: Color,
  val peerContainer: Color,
  val onPeerContainer: Color,
  val place: Color,
  val placeContainer: Color,
  val onPlaceContainer: Color,
  val sos: Color,
  val sosContainer: Color,
  val onSosContainer: Color,
)

val DarkExtendedColors = LooksExtendedColors(
  success = Color(0xFF7ED957),
  onSuccess = Color(0xFF06301A),
  successContainer = Color(0xFF1A3A1E),
  onSuccessContainer = Color(0xFFB8F0A6),
  warning = Color(0xFFF9A825),
  onWarning = Color(0xFF3D2A00),
  warningContainer = Color(0xFF3D2A00),
  onWarningContainer = Color(0xFFFFE0A3),
  peer = Color(0xFF7ED957),
  peerContainer = Color(0xFF1A3A1E),
  onPeerContainer = Color(0xFFB8F0A6),
  place = Color(0xFFF9A825),
  placeContainer = Color(0xFF3D2A00),
  onPlaceContainer = Color(0xFFFFE0A3),
  sos = Color(0xFFFFB4AB),
  sosContainer = Color(0xFF93000A),
  onSosContainer = Color(0xFFFFDAD6),
)

val LightExtendedColors = LooksExtendedColors(
  success = Color(0xFF2E7D32),
  onSuccess = Color(0xFFFFFFFF),
  successContainer = Color(0xFFE3F4DC),
  onSuccessContainer = Color(0xFF1B5E20),
  warning = Color(0xFF8A5A00),
  onWarning = Color(0xFFFFFFFF),
  warningContainer = Color(0xFFFFF1D6),
  onWarningContainer = Color(0xFF6A4B00),
  peer = Color(0xFF2E7D32),
  peerContainer = Color(0xFFE3F4DC),
  onPeerContainer = Color(0xFF1B5E20),
  place = Color(0xFF8A5A00),
  placeContainer = Color(0xFFFFF1D6),
  onPlaceContainer = Color(0xFF6A4B00),
  sos = Color(0xFFBA1A1A),
  sosContainer = Color(0xFFFFDAD6),
  onSosContainer = Color(0xFF410002),
)

val LocalLooksExtendedColors = staticCompositionLocalOf { DarkExtendedColors }
