package com.looks.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class LooksThemeMode { System, Dark, Light, Dynamic }

private val LooksDarkColorScheme = darkColorScheme(
  primary = BrandPrimaryDark,
  onPrimary = BrandOnPrimaryDark,
  primaryContainer = BrandPrimaryContainerDark,
  onPrimaryContainer = BrandOnPrimaryContainerDark,
  inversePrimary = BrandInversePrimaryDark,
  secondary = BrandSecondaryDark,
  onSecondary = BrandOnSecondaryDark,
  secondaryContainer = BrandSecondaryContainerDark,
  onSecondaryContainer = BrandOnSecondaryContainerDark,
  tertiary = BrandTertiaryDark,
  onTertiary = BrandOnTertiaryDark,
  tertiaryContainer = BrandTertiaryContainerDark,
  onTertiaryContainer = BrandOnTertiaryContainerDark,
  background = BrandBackgroundDark,
  onBackground = BrandOnBackgroundDark,
  surface = BrandSurfaceDark,
  onSurface = BrandOnSurfaceDark,
  surfaceVariant = BrandSurfaceVariantDark,
  onSurfaceVariant = BrandOnSurfaceVariantDark,
  surfaceTint = BrandPrimaryDark,
  inverseSurface = BrandInverseSurfaceDark,
  inverseOnSurface = BrandInverseOnSurfaceDark,
  error = BrandErrorDark,
  onError = BrandOnErrorDark,
  errorContainer = BrandErrorContainerDark,
  onErrorContainer = BrandOnErrorContainerDark,
  outline = BrandOutlineDark,
  outlineVariant = BrandOutlineVariantDark,
  scrim = BrandScrim,
  surfaceBright = BrandSurfaceBrightDark,
  surfaceDim = BrandSurfaceDimDark,
  surfaceContainer = BrandSurfaceContainerDark,
  surfaceContainerHigh = BrandSurfaceContainerHighDark,
  surfaceContainerHighest = BrandSurfaceContainerHighestDark,
  surfaceContainerLow = BrandSurfaceContainerLowDark,
  surfaceContainerLowest = BrandSurfaceContainerLowestDark,
)

private val LooksLightColorScheme = lightColorScheme(
  primary = BrandPrimaryLight,
  onPrimary = BrandOnPrimaryLight,
  primaryContainer = BrandPrimaryContainerLight,
  onPrimaryContainer = BrandOnPrimaryContainerLight,
  inversePrimary = BrandInversePrimaryLight,
  secondary = BrandSecondaryLight,
  onSecondary = BrandOnSecondaryLight,
  secondaryContainer = BrandSecondaryContainerLight,
  onSecondaryContainer = BrandOnSecondaryContainerLight,
  tertiary = BrandTertiaryLight,
  onTertiary = BrandOnTertiaryLight,
  tertiaryContainer = BrandTertiaryContainerLight,
  onTertiaryContainer = BrandOnTertiaryContainerLight,
  background = BrandBackgroundLight,
  onBackground = BrandOnBackgroundLight,
  surface = BrandSurfaceLight,
  onSurface = BrandOnSurfaceLight,
  surfaceVariant = BrandSurfaceVariantLight,
  onSurfaceVariant = BrandOnSurfaceVariantLight,
  surfaceTint = BrandPrimaryLight,
  inverseSurface = BrandInverseSurfaceLight,
  inverseOnSurface = BrandInverseOnSurfaceLight,
  error = BrandErrorLight,
  onError = BrandOnErrorLight,
  errorContainer = BrandErrorContainerLight,
  onErrorContainer = BrandOnErrorContainerLight,
  outline = BrandOutlineLight,
  outlineVariant = BrandOutlineVariantLight,
  scrim = BrandScrim,
  surfaceBright = BrandSurfaceBrightLight,
  surfaceDim = BrandSurfaceDimLight,
  surfaceContainer = BrandSurfaceContainerLight,
  surfaceContainerHigh = BrandSurfaceContainerHighLight,
  surfaceContainerHighest = BrandSurfaceContainerHighestLight,
  surfaceContainerLow = BrandSurfaceContainerLowLight,
  surfaceContainerLowest = BrandSurfaceContainerLowestLight,
)

@Composable
fun LooksTheme(
  mode: LooksThemeMode = LooksThemeMode.System,
  content: @Composable () -> Unit,
) {
  val systemDark = isSystemInDarkTheme()
  val dark = when (mode) {
    LooksThemeMode.Dark -> true
    LooksThemeMode.Light -> false
    LooksThemeMode.System, LooksThemeMode.Dynamic -> systemDark
  }

  val colorScheme = when {
    mode == LooksThemeMode.Dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    dark -> LooksDarkColorScheme
    else -> LooksLightColorScheme
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !dark
      controller.isAppearanceLightNavigationBars = !dark
    }
  }

  CompositionLocalProvider(
    LocalLooksExtendedColors provides if (dark) DarkExtendedColors else LightExtendedColors,
  ) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = LooksTypography,
      shapes = LooksShapes,
      content = content,
    )
  }
}
