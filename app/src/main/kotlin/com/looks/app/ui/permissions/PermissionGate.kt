package com.looks.app.ui.permissions

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksPermissionRow
import com.looks.app.ui.designsystem.LooksPermissionState
import com.looks.app.ui.designsystem.LooksSectionLabel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionGate(content: @Composable () -> Unit) {
  val context = LocalContext.current
  val notificationManager = remember(context) {
    context.getSystemService(NotificationManager::class.java)
  }
  var foregroundLocation by remember { mutableStateOf(hasForegroundLocation(context)) }
  var backgroundLocation by remember { mutableStateOf(hasBackgroundLocation(context)) }
  var notifications by remember { mutableStateOf(hasNotifications(context)) }
  var dnd by remember {
    mutableStateOf(notificationManager.isNotificationPolicyAccessGranted)
  }
  var fullScreen by remember {
    mutableStateOf(FullScreenAccess.isGranted(context, notificationManager))
  }

  fun refresh() {
    foregroundLocation = hasForegroundLocation(context)
    backgroundLocation = hasBackgroundLocation(context)
    notifications = hasNotifications(context)
    dnd = notificationManager.isNotificationPolicyAccessGranted
    fullScreen = FullScreenAccess.isGranted(context, notificationManager)
  }

  val launcher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    refresh()
  }
  var autoRequested by rememberSaveable { mutableStateOf(false) }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

  LaunchedEffect(Unit) {
    if (autoRequested) return@LaunchedEffect
    autoRequested = true
    val missing = buildList {
      if (!foregroundLocation) {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
      }
      if (!notifications && Build.VERSION.SDK_INT >= 33) {
        add(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
    if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
  }

  val complete = listOf(
    foregroundLocation && backgroundLocation,
    notifications,
    fullScreen,
    dnd,
  ).count { it }
  val allGranted = complete == 4

  if (allGranted) {
    content()
    return
  }

  Scaffold(
    topBar = { TopAppBar(title = { Text("Set up Looks") }) },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Box(
          modifier = Modifier
            .size(42.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            Icons.Filled.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Spacer(Modifier.size(6.dp))
        Text("Permissions required", style = MaterialTheme.typography.headlineSmall)
        Text(
          "Looks needs all four permissions before the app can open. " +
            "If you denied one, enable it in system settings.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Text(
        "$complete of 4 granted",
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      LooksSectionLabel("Permissions")
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        LooksPermissionRow(
          icon = Icons.Filled.Place,
          title = "Location",
          subtitle = "Allow all the time for live sharing",
          state = if (foregroundLocation && backgroundLocation) {
            LooksPermissionState.Granted
          } else {
            LooksPermissionState.Required
          },
          onAllow = {
            if (!foregroundLocation) {
              launcher.launch(
                arrayOf(
                  Manifest.permission.ACCESS_FINE_LOCATION,
                  Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
              )
            } else {
              openAppSettings(context)
            }
          },
        )
        if (foregroundLocation && !backgroundLocation) {
          Text(
            "In App settings: Permissions → Location → Allow all the time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 40.dp, bottom = 8.dp),
          )
        }
        LooksPermissionRow(
          icon = Icons.Filled.Notifications,
          title = "Notifications",
          subtitle = "Alerts, ring requests and service status",
          state = if (notifications) LooksPermissionState.Granted else LooksPermissionState.Required,
          onAllow = {
            if (Build.VERSION.SDK_INT >= 33) {
              launcher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
          },
        )
        LooksPermissionRow(
          icon = Icons.Filled.Warning,
          title = "Full-screen alerts",
          subtitle = "Wake the lock screen for incoming rings",
          state = if (fullScreen) LooksPermissionState.Granted else LooksPermissionState.Required,
          onAllow = { FullScreenAccess.openSettings(context) },
        )
        LooksPermissionRow(
          icon = Icons.Filled.Lock,
          title = "Do Not Disturb access",
          subtitle = "Lets ringing use the alarm stream",
          state = if (dnd) LooksPermissionState.Granted else LooksPermissionState.Required,
          onAllow = {
            context.startActivity(
              Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),
            )
          },
        )
      }

      LooksButton(
        text = "Open app settings",
        onClick = { openAppSettings(context) },
        modifier = Modifier.fillMaxWidth(),
        variant = LooksButtonVariant.Outlined,
      )

      Text(
        "The app checks permissions again whenever it is opened or resumed.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
      )
    }
  }
}

private fun hasForegroundLocation(context: android.content.Context): Boolean =
  ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.ACCESS_FINE_LOCATION,
  ) == PackageManager.PERMISSION_GRANTED ||
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

private fun hasBackgroundLocation(context: android.content.Context): Boolean =
  ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.ACCESS_BACKGROUND_LOCATION,
  ) == PackageManager.PERMISSION_GRANTED

private fun hasNotifications(context: android.content.Context): Boolean =
  Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
    context,
    Manifest.permission.POST_NOTIFICATIONS,
  ) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: android.content.Context) {
  context.startActivity(
    Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:${context.packageName}"),
    ),
  )
}
