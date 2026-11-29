package com.looks.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import com.looks.app.data.CircleMember
import com.looks.app.data.CommandRateLimiter
import com.looks.app.data.LiveMember
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    state: MainUiState,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onSelectMember: (String) -> Unit,
    onClearSelection: () -> Unit,
    onToggleLiveWatch: (String) -> Unit,
    onToggleLiveCircle: () -> Unit,
    onStopAllWatches: () -> Unit,
    onOpenHistory: (String) -> Unit,
    onRing: (String) -> Unit,
    onLocateNow: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var hasCentered by remember { mutableStateOf(false) }
    var styleLoaded by remember { mutableStateOf(false) }
    var pendingRing by remember { mutableStateOf<CircleMember?>(null) }

    BackHandler { onBack() }

    DisposableEffect(mapView, lifecycle) {
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!destroyed) mapView.onStart()
                Lifecycle.Event.ON_RESUME -> if (!destroyed) mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> if (!destroyed) mapView.onPause()
                Lifecycle.Event.ON_STOP -> if (!destroyed) mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    if (!destroyed) {
                        destroyed = true
                        mapView.onDestroy()
                    }
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        when {
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> {
                mapView.onStart()
                mapView.onResume()
            }
            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> mapView.onStart()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            if (!destroyed) {
                mapView.onDestroy()
                destroyed = true
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopAllWatches() }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        onStopAllWatches()
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { mapLibre ->
            map = mapLibre
            mapLibre.cameraPosition = CameraPosition.Builder()
                .target(LatLng(20.0, 0.0))
                .zoom(1.5)
                .build()
            mapLibre.uiSettings.isAttributionEnabled = true
            mapLibre.addOnMapClickListener { latLng ->
                val point = mapLibre.projection.toScreenLocation(latLng)
                val features = mapLibre.queryRenderedFeatures(point, MEMBERS_LAYER)
                val uid = features.firstOrNull()?.getStringProperty("uid")
                if (uid != null) {
                    onSelectMember(uid)
                } else {
                    onClearSelection()
                }
                true
            }
            mapLibre.setStyle(styleUrl(darkTheme)) { loadedStyle ->
                style = loadedStyle
                configureStyle(loadedStyle)
                styleLoaded = true
            }
        }
    }

    LaunchedEffect(style, state.members, state.liveMembers, state.selectedMemberUid, darkTheme) {
        val loadedStyle = style ?: return@LaunchedEffect
        updateMapData(
            context = context,
            style = loadedStyle,
            members = state.members,
            liveMembers = state.liveMembers,
            selectedUid = state.selectedMemberUid,
            darkTheme = darkTheme,
            density = density.density,
        )
    }

    LaunchedEffect(map, style, state.liveMembers) {
        val mapLibre = map ?: return@LaunchedEffect
        if (hasCentered) return@LaunchedEffect
        val target = state.liveMembers[state.uid]
            ?.takeIf { it.hasLocation }
            ?: state.liveMembers.values.firstOrNull { it.hasLocation }
        if (target != null) {
            mapLibre.moveCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(
                        target.lat ?: return@LaunchedEffect,
                        target.lng ?: return@LaunchedEffect,
                    ),
                    14.0,
                ),
            )
            hasCentered = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            MapTopBar(
                state = state,
                onBack = onBack,
                onToggleLiveCircle = onToggleLiveCircle,
            )
            if (!state.rtdbConnected) {
                Spacer(Modifier.height(8.dp))
                OfflineBanner()
            }
            Spacer(Modifier.height(8.dp))
            MemberChips(
                state = state,
                onSelectMember = onSelectMember,
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(54.dp)
                        .clickable {
                            val uid = state.selectedMemberUid
                                ?: state.uid
                                ?: state.liveMembers.values.firstOrNull()?.uid
                            focusMember(
                                map = map,
                                live = uid?.let { state.liveMembers[it] },
                            )
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Locate",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (!styleLoaded) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Loading live map...", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Map tiles come from OpenFreeMap. No API key is used.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val selectedMember = state.selectedMemberUid?.let { uid ->
            state.members.firstOrNull { it.uid == uid }
        }
        if (selectedMember != null) {
            val selectedLive = state.liveMembers[selectedMember.uid]
            ModalBottomSheet(
                onDismissRequest = onClearSelection,
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                MemberSheet(
                    member = selectedMember,
                    live = selectedLive,
                    address = state.selectedAddress,
                    addressLoading = state.addressLoading,
                    watching = state.liveWatchTargets.contains(selectedMember.uid),
                    liveCircleActive = state.liveCircleUntil != null,
                    watchError = state.watchError,
                    isSelf = selectedMember.uid == state.uid,
                    ringNotice = state.ringNotice,
                    ringError = state.ringError,
                    ringSending = state.ringSending,
                    locateNotice = state.locateNotice,
                    locateRequestedAt = state.locateRequestedAt[selectedMember.uid],
                    locateSending = state.locateSending.contains(selectedMember.uid),
                    onToggleLive = { onToggleLiveWatch(selectedMember.uid) },
                    onCenter = {
                        focusMember(map, selectedLive)
                    },
                    onRing = { pendingRing = selectedMember },
                    onLocateNow = { onLocateNow(selectedMember.uid) },
                    onHistory = { onOpenHistory(selectedMember.uid) },
                    onDismiss = onClearSelection,
                )
            }
        }

        val ringTarget = pendingRing
        if (ringTarget != null) {
            AlertDialog(
                onDismissRequest = { pendingRing = null },
                title = { Text("Ring ${ringTarget.displayName}?") },
                text = {
                    Text(
                        "This plays a loud alarm on their phone for up to 30 seconds " +
                            "and shows your name. Use it only to help them find their phone.",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pendingRing = null
                            onRing(ringTarget.uid)
                        },
                    ) {
                        Text("Ring", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { pendingRing = null }) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun MapTopBar(
    state: MainUiState,
    onBack: () -> Unit,
    onToggleLiveCircle: () -> Unit,
) {
    val circle = state.circle ?: return
    val sharing = state.liveMembers.values.count { it.hasLocation && !it.isStale() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
        shadowElevation = 5.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Text("<  Back", fontSize = 13.sp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = circle.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$sharing sharing now",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onToggleLiveCircle) {
                Text(
                    text = if (state.liveCircleUntil != null) "Live circle on" else "Live circle",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun OfflineBanner() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(
            text = "Offline. Showing the last known locations.",
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun MemberChips(
    state: MainUiState,
    onSelectMember: (String) -> Unit,
) {
    val visible = state.members.filter { member ->
        state.liveMembers[member.uid]?.hasLocation == true
    }
    if (visible.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        ) {
            Text(
                text = "Waiting for your circle's first location...",
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
    ) {
        items(visible, key = { it.uid }) { member ->
            val live = state.liveMembers[member.uid]
            val selected = state.selectedMemberUid == member.uid
            val status = live?.let { statusLabel(it) } ?: "No fix"
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                border = if (selected) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                },
                shadowElevation = 3.dp,
                modifier = Modifier
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${member.displayName}, $status"
                        stateDescription = if (selected) "Selected" else "Not selected"
                    }
                    .clickable { onSelectMember(member.uid) },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarBadge(
                        emoji = member.avatarEmoji,
                        colorHex = member.avatarColor,
                        size = 25.dp,
                    )
                    Spacer(Modifier.width(7.dp))
                    Column {
                        Text(
                            text = member.displayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Text(
                            text = status,
                            fontSize = 9.sp,
                            color = if (live?.isStale() == false) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberSheet(
    member: CircleMember,
    live: LiveMember?,
    address: String?,
    addressLoading: Boolean,
    watching: Boolean,
    liveCircleActive: Boolean,
    watchError: String?,
    isSelf: Boolean,
    ringNotice: String?,
    ringError: String?,
    ringSending: Boolean,
    locateNotice: String?,
    locateRequestedAt: Long?,
    locateSending: Boolean,
    onToggleLive: () -> Unit,
    onCenter: () -> Unit,
    onRing: () -> Unit,
    onLocateNow: () -> Unit,
    onHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val locateRemainingMs = locateRequestedAt?.let { requested ->
        (CommandRateLimiter.LOCATE_COOLDOWN_MS -
            (System.currentTimeMillis() - requested)).coerceAtLeast(0L)
    } ?: 0L
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarBadge(
                emoji = member.avatarEmoji,
                colorHex = member.avatarColor,
                size = 52.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.displayName,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${if (member.isOwner) "Owner" else "Member"} - ${statusLabel(live)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }

        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "CURRENT LOCATION",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = when {
                        addressLoading -> "Finding address..."
                        address != null -> address
                        live?.hasLocation == true -> "Address unavailable"
                        else -> "No location shared yet"
                    },
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    text = detailLine(live),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (watchError != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = watchError,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.error,
            )
        }

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onToggleLive,
                enabled = member.liveWatchAllowed && member.shareLocation &&
                    live?.let { it.hasLocation && !it.isStale() } == true,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(13.dp),
                colors = if (watching) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(if (watching) "Stop live" else "Live", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onCenter,
                enabled = live?.hasLocation == true,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(13.dp),
            ) {
                Text("Center")
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onRing,
                enabled = !isSelf && !ringSending,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(
                    text = if (ringSending) "Ringing..." else "Ring",
                    fontWeight = FontWeight.Bold,
                )
            }
            OutlinedButton(
                onClick = onLocateNow,
                enabled = !isSelf && locateRemainingMs == 0L && !locateSending,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                shape = RoundedCornerShape(13.dp),
            ) {
                Text(if (locateSending) "Requesting..." else "Locate now")
            }
        }

        if (ringNotice != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = ringNotice,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (ringError != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = ringError,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (locateNotice != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = locateNotice,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (locateRemainingMs > 0L) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Locate now is available again in " +
                    "${(locateRemainingMs + 59_999) / 60_000} min.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!member.liveWatchAllowed) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Live Watch is turned off by this member.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (liveCircleActive && !watching) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Live circle is active for this 5-minute session.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onHistory) {
                Text("History")
            }
            Text(
                text = if (isSelf) "This is your device." else "Ring plays a 30-second alarm.",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun statusLabel(live: LiveMember?): String = when {
    live == null || !live.hasLocation -> "No fix"
    live.isStale() -> "Stale"
    live.liveMode -> "Live"
    live.online -> "Online"
    else -> "Offline"
}

private fun detailLine(live: LiveMember?): String {
    if (live == null || !live.hasLocation) {
        return "Waiting for this member to share a location."
    }
    val parts = mutableListOf<String>()
    parts += "Updated ${relativeAge(live.updatedAt)}"
    live.battery?.let { level ->
        parts += "$level%${if (live.charging) " charging" else ""}"
    }
    live.accuracyMeters?.let { parts += "+/-${it.toInt()} m" }
    live.speedMps?.let { speed ->
        if (speed > 1.5f) parts += "%.1f m/s".format(speed)
    }
    live.network?.let { parts += it }
    return parts.joinToString(" - ")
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

private fun focusMember(map: MapLibreMap?, live: LiveMember?) {
    if (map == null || live == null || !live.hasLocation) return
    map.animateCamera(
        CameraUpdateFactory.newLatLngZoom(
            LatLng(live.lat ?: return, live.lng ?: return),
            15.0,
        ),
        600,
    )
}

private fun styleUrl(darkTheme: Boolean): String =
    if (darkTheme) {
        "https://tiles.openfreemap.org/styles/dark"
    } else {
        "https://tiles.openfreemap.org/styles/positron"
    }

private fun configureStyle(style: Style) {
    if (style.getSource(MEMBERS_SOURCE) != null) return

    style.addSource(GeoJsonSource(ACCURACY_SOURCE, emptyFeatures()))
    style.addSource(GeoJsonSource(SELECTED_SOURCE, emptyFeatures()))
    style.addSource(GeoJsonSource(MEMBERS_SOURCE, emptyFeatures()))

    val accuracy = CircleLayer(ACCURACY_LAYER, ACCURACY_SOURCE).withProperties(
        PropertyFactory.circleColor(Expression.get("color")),
        PropertyFactory.circleRadius(34f),
        PropertyFactory.circleOpacity(0.16f),
        PropertyFactory.circleStrokeWidth(1f),
        PropertyFactory.circleStrokeColor(Expression.get("color")),
        PropertyFactory.circleStrokeOpacity(0.35f),
    )
    style.addLayer(accuracy)

    val selected = CircleLayer(SELECTED_LAYER, SELECTED_SOURCE).withProperties(
        PropertyFactory.circleColor("#00000000"),
        PropertyFactory.circleRadius(33f),
        PropertyFactory.circleStrokeWidth(3f),
        PropertyFactory.circleStrokeColor("#2F6BFF"),
        PropertyFactory.circleStrokeOpacity(0.95f),
    )
    style.addLayer(selected)

    val members = SymbolLayer(MEMBERS_LAYER, MEMBERS_SOURCE).withProperties(
        PropertyFactory.iconImage(Expression.get("avatar")),
        PropertyFactory.iconSize(1f),
        PropertyFactory.iconAllowOverlap(true),
        PropertyFactory.iconIgnorePlacement(true),
        PropertyFactory.iconAnchor(Property.ICON_ANCHOR_CENTER),
        PropertyFactory.iconOpacity(
            Expression.switchCase(
                Expression.eq(Expression.get("online"), Expression.literal(true)),
                Expression.literal(1.0f),
                Expression.literal(0.55f),
            ),
        ),
    )
    style.addLayer(members)
}

private fun updateMapData(
    context: android.content.Context,
    style: Style,
    members: List<CircleMember>,
    liveMembers: Map<String, LiveMember>,
    selectedUid: String?,
    darkTheme: Boolean,
    density: Float,
) {
    val features = mutableListOf<Feature>()
    var selectedFeature: Feature? = null

    members.forEach { member ->
        val live = liveMembers[member.uid] ?: return@forEach
        if (!live.hasLocation) return@forEach
        val lat = live.lat ?: return@forEach
        val lng = live.lng ?: return@forEach
        val avatarId = ensureAvatarImage(context, style, member, darkTheme, density)
        val feature = Feature.fromGeometry(Point.fromLngLat(lng, lat)).apply {
            addStringProperty("uid", member.uid)
            addStringProperty("avatar", avatarId)
            addStringProperty("color", member.avatarColor)
            addBooleanProperty("online", !live.isStale())
        }
        features += feature
        if (member.uid == selectedUid) {
            selectedFeature = feature
        }
    }

    val collection = FeatureCollection.fromFeatures(features.toTypedArray())
    (style.getSourceAs<GeoJsonSource>(MEMBERS_SOURCE))?.setGeoJson(collection)
    (style.getSourceAs<GeoJsonSource>(ACCURACY_SOURCE))?.setGeoJson(collection)

    val selectedCollection = selectedFeature?.let {
        FeatureCollection.fromFeatures(arrayOf(it))
    } ?: emptyFeatures()
    (style.getSourceAs<GeoJsonSource>(SELECTED_SOURCE))?.setGeoJson(selectedCollection)
}

private fun ensureAvatarImage(
    context: android.content.Context,
    style: Style,
    member: CircleMember,
    darkTheme: Boolean,
    density: Float,
): String {
    val id = "avatar_${member.uid}_${member.avatarEmoji.hashCode()}_" +
        "${member.avatarColor.hashCode()}_$darkTheme"
    if (style.getImage(id) == null) {
        val size = (46 * density).toInt().coerceAtLeast(96)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val color = runCatching {
            AndroidColor.parseColor(member.avatarColor)
        }.getOrDefault(AndroidColor.rgb(247, 144, 9))
        paint.color = AndroidColor.WHITE
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 2f, paint)
        paint.color = color
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 6f, paint)
        paint.color = AndroidColor.WHITE
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size * 0.045f
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 4f, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = size * 0.46f
        val metrics = paint.fontMetrics
        val baseline = size / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(member.avatarEmoji, size / 2f, baseline, paint)
        style.addImage(id, bitmap)
    }
    return id
}

private fun emptyFeatures(): FeatureCollection =
    FeatureCollection.fromFeatures(emptyArray<Feature>())

private const val ACCURACY_SOURCE = "looks-accuracy-source"
private const val ACCURACY_LAYER = "looks-accuracy-layer"
private const val SELECTED_SOURCE = "looks-selected-source"
private const val SELECTED_LAYER = "looks-selected-layer"
private const val MEMBERS_SOURCE = "looks-members-source"
private const val MEMBERS_LAYER = "looks-members-layer"
