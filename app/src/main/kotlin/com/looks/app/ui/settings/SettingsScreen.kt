package com.looks.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.looks.app.auth.AuthUiState
import com.looks.app.auth.AuthUser
import com.looks.app.feature.auth.rememberGoogleIdTokenLauncher
import com.looks.app.ui.designsystem.LooksAvatar
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.designsystem.LooksStatusPill
import com.looks.app.ui.designsystem.LooksStatusRow
import com.looks.app.ui.designsystem.LooksStatusTone
import com.looks.app.ui.theme.LooksThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  user: AuthUser,
  state: AuthUiState,
  themeMode: LooksThemeMode,
  ringOptIn: Boolean,
  onThemeModeChange: (LooksThemeMode) -> Unit,
  onRingOptInChange: (Boolean) -> Unit,
  onSignOut: () -> Unit,
  onGoogleToken: (String) -> Unit,
  onGoogleError: (String) -> Unit,
  onResendVerification: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val launchGoogle = rememberGoogleIdTokenLauncher(
    onToken = onGoogleToken,
    onError = onGoogleError,
  )

  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = { TopAppBar(title = { Text("Settings") }) },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      LooksCard {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          LooksAvatar(
            initials = user.label.take(1).uppercase(),
            size = 52.dp,
          )
          Column(Modifier.weight(1f)) {
            Text(user.label, style = MaterialTheme.typography.titleLarge)
            Text(
              user.email ?: "No email on this account",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          LooksStatusPill(
            text = if (user.isEmailVerified) "Verified" else "Unverified",
            tone = if (user.isEmailVerified) LooksStatusTone.Positive else LooksStatusTone.Warning,
          )
        }
      }

      val message = state.message
      if (message != null) {
        Text(
          message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
      val error = state.error
      if (error != null) {
        Text(
          error,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      if (!user.isGoogleLinked) {
        LooksButton(
          text = "Link Google account",
          onClick = launchGoogle,
          modifier = Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Outlined,
          enabled = !state.loading,
          loading = state.loading,
        )
      }
      if (user.isPasswordLinked && !user.isEmailVerified) {
        LooksButton(
          text = "Resend verification email",
          onClick = onResendVerification,
          modifier = Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Text,
          enabled = !state.loading,
        )
      }

      LooksSectionLabel("Appearance")
      LooksCard {
        Text("Theme", style = MaterialTheme.typography.titleSmall)
        Text(
          "System follows your device. Dynamic uses your wallpaper colors.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        ThemeModeSelector(
          selected = themeMode,
          onSelected = onThemeModeChange,
        )
      }

      LooksSectionLabel("Ringing")
      LooksCard {
        LooksStatusRow(
          title = "Allow family to ring my phone",
          subtitle = "Up to 20 seconds; you can stop it anytime.",
        ) {
          Switch(
            checked = ringOptIn,
            onCheckedChange = onRingOptInChange,
            enabled = !state.loading,
          )
        }
      }

      Spacer(Modifier.height(4.dp))
      TextButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          "Sign out",
          color = MaterialTheme.colorScheme.error,
          fontWeight = FontWeight.Medium,
        )
      }
    }
  }
}

private val LooksThemeMode.label: String
  get() = when (this) {
    LooksThemeMode.System -> "System"
    LooksThemeMode.Dark -> "Dark"
    LooksThemeMode.Light -> "Light"
    LooksThemeMode.Dynamic -> "Dynamic"
  }

@Composable
private fun ThemeModeSelector(
  selected: LooksThemeMode,
  onSelected: (LooksThemeMode) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
      )
      .padding(4.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    LooksThemeMode.entries.forEach { mode ->
      val active = mode == selected
      Surface(
        onClick = { onSelected(mode) },
        modifier = Modifier
          .weight(1f)
          .height(36.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (active) {
          MaterialTheme.colorScheme.primaryContainer
        } else {
          Color.Transparent
        },
        contentColor = if (active) {
          MaterialTheme.colorScheme.onPrimaryContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            mode.label,
            style = MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.SemiBold,
            ),
          )
        }
      }
    }
  }
}
