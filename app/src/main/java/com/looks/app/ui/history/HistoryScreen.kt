package com.looks.app.ui.history

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.data.HistoryPoint
import com.looks.app.data.HistorySegment
import com.looks.app.data.HistorySegmentKind
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import com.looks.app.ui.components.SectionLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    state: MainUiState,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onSelectMember: (String) -> Unit,
    onSelectDay: (Long) -> Unit,
    onSelectPoint: (String) -> Unit,
    onSelectSegment: (HistorySegment) -> Unit,
    onTogglePlayback: () -> Unit,
    onSetPlaybackIndex: (Int) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onDeleteMyHistory: () -> Unit,
) {
    val context = LocalContext.current
    val point = state.historyPoints.firstOrNull { it.id == state.historySelectedPointId }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val selectedMember = state.members.firstOrNull { it.uid == state.historyMemberUid }
    val canDeleteMine = state.historyMemberUid == state.uid
    val days = remember(state.historyRetentionDays) {
        val today = LocalDate.now()
        (0 until state.historyRetentionDays.coerceIn(7, 90)).map {
            today.minusDays(it.toLong())
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Text("<  Back", fontSize = 13.sp)
                }
                Text(
                    text = "History",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (canDeleteMine) {
                    TextButton(onClick = { showDeleteDialog = true }) {
                        Text("Delete mine", fontSize = 11.sp)
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.members, key = { it.uid }) { member ->
                    val selected = member.uid == state.historyMemberUid
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = if (selected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier.clickable { onSelectMember(member.uid) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarBadge(
                                emoji = member.avatarEmoji,
                                colorHex = member.avatarColor,
                                size = 24.dp,
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = member.displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(days) { day ->
                    val start = startOfDay(day)
                    val selected = start == state.historyDayStart
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectDay(start) },
                        label = {
                            Text(dayLabel(day), fontSize = 11.sp)
                        },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
                    .clip(RoundedCornerShape(20.dp)),
            ) {
                if (state.historyPoints.isNotEmpty()) {
                    HistoryMap(
                        points = state.historyPoints,
                        segments = state.historySegments,
                        selectedPoint = point,
                        darkTheme = darkTheme,
                        onSelectPoint = { selected -> onSelectPoint(selected.id) },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
                when {
                    state.historyLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }
                    state.historyError != null -> {
                        HistoryMessage(
                            title = "Could not load history",
                            body = state.historyError.orEmpty(),
                            action = "Retry",
                            onAction = { onSelectDay(state.historyDayStart) },
                        )
                    }
                    state.historyPoints.isEmpty() -> {
                        HistoryMessage(
                            title = if (selectedMember?.shareHistory == false) {
                                "History is off"
                            } else {
                                "No history for this day"
                            },
                            body = if (selectedMember?.shareHistory == false) {
                                "This member is not sharing history with the circle."
                            } else {
                                "History points appear here after this member shares for a while."
                            },
                            action = "Refresh",
                            onAction = { onSelectDay(state.historyDayStart) },
                        )
                    }
                }
            }

            if (state.historyNotice != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.historyNotice,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            if (point != null) {
                Spacer(Modifier.height(8.dp))
                HistoryDetailCard(
                    point = point,
                    address = state.historySelectedAddress,
                    addressLoading = state.historyAddressLoading,
                    onOpenMaps = {
                        openInMaps(context, point)
                    },
                )
            }

            Spacer(Modifier.height(8.dp))
            PlaybackControls(
                state = state,
                selectedPoint = point,
                onTogglePlayback = onTogglePlayback,
                onSetPlaybackIndex = onSetPlaybackIndex,
                onSetPlaybackSpeed = onSetPlaybackSpeed,
                onSliderFinished = {
                    state.historyPoints.getOrNull(state.historyPlaybackIndex)?.let {
                        onSelectPoint(it.id)
                    }
                },
            )

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Timeline")
                Spacer(Modifier.weight(1f))
                Text(
                    text = "${state.historySegments.size} segments",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(5.dp))
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(
                    items = state.historySegments,
                    key = { index, segment -> "${segment.startTs}_${index}" },
                ) { _, segment ->
                    TimelineRow(
                        segment = segment,
                        selected = segment.points.any { it.id == state.historySelectedPointId },
                        onClick = { onSelectSegment(segment) },
                    )
                }
                if (state.historySegments.isNotEmpty()) {
                    item {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        Text(
                            text = "Tip: tap a row, a marker or the slider to inspect a point.",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp),
                        )
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete my history?") },
            text = {
                Text(
                    "This removes your history points from this circle. " +
                        "Other members' history is not affected.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteMyHistory()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HistoryDetailCard(
    point: HistoryPoint,
    address: String?,
    addressLoading: Boolean,
    onOpenMaps: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SELECTED POINT",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatTime(point.timestamp),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = when {
                    addressLoading -> "Finding address..."
                    address != null -> address
                    else -> "Address unavailable"
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = buildString {
                    append(String.format(Locale.US, "%.5f, %.5f", point.lat, point.lng))
                    point.accuracyMeters?.let { append("  +/- ${it.roundToInt()} m") }
                    point.battery?.let { append("  $it%") }
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = onOpenMaps,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text("Open in Maps", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun PlaybackControls(
    state: MainUiState,
    selectedPoint: HistoryPoint?,
    onTogglePlayback: () -> Unit,
    onSetPlaybackIndex: (Int) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSliderFinished: () -> Unit,
) {
    val max = state.historyPoints.lastIndex.coerceAtLeast(0)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onTogglePlayback,
            enabled = state.historyPoints.isNotEmpty(),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(if (state.historyPlaying) "Pause" else "Play", fontSize = 11.sp)
        }
        Slider(
            value = state.historyPlaybackIndex.coerceIn(0, max).toFloat(),
            onValueChange = { value -> onSetPlaybackIndex(value.roundToInt()) },
            onValueChangeFinished = onSliderFinished,
            valueRange = 0f..max.toFloat().coerceAtLeast(1f),
            enabled = state.historyPoints.size > 1,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
        )
        state.historyPoints.getOrNull(state.historyPlaybackIndex)?.let { point ->
            Text(
                text = formatTime(point.timestamp),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Speed",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(1f, 2f, 4f).forEach { speed ->
            FilterChip(
                selected = state.historyPlaybackSpeed == speed,
                onClick = { onSetPlaybackSpeed(speed) },
                label = { Text("${speed.toInt()}x", fontSize = 10.sp) },
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = selectedPoint?.let { "Point ${state.historyPlaybackIndex + 1} of ${state.historyPoints.size}" }
                ?: "No point selected",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TimelineRow(
    segment: HistorySegment,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val color = when (segment.kind) {
        HistorySegmentKind.Stop -> MaterialTheme.colorScheme.secondary
        HistorySegmentKind.Trip -> MaterialTheme.colorScheme.primary
        HistorySegmentKind.Point -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = segmentLabel(segment),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${formatTime(segment.startTs)} - ${formatTime(segment.endTs)}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatDuration(segment.durationMs),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatDistance(segment.distanceMeters),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryMessage(
    title: String,
    body: String,
    action: String,
    onAction: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.9f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onAction) {
                Text(action)
            }
        }
    }
}

private fun startOfDay(date: LocalDate): Long =
    date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun dayLabel(date: LocalDate): String {
    val today = LocalDate.now()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("EEE d", Locale.getDefault()))
    }
}

private fun formatTime(timestamp: Long): String =
    Instant.ofEpochMilli(timestamp)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(DateTimeFormatter.ofPattern("HH:mm"))

private fun formatDuration(durationMs: Long): String {
    val minutes = (durationMs / 60_000L).coerceAtLeast(0L)
    return when {
        minutes < 1 -> "<1 min"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

private fun formatDistance(meters: Double): String =
    if (meters < 1_000) "${meters.roundToInt()} m"
    else String.format(Locale.US, "%.1f km", meters / 1_000)

private fun segmentLabel(segment: HistorySegment): String = when (segment.kind) {
    HistorySegmentKind.Stop -> "Stop"
    HistorySegmentKind.Trip -> "Trip"
    HistorySegmentKind.Point -> "Point"
}

private fun openInMaps(context: android.content.Context, point: HistoryPoint) {
    val uri = Uri.parse(
        "geo:${point.lat},${point.lng}?q=${point.lat},${point.lng}" +
            "(Selected%20location)",
    )
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }
}
