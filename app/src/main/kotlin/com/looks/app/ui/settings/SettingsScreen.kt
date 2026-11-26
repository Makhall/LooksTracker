package com.looks.app.ui.settings

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.auth.AuthUiState
import com.looks.app.auth.AuthUser
import com.looks.app.feature.auth.rememberGoogleIdTokenLauncher
import com.looks.app.ui.permissions.FullScreenAccess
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
  onThemeModeChange: (LooksThemeMode) -> Unit,
  onOpenPermissions: () -> Unit,
  onSignOut: () -> Unit,
  onGoogleToken: (String) -> Unit,
  onGoogleError: (String) -> Unit,
  onResendVerification: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val notificationManager = remember(context) {
    context.getSystemService(NotificationManager::class.java)
  }
  var dndGranted by remember {
    mutableStateOf(notificationManager.isNotificationPolicyAccessGranted)
  }
  var fullScreenGranted by remember {
    mutableStateOf(FullScreenAccess.isGranted(context, notificationManager))
  }
  var locationGranted by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED,
    )
  }
  var backgroundLocationGranted by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED,
    )
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    dndGranted = notificationManager.isNotificationPolicyAccessGranted
    fullScreenGranted = FullScreenAccess.isGranted(context, notificationManager)
    locationGranted = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED ||
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
    backgroundLocationGranted = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_BACKGROUND_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
  }
  val locationAllTheTime = locationGranted && backgroundLocationGranted
  val launchGoogle = rememberGoogleIdTokenLauncher(
    onToken = onGoogleToken,
    onError = onGoogleError,
  )
  val largeText = LocalDensity.current.fontScale >= 1.5f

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
        if (largeText) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
            LooksStatusPill(
              text = if (user.isEmailVerified) "Verified" else "Unverified",
              tone = if (user.isEmailVerified) LooksStatusTone.Positive else LooksStatusTone.Warning,
            )
          }
        } else {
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

      LooksSectionLabel("Permissions")
      LooksCard {
        LooksStatusRow(
          title = "Location access",
          subtitle = "Allow all the time so live sharing keeps working.",
        ) {
          LooksStatusPill(
            text = if (locationAllTheTime) "All the time" else "Action needed",
            tone = if (locationAllTheTime) {
              LooksStatusTone.Positive
            } else {
              LooksStatusTone.Warning
            },
          )
        }
        if (!locationAllTheTime) {
          Spacer(Modifier.height(8.dp))
          LooksButton(
            text = "Open app settings",
            onClick = {
              context.startActivity(
                Intent(
                  Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                  Uri.parse("package:${context.packageName}"),
                ),
              )
            },
            modifier = Modifier.fillMaxWidth(),
            variant = LooksButtonVariant.Outlined,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            "Choose Permissions → Location → Allow all the time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.height(8.dp))
        LooksButton(
          text = "Review all permissions",
          onClick = onOpenPermissions,
          modifier = Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Outlined,
        )
      }

      LooksSectionLabel("Ringing")
      LooksCard {
        LooksStatusRow(
          title = "Ringing",
          subtitle = "Family can ring your phone for up to 20 seconds.",
        ) {
          LooksStatusPill(
            text = if (dndGranted) "DND access on" else "DND access needed",
            tone = if (dndGranted) LooksStatusTone.Positive else LooksStatusTone.Warning,
          )
        }
        Spacer(Modifier.height(4.dp))
        LooksStatusRow(
          title = "Full-screen alerts",
          subtitle = "Wakes the lock screen for incoming rings.",
        ) {
          LooksStatusPill(
            text = if (fullScreenGranted) "Allowed" else "Action needed",
            tone = if (fullScreenGranted) LooksStatusTone.Positive else LooksStatusTone.Warning,
          )
        }
        if (!fullScreenGranted) {
          Spacer(Modifier.height(8.dp))
          LooksButton(
            text = "Allow full-screen alerts",
            onClick = { FullScreenAccess.openSettings(context) },
            modifier = Modifier.fillMaxWidth(),
            variant = LooksButtonVariant.Outlined,
          )
        }
        if (!dndGranted) {
          Spacer(Modifier.height(8.dp))
          LooksButton(
            text = "Grant Do Not Disturb access",
            onClick = {
              context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
              )
            },
            modifier = Modifier.fillMaxWidth(),
            variant = LooksButtonVariant.Outlined,
          )
        }
        Spacer(Modifier.height(6.dp))
        Text(
          "Best effort: alarm volume zero, blocked alarms, or revoked access can still silence the ring.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
  val largeText = LocalDensity.current.fontScale >= 1.5f
  if (largeText) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          shape = RoundedCornerShape(14.dp),
        )
        .padding(4.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      LooksThemeMode.entries.forEach { mode ->
        ThemeModeButton(
          mode = mode,
          active = mode == selected,
          onClick = { onSelected(mode) },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  } else {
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
        ThemeModeButton(
          mode = mode,
          active = mode == selected,
          onClick = { onSelected(mode) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun ThemeModeButton(
  mode: LooksThemeMode,
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.heightIn(min = 40.dp),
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
    Box(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        mode.label,
        style = MaterialTheme.typography.labelMedium.copy(
          fontWeight = FontWeight.SemiBold,
        ),
      )
    }
  }
}
