package com.looks.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.looks.app.R

val InterFontFamily = FontFamily(
  Font(R.font.inter_regular, FontWeight.Normal),
  Font(R.font.inter_medium, FontWeight.Medium),
  Font(R.font.inter_semibold, FontWeight.SemiBold),
  Font(R.font.inter_bold, FontWeight.Bold),
)

private fun inter(
  size: Int,
  lineHeight: Int,
  weight: FontWeight,
  tracking: Float,
) = TextStyle(
  fontFamily = InterFontFamily,
  fontWeight = weight,
  fontSize = size.sp,
  lineHeight = lineHeight.sp,
  letterSpacing = tracking.sp,
)

val LooksTypography = Typography(
  displayLarge = inter(57, 64, FontWeight.Normal, -0.25f),
  displayMedium = inter(45, 52, FontWeight.Normal, 0f),
  displaySmall = inter(36, 44, FontWeight.Normal, 0f),
  headlineLarge = inter(32, 40, FontWeight.SemiBold, -0.2f),
  headlineMedium = inter(28, 36, FontWeight.SemiBold, -0.2f),
  headlineSmall = inter(24, 32, FontWeight.SemiBold, 0f),
  titleLarge = inter(22, 28, FontWeight.SemiBold, 0f),
  titleMedium = inter(16, 24, FontWeight.Medium, 0.15f),
  titleSmall = inter(14, 20, FontWeight.Medium, 0.1f),
  bodyLarge = inter(16, 24, FontWeight.Normal, 0.5f),
  bodyMedium = inter(14, 20, FontWeight.Normal, 0.25f),
  bodySmall = inter(12, 16, FontWeight.Normal, 0.4f),
  labelLarge = inter(14, 20, FontWeight.Medium, 0.1f),
  labelMedium = inter(12, 16, FontWeight.Medium, 0.5f),
  labelSmall = inter(11, 16, FontWeight.Medium, 0.5f),
)
