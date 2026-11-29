package com.looks.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.BuildConfig
import com.looks.app.location.RingCoordinator
import com.looks.app.location.RingPermissions
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import com.looks.app.ui.components.PermissionSummaryRow
import com.looks.app.ui.components.SectionLabel
import com.looks.app.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    state: MainUiState,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onRetentionChange: (Int) -> Unit,
) {
    val context = LocalContext.current
    val profile = state.profile
    val powerManager = context.getSystemService(PowerManager::class.java)
    val batteryUnrestricted = powerManager
        ?.isIgnoringBatteryOptimizations(context.packageName) == true

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        onRefreshPermissions()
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
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Text("‹  Back", fontSize = 14.sp)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Settings",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(20.dp))
            SectionLabel("Appearance")
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onThemeChange(mode) },
                        label = {
                            Text(
                                text = when (mode) {
                                    ThemeMode.System -> "System"
                                    ThemeMode.Light -> "Light"
                                    ThemeMode.Dark -> "Dark"
                                }
                            )
                        },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Device identity")
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarBadge(
                            emoji = profile?.avatarEmoji ?: "🦊",
                            colorHex = profile?.avatarColor ?: "#F79009",
                            size = 48.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = profile?.displayName ?: "Anonymous",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Anonymous only · no email or password",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Identity ${state.uid?.take(8)?.plus("…") ?: "pending"}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "A reinstall creates a new identity. The circle owner must remove the old member and send a new PIN.",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Permissions")
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    PermissionSummaryRow(
                        label = "Location",
                        granted = state.permissions.fineLocation,
                    )
                    PermissionSummaryRow(
                        label = "Background location",
                        granted = state.permissions.backgroundLocation,
                    )
                    PermissionSummaryRow(
                        label = "Notifications",
                        granted = state.permissions.notifications,
                    )
                    PermissionSummaryRow(
                        label = "Activity recognition",
                        granted = state.permissions.activityRecognition,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                )
                            )
                        },
                    ) {
                        Text("Open Android app settings")
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Ring alerts")
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    PermissionSummaryRow(
                        label = "Do Not Disturb access",
                        granted = state.permissions.dndAccess,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        PermissionSummaryRow(
                            label = "Full-screen alerts",
                            granted = state.permissions.fullScreenIntent,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Ring uses alarm audio, vibration and a full-screen lock-screen " +
                            "alert for up to 30 seconds. Android may still block audio in total " +
                            "silence or when alarm volume is zero.",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!state.permissions.dndAccess) {
                        TextButton(
                            onClick = { RingPermissions.openDndSettings(context) },
                        ) {
                            Text("Open Do Not Disturb access")
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                        !state.permissions.fullScreenIntent
                    ) {
                        TextButton(
                            onClick = { RingPermissions.openFullScreenSettings(context) },
                        ) {
                            Text("Open full-screen alert settings")
                        }
                    }
                    TextButton(
                        onClick = { RingCoordinator.testRing(context) },
                    ) {
                        Text("Test ring")
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("Background reliability")
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    AboutRow(
                        "Live sharing",
                        if (state.tracking.running) "On" else "Paused",
                    )
                    AboutRow(
                        "Battery optimization",
                        if (batteryUnrestricted) "Unrestricted" else "Optimized",
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (batteryUnrestricted) {
                            "Android is allowed to keep Looks running in the background."
                        } else {
                            "Android may pause background location updates. Set Looks to Unrestricted for reliable screen-off sharing."
                        },
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                            )
                        },
                    ) {
                        Text("Open battery settings")
                    }
                    Text(
                        text = "On Xiaomi, Samsung, OnePlus and similar phones, also allow autostart or set Looks to “No restrictions”.",
                        fontSize = 10.sp,
                        lineHeight = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("History")
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "History retention",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Older points are cleaned up automatically. This does not change live sharing.",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(7, 30, 90).forEach { days ->
                            FilterChip(
                                selected = (state.profile?.historyRetentionDays ?: 7) == days,
                                onClick = { onRetentionChange(days) },
                                label = { Text("$days days", fontSize = 11.sp) },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("About")
            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    AboutRow("Looks version", BuildConfig.VERSION_NAME)
                    AboutRow("Firebase project", state.projectId.ifBlank { "Not configured" })
                    AboutRow(
                        "Realtime Database",
                        if (state.rtdbConnected) "Connected" else "Offline",
                    )
                    AboutRow("App Check", state.appCheckProvider)
                    AboutRow("Minimum Android", "8.0 (API 26)")
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "No chat, SOS or check-in. Places, history and ring are included in this build. " +
                    "Location stays within your circle; there are no ads or analytics SDKs.",
                fontSize = 10.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
