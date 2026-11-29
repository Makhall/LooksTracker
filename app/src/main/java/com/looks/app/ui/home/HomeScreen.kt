package com.looks.app.ui.home

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.data.CircleEvent
import com.looks.app.location.MotionState
import com.looks.app.location.TrackingStatus
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import com.looks.app.ui.components.LooksLogo
import com.looks.app.ui.components.PermissionSummaryRow

@Composable
fun HomeScreen(
    state: MainUiState,
    onSettings: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onCreateCircle: () -> Unit,
    onJoinCircle: () -> Unit,
    onManageCircle: () -> Unit,
    onStartTracking: () -> Unit,
    onStopTracking: () -> Unit,
    onReconnect: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPlaces: () -> Unit,
) {
    val profile = state.profile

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
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LooksLogo(size = 48.dp, cornerRadius = 16.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Looks",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onSettings) {
                    Text("⚙  Settings")
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarBadge(
                    emoji = profile?.avatarEmoji ?: "🦊",
                    colorHex = profile?.avatarColor ?: "#F79009",
                    size = 76.dp,
                )
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(
                        text = "Hi, ${profile?.displayName ?: "there"}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Anonymous device identity",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "You're set up",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (state.circle == null) {
                            "Your anonymous profile is saved. Start or join a circle next."
                        } else if (state.tracking.running) {
                            "Live sharing is on. Your circle can see your latest location."
                        } else {
                            "Your circle is ready. Start sharing when you want to appear on the map."
                        },
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    if (state.circle == null) {
                        Text(
                            text = "Your circle",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Create a private circle or join one with a 6-digit PIN.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Button(
                                onClick = onCreateCircle,
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("Create")
                            }
                            Spacer(Modifier.width(10.dp))
                            TextButton(onClick = onJoinCircle) {
                                Text("Join with PIN")
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.circle.name,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${state.members.size} ${if (state.members.size == 1) "member" else "members"} · ${if (state.isOwner) "owner" else "member"}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = onManageCircle) {
                                Text("Manage")
                            }
                        }
                        if (state.members.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Row {
                                state.members.take(5).forEach { member ->
                                    AvatarBadge(
                                        emoji = member.avatarEmoji,
                                        colorHex = member.avatarColor,
                                        size = 30.dp,
                                        modifier = Modifier.padding(end = 6.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        val largeFont = LocalDensity.current.fontScale >= 1.3f
                        if (largeFont) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenMap,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(13.dp),
                                ) {
                                    Text("Open live map", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onOpenHistory,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(13.dp),
                                ) {
                                    Text("History")
                                }
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenMap,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(13.dp),
                                ) {
                                    Text("Open live map", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onOpenHistory,
                                    modifier = Modifier
                                        .weight(0.7f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(13.dp),
                                ) {
                                    Text("History")
                                }
                            }
                        }
                        TextButton(
                            onClick = onOpenPlaces,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text("Places", fontSize = 11.sp)
                        }
                    }
                }
            }

            if (state.circle != null) {
                Spacer(Modifier.height(16.dp))
                TrackingCard(
                    state = state,
                    onStart = onStartTracking,
                    onStop = onStopTracking,
                    onReconnect = onReconnect,
                    onSettings = onSettings,
                )
            }

            if (state.recentEvents.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                RecentEventsCard(state)
            }

            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Permissions",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onSettings) {
                            Text("Manage")
                        }
                    }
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
                }
            }

            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Device status",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(8.dp))
                    StatusLine(
                        label = "Firebase project",
                        value = state.projectId.ifBlank { "Not configured" },
                    )
                    StatusLine(
                        label = "Realtime Database",
                        value = if (state.rtdbConnected) "Connected" else "Offline",
                    )
                    StatusLine(
                        label = "App Check",
                        value = state.appCheckProvider,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "This device is your identity. If you uninstall or clear app data, the circle owner must remove the old member and send a new 6-digit PIN.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Phase 4 · Map and Live Watch",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun RecentEventsCard(state: MainUiState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Recent circle activity",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(7.dp))
            state.recentEvents.take(3).forEach { event ->
                EventRow(event, state)
            }
        }
    }
}

@Composable
private fun EventRow(event: CircleEvent, state: MainUiState) {
    val actor = state.members.firstOrNull { it.uid == event.actorUid }?.displayName
        ?: "A member"
    val place = event.placeName ?: "a place"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(
                    if (event.isArrival) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                ),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (event.isArrival) {
                "$actor arrived at $place"
            } else {
                "$actor left $place"
            },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = relativeAge(event.timestamp),
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TrackingCard(
    state: MainUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onReconnect: () -> Unit,
    onSettings: () -> Unit,
) {
    val tracking = state.tracking
    val circle = state.circle ?: return
    val live = tracking.running
    val notificationsReady = state.permissions.notifications ||
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    val canStart = state.permissions.fineLocation && notificationsReady

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (live) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = if (live) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        ),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            if (live) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "Live sharing",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                if (live) {
                    Text(
                        text = "LIVE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(Modifier.height(7.dp))
            if (live) {
                Text(
                    text = "Sharing with ${circle.name} · ${motionLabel(tracking.motion)}",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = trackingSummary(tracking),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                )
                if (!tracking.connected) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Reconnecting to the realtime service.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onReconnect) {
                            Text("Reconnect", fontSize = 11.sp)
                        }
                    }
                }
            } else {
                Text(
                    text = if (tracking.lastFixAt > 0L) {
                        "Paused · last update ${relativeAge(tracking.lastFixAt)}"
                    } else {
                        "Paused · no location shared yet"
                    },
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Android always shows a notice while sharing is on.",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (tracking.error != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = tracking.error,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (!state.permissions.backgroundLocation) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Background location is off. Android may pause updates when the app is closed.",
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!canStart) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (!state.permissions.fineLocation) {
                            "Location access is needed."
                        } else {
                            "Notification access is needed."
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = onSettings) {
                        Text("Permissions", fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = if (live) onStop else onStart,
                enabled = live || canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(13.dp),
                colors = if (live) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(
                    text = if (live) "Stop sharing" else "Start sharing",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun trackingSummary(status: TrackingStatus): String {
    val parts = mutableListOf<String>()
    if (status.liveMode) {
        parts += "Live - ${status.liveViewerCount} watching"
    }
    if (status.lastFixAt > 0L) {
        parts += "Updated ${relativeAge(status.lastFixAt)}"
    }
    status.batteryLevel?.let { level ->
        parts += "$level%${if (status.charging) " charging" else ""}"
    }
    val updates = status.uploadCount
    parts += "$updates ${if (updates == 1) "update" else "updates"}"
    return parts.joinToString(" · ")
}

private fun relativeAge(timestamp: Long): String {
    if (timestamp <= 0L) return "never"
    val seconds = ((System.currentTimeMillis() - timestamp) / 1000L).coerceAtLeast(0L)
    return when {
        seconds < 10 -> "just now"
        seconds < 60 -> "${seconds}s ago"
        seconds < 3_600 -> "${seconds / 60}m ago"
        else -> "${seconds / 3_600}h ago"
    }
}

private fun motionLabel(motion: MotionState): String = when (motion) {
    MotionState.Vehicle -> "driving"
    MotionState.Walking -> "walking"
    MotionState.Stationary -> "still"
    MotionState.Unknown -> "locating"
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(10.dp))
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
