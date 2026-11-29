package com.looks.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF2F6BFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE6FF),
    onPrimaryContainer = Color(0xFF00214D),
    secondary = Color(0xFF17B26A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE9F7F0),
    onSecondaryContainer = Color(0xFF00522F),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF101828),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101828),
    surfaceVariant = Color(0xFFF2F4F7),
    onSurfaceVariant = Color(0xFF475467),
    outline = Color(0xFFD0D5DD),
    outlineVariant = Color(0xFFE4E7EC),
    error = Color(0xFFF04438),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE4E1),
    onErrorContainer = Color(0xFF7A271A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8AB4FF),
    onPrimary = Color(0xFF00214D),
    primaryContainer = Color(0xFF16345F),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFF3DDC97),
    onSecondary = Color(0xFF00391F),
    secondaryContainer = Color(0xFF0E4A33),
    onSecondaryContainer = Color(0xFFB8F5D6),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1C2530),
    onSurfaceVariant = Color(0xFF9BA7B4),
    outline = Color(0xFF30363D),
    outlineVariant = Color(0xFF21262D),
    error = Color(0xFFFF7A70),
    onError = Color(0xFF3B0908),
    errorContainer = Color(0xFF5B1210),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun LooksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
