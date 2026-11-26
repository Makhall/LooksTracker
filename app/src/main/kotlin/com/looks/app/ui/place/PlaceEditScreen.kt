package com.looks.app.ui.place

import android.location.Geocoder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.looks.app.data.Place
import com.looks.app.data.WorkerClient
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.designsystem.LooksStatusPill
import com.looks.app.ui.designsystem.LooksStatusRow
import com.looks.app.ui.designsystem.LooksStatusTone
import com.looks.app.ui.designsystem.LooksTextField
import com.looks.app.ui.theme.LocalLooksExtendedColors
import com.looks.app.ui.theme.LooksTokens
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaceEditScreen(
  circleId: String,
  lat: Double,
  lng: Double,
  initial: Place? = null,
  onBack: () -> Unit,
  onSaved: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val worker = remember { WorkerClient() }
  var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
  var radius by remember(initial) { mutableStateOf(initial?.radiusM?.toFloat() ?: 200f) }
  var address by remember { mutableStateOf<String?>(null) }
  var saving by remember { mutableStateOf(false) }
  var deleting by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var showDelete by remember { mutableStateOf(false) }

  LaunchedEffect(lat, lng) {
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

  fun save() {
    if (name.isBlank()) {
      error = "Enter a place name."
      return
    }
    saving = true
    error = null
    scope.launch {
      try {
        worker.upsertPlace(
          circleId = circleId,
          placeId = initial?.id,
          name = name.trim(),
          lat = lat,
          lng = lng,
          radiusM = radius.toDouble(),
        )
        onSaved()
      } catch (t: Throwable) {
        error = t.localizedMessage ?: "Could not save place."
      } finally {
        saving = false
      }
    }
  }

  fun delete() {
    val place = initial ?: return
    deleting = true
    error = null
    scope.launch {
      try {
        worker.deletePlace(circleId, place.id)
        onSaved()
      } catch (t: Throwable) {
        error = t.localizedMessage ?: "Could not delete place."
      } finally {
        deleting = false
      }
    }
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text(if (initial == null) "Add place" else "Edit place") },
        navigationIcon = {
          TextButton(onClick = onBack, enabled = !saving && !deleting) { Text("Back") }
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
      PlacePreview(
        radiusM = radius,
        modifier = Modifier
          .fillMaxWidth()
          .height(220.dp),
      )

      LooksCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            Modifier
              .size(32.dp)
              .background(LocalLooksExtendedColors.current.placeContainer, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Filled.Place,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = LocalLooksExtendedColors.current.onPlaceContainer,
            )
          }
          Column(Modifier.weight(1f)) {
            Text(
              address ?: "Selected location",
              style = MaterialTheme.typography.titleSmall,
              maxLines = 2,
            )
            Text(
              "${"%.5f".format(lat)}, ${"%.5f".format(lng)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      LooksTextField(
        value = name,
        onValueChange = { name = it },
        label = "Place name",
      )

      LooksCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("Radius", style = MaterialTheme.typography.titleSmall)
          Text(
            "${radius.toInt()} m",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = radius,
          onValueChange = { radius = it },
          valueRange = 50f..1000f,
        )
        Row(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text("50 m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
          Text("1 km", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
      }

      LooksSectionLabel("Alerts")
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        LooksStatusRow("Alert on arrive", "Sent immediately") {
          LooksStatusPill("On", tone = LooksStatusTone.Positive)
        }
        LooksStatusRow("Alert on leave", "Sent immediately") {
          LooksStatusPill("On", tone = LooksStatusTone.Positive)
        }
        Text(
          "Alerts are always on and can't be turned off.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.outline,
        )
      }

      if (error != null) {
        Text(
          error!!,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      LooksButton(
        text = if (initial == null) "Save place" else "Save changes",
        onClick = ::save,
        modifier = Modifier.fillMaxWidth(),
        enabled = !saving && !deleting,
        loading = saving,
      )

      if (initial != null) {
        TextButton(
          onClick = { showDelete = true },
          enabled = !saving && !deleting,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            "Delete place",
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }
  }

  if (showDelete) {
    AlertDialog(
      onDismissRequest = { showDelete = false },
      title = { Text("Delete place?") },
      text = { Text("This removes ${initial?.name ?: "this place"} and its alerts.") },
      confirmButton = {
        TextButton(
          onClick = {
            showDelete = false
            delete()
          },
        ) {
          Text("Delete", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showDelete = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun PlacePreview(
  radiusM: Float,
  modifier: Modifier = Modifier,
) {
  val place = LocalLooksExtendedColors.current.place
  val radiusSize = (40f + radiusM * 0.12f).dp
  Box(
    modifier = modifier
      .clip(LooksTokens.CardShape)
      .background(Color(0xFF101720))
      .border(1.dp, MaterialTheme.colorScheme.outlineVariant, LooksTokens.CardShape),
    contentAlignment = Alignment.Center,
  ) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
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
        start = Offset(-size.width * 0.2f, size.height * 0.75f),
        end = Offset(size.width * 1.2f, size.height * 0.25f),
        strokeWidth = 22.dp.toPx(),
      )
    }
    Box(
      Modifier
        .size(radiusSize)
        .background(place.copy(alpha = 0.10f), CircleShape)
        .border(1.dp, place.copy(alpha = 0.5f), CircleShape),
    )
    Box(
      Modifier
        .size(28.dp)
        .background(place, CircleShape)
        .border(3.dp, Color.White, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        Icons.Filled.Home,
        contentDescription = null,
        modifier = Modifier.size(14.dp),
        tint = Color(0xFF3D2A00),
      )
    }
  }
}
