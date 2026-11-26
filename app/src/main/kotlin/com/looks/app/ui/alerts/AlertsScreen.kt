package com.looks.app.ui.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looks.app.data.CircleSummary
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.theme.LocalLooksExtendedColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class AlertFilter(val label: String) {
  All("All"),
  Places("Places"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsScreen(
  circles: List<CircleSummary> = emptyList(),
  onAddPlace: (CircleSummary) -> Unit = {},
  onOpenCircles: () -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: AlertsViewModel = viewModel { AlertsViewModel() },
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  var filterName by rememberSaveable { mutableStateOf(AlertFilter.All.name) }
  var showCirclePicker by rememberSaveable { mutableStateOf(false) }
  var showNoCircles by rememberSaveable { mutableStateOf(false) }
  val filter = AlertFilter.valueOf(filterName)
  val now = remember { System.currentTimeMillis() }

  val filtered = state.items.filter { item ->
    when (filter) {
      AlertFilter.All -> true
      AlertFilter.Places -> item.type == "enter" || item.type == "exit"
    }
  }

  val dayFormat = remember { SimpleDateFormat("yyyyMMdd", Locale.US) }
  val dayLabelFormat = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()) }
  val todayKey = remember(now) { dayFormat.format(Date(now)) }
  val yesterdayKey = remember(now) {
    Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }.time
      .let(dayFormat::format)
  }

  val groups = filtered
    .groupBy { dayFormat.format(Date(it.createdAtMs)) }
    .map { (key, items) ->
      val label = when (key) {
        todayKey -> "Today"
        yesterdayKey -> "Yesterday"
        else -> dayLabelFormat.format(Date(items.first().createdAtMs))
      }
      label to items
    }

  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = { TopAppBar(title = { Text("Alerts") }) },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = {
          if (circles.isEmpty()) showNoCircles = true else showCirclePicker = true
        },
        icon = { Icon(Icons.Filled.Add, contentDescription = null) },
        text = { Text("Add place") },
      )
    },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 12.dp)
        .padding(bottom = 88.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AlertFilter.entries.forEach { option ->
          FilterChip(
            selected = filter == option,
            onClick = { filterName = option.name },
            label = { Text(option.label) },
          )
        }
      }

      when {
        state.loading -> Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
        state.error != null -> Text(
          state.error!!,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
        )
        filtered.isEmpty() -> EmptyAlerts()
        else -> groups.forEach { (label, items) ->
          LooksSectionLabel(label)
          LooksCard(modifier = Modifier.fillMaxWidth()) {
            items.forEachIndexed { index, item ->
              AlertRow(item = item, now = now)
              if (index != items.lastIndex) HorizontalDivider()
            }
          }
        }
      }
    }
  }

  if (showCirclePicker) {
    AlertDialog(
      onDismissRequest = { showCirclePicker = false },
      title = { Text("Add place to") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          circles.forEach { circle ->
            TextButton(
              onClick = {
                showCirclePicker = false
                onAddPlace(circle)
              },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(circle.name, modifier = Modifier.fillMaxWidth())
            }
          }
        }
      },
      confirmButton = {},
      dismissButton = {
        TextButton(onClick = { showCirclePicker = false }) { Text("Cancel") }
      },
    )
  }

  if (showNoCircles) {
    AlertDialog(
      onDismissRequest = { showNoCircles = false },
      title = { Text("Add place") },
      text = { Text("Create or join a circle before adding a place.") },
      confirmButton = {
        TextButton(
          onClick = {
            showNoCircles = false
            onOpenCircles()
          },
        ) { Text("Open Circles") }
      },
      dismissButton = {
        TextButton(onClick = { showNoCircles = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun EmptyAlerts() {
  LooksCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(48.dp)
          .background(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Filled.Notifications,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
      Text("No alerts yet", style = MaterialTheme.typography.titleMedium)
      Text(
        "Place arrivals and departures will appear here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun AlertRow(item: AlertItem, now: Long) {
  val extended = LocalLooksExtendedColors.current
  val enter = item.type == "enter"
  val icon = if (enter) Icons.Filled.Home else Icons.Filled.Place
  val iconBackground = if (enter) {
    extended.successContainer
  } else {
    MaterialTheme.colorScheme.primaryContainer
  }
  val iconColor = if (enter) {
    extended.onSuccessContainer
  } else {
    MaterialTheme.colorScheme.onPrimaryContainer
  }
  val title = if (enter) {
    "${item.actorName} arrived at ${item.placeName ?: "a place"}"
  } else {
    "${item.actorName} left ${item.placeName ?: "a place"}"
  }

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier = Modifier
        .size(34.dp)
        .background(iconBackground, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(17.dp),
        tint = iconColor,
      )
    }
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(
        "${relativeTime(item.createdAtMs, now)} · ${item.circleName}",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private fun relativeTime(atMs: Long, now: Long): String {
  val seconds = ((now - atMs) / 1000).coerceAtLeast(0)
  return when {
    seconds < 60 -> "Just now"
    seconds < 3600 -> "${seconds / 60} min ago"
    seconds < 86_400 -> "${seconds / 3600} h ago"
    else -> "${seconds / 86_400} d ago"
  }
}
