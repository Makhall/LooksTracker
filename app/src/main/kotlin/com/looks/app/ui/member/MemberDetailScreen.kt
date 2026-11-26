package com.looks.app.ui.member

import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.data.CircleEvent
import com.looks.app.data.CircleSummary
import com.looks.app.data.LiveLocation
import com.looks.app.data.WorkerClient
import com.looks.app.ui.designsystem.LooksAvatar
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksLiveDot
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.designsystem.LooksStatusPill
import com.looks.app.ui.map.MemberLive
import com.looks.app.ui.theme.LocalLooksExtendedColors
import com.looks.app.ui.theme.LooksTokens
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberDetailScreen(
  circle: CircleSummary,
  memberUid: String,
  displayName: String,
  role: String,
  initialLocation: LiveLocation?,
  onBack: () -> Unit,
  onHistory: () -> Unit,
  onRemoved: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val worker = remember { WorkerClient() }
  val detailViewModel: MemberDetailViewModel = viewModel(
    key = "member-${circle.id}-$memberUid",
  ) {
    MemberDetailViewModel(circle.id, memberUid)
  }
  val detail by detailViewModel.uiState.collectAsStateWithLifecycle()
  val member = remember(detail.location, initialLocation) {
    MemberLive(
      uid = memberUid,
      displayName = displayName,
      role = role,
      location = detail.location ?: initialLocation,
      isSelf = FirebaseAuth.getInstance().currentUser?.uid == memberUid,
    )
  }
  val events = detail.events
  val location = member.location
  var activityExpanded by rememberSaveable(memberUid) { mutableStateOf(true) }
  var mapExpanded by rememberSaveable(memberUid) { mutableStateOf(false) }
  var address by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var message by remember { mutableStateOf<String?>(null) }
  var showRing by remember { mutableStateOf(false) }
  var showRemove by remember { mutableStateOf(false) }

  LaunchedEffect(location?.lat, location?.lng) {
    val lat = location?.lat ?: return@LaunchedEffect
    val lng = location.lng
    address = withContext(Dispatchers.IO) {
      runCatching {
        if (!Geocoder.isPresent()) return@runCatching null
        Geocoder(context, Locale.getDefault())
          .getFromLocation(lat, lng, 1)
          ?.firstOrNull()
          ?.getAddressLine(0)
      }.getOrNull()
    }
  }

  BackHandler { onBack() }

  fun ring() {
    busy = true
    error = null
    message = null
    scope.launch {
      try {
        worker.ring(circle.id, member.uid)
        message = "Ring sent."
      } catch (t: Throwable) {
        error = t.localizedMessage ?: "Could not ring this member."
      } finally {
        busy = false
      }
    }
  }

  fun remove() {
    busy = true
    error = null
    scope.launch {
      try {
        worker.removeMember(circle.id, member.uid)
        onRemoved()
      } catch (t: Throwable) {
        error = t.localizedMessage ?: "Could not remove this member."
      } finally {
        busy = false
      }
    }
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text(circle.name) },
        navigationIcon = {
          TextButton(onClick = onBack) { Text("Back") }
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
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          LooksAvatar(
            initials = member.displayName.take(1).uppercase(),
            size = 52.dp,
          )
          Column(Modifier.weight(1f)) {
            Text(member.displayName, style = MaterialTheme.typography.titleLarge)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (location != null) LooksLiveDot()
              Text(
                if (location == null) "Not sharing" else "Live · ${ageText(location.updatedAtMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          LooksStatusPill(if (member.role == "owner") "Owner" else "Member")
        }
      }

      if (location != null) {
        SurfaceWithMap(
          member = member,
          address = address,
          expanded = mapExpanded,
          onToggleExpand = { mapExpanded = !mapExpanded },
          onOpenMaps = {
            val label = Uri.encode(member.displayName)
            val uri = Uri.parse("geo:${location.lat},${location.lng}?q=${location.lat},${location.lng}($label)")
            try {
              context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (_: ActivityNotFoundException) {
              message = "No map app is installed."
            }
          },
        )

        LooksCard(modifier = Modifier.fillMaxWidth()) {
          Row(Modifier.fillMaxWidth()) {
            StatusCell("Battery", "${location.batteryPct}%", if (location.charging) "Charging" else null, Modifier.weight(1f))
            StatusCell("Accuracy", "±${location.accuracyM.roundToInt()} m", null, Modifier.weight(1f))
          }
          HorizontalDivider()
          Row(Modifier.fillMaxWidth()) {
            StatusCell("Motion", location.motion, null, Modifier.weight(1f))
            StatusCell("Updated", ageText(location.updatedAtMs), null, Modifier.weight(1f))
          }
        }
      } else {
        LooksCard(modifier = Modifier.fillMaxWidth()) {
          Text("Not sharing a location", style = MaterialTheme.typography.titleSmall)
          Text(
            "Their phone is not reporting right now. The last known state will appear when it reports again.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      LooksSectionLabel("Last alert")
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        val lastAlert = events.firstOrNull()
        if (lastAlert == null) {
          Text(
            "No alerts in the last 7 days.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          EventRow(event = lastAlert)
        }
      }

      val activityAngle by animateFloatAsState(
        targetValue = if (activityExpanded) 180f else 0f,
        label = "recent-activity-chevron",
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { activityExpanded = !activityExpanded },
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LooksSectionLabel("Recent activity", modifier = Modifier.weight(1f))
        Text(
          if (events.isEmpty()) "No events" else "${events.size} events",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.size(4.dp))
        Icon(
          Icons.Filled.KeyboardArrowDown,
          contentDescription = if (activityExpanded) "Collapse recent activity" else "Expand recent activity",
          modifier = Modifier
            .size(20.dp)
            .rotate(activityAngle),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      AnimatedVisibility(
        visible = activityExpanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
      ) {
        LooksCard(modifier = Modifier.fillMaxWidth()) {
          if (events.isEmpty()) {
            Text(
              "Place arrivals, departures and SOS events from this member appear here.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            events.take(6).forEachIndexed { index, event ->
              EventRow(event = event)
              if (index != events.take(6).lastIndex) HorizontalDivider()
            }
          }
        }
      }

      if (error != null) {
        Text(error!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
      }
      if (message != null) {
        Text(message!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
      }

      if (!member.isSelf) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          LooksButton(
            text = "Ring phone",
            onClick = { showRing = true },
            modifier = Modifier.weight(1f),
            enabled = !busy,
            leadingIcon = {
              Icon(Icons.Filled.Notifications, contentDescription = null, Modifier.size(18.dp))
            },
          )
          LooksButton(
            text = "History",
            onClick = onHistory,
            modifier = Modifier.weight(1f),
            variant = LooksButtonVariant.Outlined,
            enabled = !busy,
          )
        }
        Text(
          "Rings for up to 20 s on the alarm stream. Best effort.",
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
          textAlign = TextAlign.Center,
        )
      }

      if (circle.isOwner && !member.isSelf && member.role != "owner") {
        TextButton(
          onClick = { showRemove = true },
          enabled = !busy,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "Remove from circle",
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }
  }

  if (showRing) {
    AlertDialog(
      onDismissRequest = { showRing = false },
      title = { Text("Ring ${member.displayName}?") },
      text = {
        Text(
          "Their phone rings for up to 20 seconds. Do Not Disturb access and " +
            "alarm-volume limits still apply.",
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showRing = false
            ring()
          },
        ) { Text("Ring") }
      },
      dismissButton = {
        TextButton(onClick = { showRing = false }) { Text("Cancel") }
      },
    )
  }

  if (showRemove) {
    AlertDialog(
      onDismissRequest = { showRemove = false },
      title = { Text("Remove ${member.displayName}?") },
      text = { Text("This removes them from ${circle.name} and stops new sharing.") },
      confirmButton = {
        TextButton(
          onClick = {
            showRemove = false
            remove()
          },
        ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = {
        TextButton(onClick = { showRemove = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun SurfaceWithMap(
  member: MemberLive,
  address: String?,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  onOpenMaps: () -> Unit,
) {
  val location = member.location ?: return
  val accuracy = (60f + location.accuracyM.toFloat().coerceAtMost(150f) * 0.4f).dp
  val mapHeight by animateDpAsState(
    targetValue = if (expanded) 300.dp else 140.dp,
    label = "member-map-height",
  )
  LooksCard(modifier = Modifier.fillMaxWidth()) {
    Box(
      Modifier
        .fillMaxWidth()
        .height(mapHeight)
        .clip(LooksTokens.CardShape)
        .background(Color(0xFF101720)),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(Modifier.fillMaxSize()) {
        val step = 72.dp.toPx()
        var x = 0f
        while (x < size.width) {
          drawLine(Color(0xFF1E2835), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
          x += step
        }
        var y = 0f
        while (y < size.height) {
          drawLine(Color(0xFF1E2835), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
          y += step
        }
        drawLine(
          color = Color(0xFF2A3544),
          start = Offset(-size.width * 0.2f, size.height * 0.7f),
          end = Offset(size.width * 1.2f, size.height * 0.3f),
          strokeWidth = 20.dp.toPx(),
        )
      }
      Box(
        Modifier
          .size(accuracy)
          .background(LocalLooksExtendedColors.current.peer.copy(alpha = 0.12f), CircleShape)
          .border(1.dp, LocalLooksExtendedColors.current.peer.copy(alpha = 0.3f), CircleShape),
      )
      LooksAvatar(
        initials = member.displayName.take(1).uppercase(),
        size = 30.dp,
      )
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(8.dp)
          .size(48.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f))
          .clickable(onClick = onToggleExpand)
          .semantics {
            contentDescription = if (expanded) "Collapse map" else "Expand map"
          },
        contentAlignment = Alignment.Center,
      ) {
        ExpandMapIcon(
          modifier = Modifier
            .size(20.dp)
            .rotate(if (expanded) 180f else 0f),
          tint = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Top) {
      Icon(
        Icons.Filled.Home,
        contentDescription = null,
        modifier = Modifier
          .padding(top = 2.dp)
          .size(15.dp),
        tint = LocalLooksExtendedColors.current.place,
      )
      Spacer(Modifier.size(5.dp))
      Column(Modifier.weight(1f)) {
        Text(address ?: "Selected location", style = MaterialTheme.typography.titleSmall)
        Text(
          "${"%.5f".format(location.lat)}, ${"%.5f".format(location.lng)} · ±${location.accuracyM.roundToInt()} m",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    TextButton(
      onClick = onOpenMaps,
      modifier = Modifier.align(Alignment.End),
    ) { Text("Open in Maps") }
  }
}

@Composable
private fun ExpandMapIcon(
  modifier: Modifier = Modifier,
  tint: Color,
) {
  Canvas(modifier) {
    val stroke = 2.dp.toPx()
    val head = size.minDimension * 0.24f
    val start = Offset(size.width * 0.15f, size.height * 0.85f)
    val end = Offset(size.width * 0.85f, size.height * 0.15f)
    drawLine(tint, start, end, stroke)
    drawLine(tint, end, Offset(end.x - head, end.y), stroke)
    drawLine(tint, end, Offset(end.x, end.y + head), stroke)
    drawLine(tint, start, Offset(start.x + head, start.y), stroke)
    drawLine(tint, start, Offset(start.x, start.y - head), stroke)
  }
}

@Composable
private fun StatusCell(
  label: String,
  value: String,
  unit: String?,
  modifier: Modifier = Modifier,
) {
  Column(modifier.padding(vertical = 4.dp)) {
    Text(
      label.uppercase(),
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.Bottom) {
      Text(
        value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
      )
      if (unit != null) {
        Spacer(Modifier.size(5.dp))
        Text(
          unit,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun EventRow(event: CircleEvent) {
  val extended = LocalLooksExtendedColors.current
  val icon = when (event.type) {
    "enter" -> Icons.Filled.Home
    "exit" -> Icons.Filled.Place
    else -> Icons.Filled.Warning
  }
  val iconBackground = when (event.type) {
    "enter" -> extended.successContainer
    "exit" -> MaterialTheme.colorScheme.primaryContainer
    else -> MaterialTheme.colorScheme.errorContainer
  }
  val iconColor = when (event.type) {
    "enter" -> extended.onSuccessContainer
    "exit" -> MaterialTheme.colorScheme.onPrimaryContainer
    else -> MaterialTheme.colorScheme.onErrorContainer
  }
  val title = when (event.type) {
    "enter" -> "Arrived at ${event.placeName ?: "a place"}"
    "exit" -> "Left ${event.placeName ?: "a place"}"
    "sos" -> "SOS sent"
    else -> "Alert"
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier = Modifier
        .size(30.dp)
        .background(iconBackground, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(15.dp),
        tint = iconColor,
      )
    }
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        relativeTime(event.createdAtMs),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private fun relativeTime(atMs: Long): String {
  val seconds = ((System.currentTimeMillis() - atMs) / 1000).coerceAtLeast(0)
  return when {
    seconds < 60 -> "Just now"
    seconds < 3600 -> "${seconds / 60} min ago"
    seconds < 86_400 -> "${seconds / 3600} h ago"
    else -> "${seconds / 86_400} d ago"
  }
}

private fun ageText(updatedAtMs: Long): String {
  val seconds = ((System.currentTimeMillis() - updatedAtMs) / 1000).coerceAtLeast(0)
  return when {
    seconds < 15 -> "just now"
    seconds < 60 -> "${seconds}s ago"
    seconds < 3600 -> "${seconds / 60}m ago"
    else -> "${seconds / 3600}h ago"
  }
}
