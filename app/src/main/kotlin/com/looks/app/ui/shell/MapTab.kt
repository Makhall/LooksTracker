package com.looks.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looks.app.data.CircleSummary
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksButtonVariant
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.map.LiveMapScreen
import com.looks.app.ui.map.MemberLive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapTab(
  viewModel: MapTabViewModel,
  onOpenCircles: () -> Unit,
  onAddPlace: (String, Double, Double) -> Unit,
  onOpenMember: (CircleSummary, MemberLive) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      TopAppBar(
        title = {
          val selected = state.selected
          if (selected != null) {
            CirclePicker(
              circles = state.circles,
              selected = selected,
              onSelect = viewModel::select,
            )
          } else {
            Text("Map")
          }
        },
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.Center,
    ) {
      when {
        state.loading -> CircularProgressIndicator()
        state.error != null -> MapError(state.error!!, onOpenCircles)
        state.circles.isEmpty() -> EmptyMapState(onOpenCircles)
        state.selected != null -> LiveMapScreen(
          circleId = state.selected!!.id,
          circleName = state.selected!!.name,
          onBack = {},
          showTopBar = false,
          showBack = false,
          onAddPlace = { lat, lng ->
            state.selected?.let { circle -> onAddPlace(circle.id, lat, lng) }
          },
          onOpenMember = { member ->
            state.selected?.let { circle -> onOpenMember(circle, member) }
          },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun CirclePicker(
  circles: List<CircleSummary>,
  selected: CircleSummary,
  onSelect: (CircleSummary) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    TextButton(
      onClick = { expanded = true },
      colors = ButtonDefaults.textButtonColors(
        contentColor = MaterialTheme.colorScheme.onSurface,
      ),
    ) {
      Text(selected.name)
      Spacer(Modifier.size(4.dp))
      Icon(
        Icons.Filled.KeyboardArrowDown,
        contentDescription = "Choose circle",
        modifier = Modifier.size(18.dp),
      )
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      circles.forEach { circle ->
        DropdownMenuItem(
          text = { Text(circle.name) },
          onClick = {
            expanded = false
            onSelect(circle)
          },
          trailingIcon = {
            if (circle.id == selected.id) {
              Text(
                "Current",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          },
        )
      }
    }
  }
}

@Composable
private fun EmptyMapState(onOpenCircles: () -> Unit) {
  Column(
    modifier = Modifier.padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    LooksCard(modifier = Modifier.fillMaxWidth()) {
      Column(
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
            Icons.Filled.Place,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
          )
        }
        Text("No circle selected", style = MaterialTheme.typography.titleMedium)
        Text(
          "Create or join a circle to see live locations.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        LooksButton(
          text = "Open Circles",
          onClick = onOpenCircles,
          modifier = Modifier.fillMaxWidth(),
          variant = LooksButtonVariant.Primary,
        )
      }
    }
  }
}

@Composable
private fun MapError(message: String, onOpenCircles: () -> Unit) {
  Column(
    modifier = Modifier.padding(20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.error,
      textAlign = TextAlign.Center,
    )
    LooksButton(
      text = "Open Circles",
      onClick = onOpenCircles,
      variant = LooksButtonVariant.Outlined,
    )
  }
}
