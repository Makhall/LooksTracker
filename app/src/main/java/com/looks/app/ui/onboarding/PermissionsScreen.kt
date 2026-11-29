package com.looks.app.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.location.RingPermissions
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.SectionLabel

@Composable
fun PermissionsScreen(
    state: MainUiState,
    onContinue: () -> Unit,
    onRefresh: () -> Unit,
) {
    val context = LocalContext.current
    val permissions = state.permissions

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onRefresh() }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { onRefresh() }

    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onRefresh() }

    val activityLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onRefresh() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefresh()
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            )
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            SectionLabel("Permissions")
            Spacer(Modifier.height(12.dp))
            Text(
                text = "A few permissions,\nthen you're set.",
                fontSize = 30.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Looks only uses these to share your location with your circle, show place alerts and ring your phone. Ring uses alarm audio, vibration and a lock-screen alert for up to 30 seconds. You can change these later in Settings.",
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(22.dp))
            PermissionCard(
                title = "Notifications",
                body = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    "Required while sharing so Android can show the tracking notice."
                } else {
                    "Not required on this Android version."
                },
                granted = permissions.notifications,
                actionLabel = "Allow",
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !permissions.notifications,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onRefresh()
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "Do Not Disturb access",
                body = "Optional. Lets ring alerts bypass Do Not Disturb when Android allows alarms.",
                granted = permissions.dndAccess,
                actionLabel = "Open access",
                enabled = !permissions.dndAccess,
                onAction = { RingPermissions.openDndSettings(context) },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                Spacer(Modifier.height(12.dp))
                PermissionCard(
                    title = "Full-screen alerts",
                    body = "Optional. Lets a ring wake the lock screen. Without it, Looks shows a high-priority notification.",
                    granted = permissions.fullScreenIntent,
                    actionLabel = "Open settings",
                    enabled = !permissions.fullScreenIntent,
                    onAction = { RingPermissions.openFullScreenSettings(context) },
                )
            }
            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "Location",
                body = "Needed for the live map, history and place alerts.",
                granted = permissions.fineLocation,
                actionLabel = "Allow",
                enabled = !permissions.fineLocation,
                onAction = {
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        )
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "Background location",
                body = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    "Recommended for screen-off sharing. Choose “Allow all the time” in app settings."
                } else {
                    "Included with location on this Android version."
                },
                granted = permissions.backgroundLocation,
                actionLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    "Open settings"
                } else {
                    "Allow"
                },
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    !permissions.backgroundLocation,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        openAppSettings()
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        backgroundLauncher.launch(
                            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
                        )
                    } else {
                        onRefresh()
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            PermissionCard(
                title = "Activity recognition",
                body = "Optional. Improves walking and driving detection.",
                granted = permissions.activityRecognition,
                actionLabel = "Allow",
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    !permissions.activityRecognition,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    } else {
                        onRefresh()
                    }
                },
            )

            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = { openAppSettings() },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Open app settings")
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "You can pause sharing at any time. Looks does not read messages or contacts.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(22.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = "Continue",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    body: String,
    granted: Boolean,
    actionLabel: String,
    enabled: Boolean,
    onAction: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (granted) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (granted) {
                Text(
                    text = "Granted",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                )
            } else {
                TextButton(
                    onClick = onAction,
                    enabled = enabled,
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
