package com.looks.app.ui.permissions

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksPermissionRow
import com.looks.app.ui.designsystem.LooksPermissionState
import com.looks.app.ui.designsystem.LooksSectionLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
  onBack: () -> Unit,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val notificationManager = remember(context) {
    context.getSystemService(NotificationManager::class.java)
  }

  fun hasLocation(): Boolean {
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  fun hasBackgroundLocation(): Boolean = ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.ACCESS_BACKGROUND_LOCATION,
  ) == PackageManager.PERMISSION_GRANTED

  fun hasNotifications(): Boolean =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED

  var locationGranted by remember { mutableStateOf(hasLocation()) }
  var backgroundGranted by remember { mutableStateOf(hasBackgroundLocation()) }
  var notificationsGranted by remember { mutableStateOf(hasNotifications()) }
  var dndGranted by remember {
    mutableStateOf(notificationManager.isNotificationPolicyAccessGranted)
  }
  var fullScreenGranted by remember {
    mutableStateOf(FullScreenAccess.isGranted(context, notificationManager))
  }

  val notificationLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission(),
  ) {
    notificationsGranted = hasNotifications()
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    locationGranted = hasLocation()
    backgroundGranted = hasBackgroundLocation()
    notificationsGranted = hasNotifications()
    dndGranted = notificationManager.isNotificationPolicyAccessGranted
    fullScreenGranted = FullScreenAccess.isGranted(context, notificationManager)
  }

  BackHandler { onBack() }

  val complete = listOf(
    locationGranted && backgroundGranted,
    notificationsGranted,
    fullScreenGranted,
    dndGranted,
  ).count { it }
  val largeText = LocalDensity.current.fontScale >= 1.5f
  val openAppSettings = {
    context.startActivity(
      Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
      ),
    )
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text("Permissions", maxLines = 1) },
        navigationIcon = {
          TextButton(onClick = onBack) { Text("Back") }
        },
        actions = {
          if (!largeText) {
            Text(
              "$complete of 4",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(end = 16.dp),
            )
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (largeText) {
        Text(
          "$complete of 4 granted",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      LooksCard {
        Box(
          Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Spacer(Modifier.height(8.dp))
        Text("Set up Looks", style = MaterialTheme.typography.headlineMedium)
        Text(
          "These permissions keep location sharing and ringing working while the screen is off.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      LooksCard {
        Text("In a circle, sharing is always on", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(3.dp))
        Text(
          "Location, history and ringing stay on while you are a member. You can leave any time.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      LooksSectionLabel("Permissions")
      LooksCard {
        LooksPermissionRow(
          icon = Icons.Filled.Place,
          title = "Location",
          subtitle = "Allow all the time for live sharing",
          state = if (locationGranted && backgroundGranted) {
            LooksPermissionState.Granted
          } else {
            LooksPermissionState.Required
          },
          onAllow = openAppSettings,
        )
        Text(
          "In App settings: Permissions → Location → Allow all the time.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(start = 40.dp, bottom = 8.dp),
        )
        LooksPermissionRow(
          icon = Icons.Filled.Notifications,
          title = "Notifications",
          subtitle = "Alerts, SOS and ring requests",
          state = if (notificationsGranted) LooksPermissionState.Granted else LooksPermissionState.Required,
          onAllow = {
            if (Build.VERSION.SDK_INT >= 33) {
              notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          },
        )
        LooksPermissionRow(
          icon = Icons.Filled.Warning,
          title = "Full-screen alerts",
          subtitle = "Wake the lock screen for incoming rings",
          state = if (fullScreenGranted) LooksPermissionState.Granted else LooksPermissionState.Required,
          onAllow = { FullScreenAccess.openSettings(context) },
        )
        LooksPermissionRow(
          icon = Icons.Filled.Lock,
          title = "Do Not Disturb access",
          subtitle = "Lets ringing use the alarm stream",
          state = if (dndGranted) LooksPermissionState.Granted else LooksPermissionState.Required,
          onAllow = {
            context.startActivity(
              Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            )
          },
        )
      }

      Text(
        "Android controls these permissions. You can change them later in system settings.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
      )

      LooksButton(
        text = "Continue",
        onClick = onDone,
        modifier = Modifier.fillMaxWidth(),
        enabled = complete == 4,
      )
      if (complete < 4) {
        Text(
          "Complete all four steps to continue.",
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
      }
    }
  }
}

