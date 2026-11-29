package com.looks.app.ui.places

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.data.Place
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.SectionLabel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PlacesScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Place) -> Unit,
    onDelete: (Place) -> Unit,
    onTest: (Place) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<Place?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Text("<  Back", fontSize = 13.sp)
                }
                Text(
                    text = "Places",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = onAdd, shape = RoundedCornerShape(12.dp)) {
                    Text("Add place")
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Place alerts are checked on this device. Each member can choose their own place list and alert subset.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))

            when {
                state.placesLoading && state.places.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.height(28.dp))
                    }
                }
                state.placesError != null -> {
                    Text(
                        text = state.placesError,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
                state.places.isEmpty() -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            SectionLabel("No places yet")
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Add home, school or another important place. You can choose your location, a member's fresh location, or long-press the map.",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(state.places, key = { it.id }) { place ->
                            PlaceRow(
                                place = place,
                                onEdit = { onEdit(place) },
                                onTest = { onTest(place) },
                                onDelete = { pendingDelete = place },
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete ${pendingDelete?.name}?") },
            text = { Text("This removes the place and its local geofences.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val place = pendingDelete
                        pendingDelete = null
                        if (place != null) onDelete(place)
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun PlaceRow(
    place: Place,
    onEdit: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = place.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${place.radiusM.roundToInt()} m radius · " +
                            if (place.memberUids.isEmpty()) {
                                "everyone"
                            } else {
                                "${place.memberUids.size} member" +
                                    if (place.memberUids.size == 1) "" else "s"
                            },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.5f, %.5f", place.lat, place.lng),
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = if (place.notifyEnter) "Arrive alerts on" else "Arrive alerts off",
                    fontSize = 10.sp,
                    color = if (place.notifyEnter) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Text(
                    text = if (place.notifyExit) "Leave alerts on" else "Leave alerts off",
                    fontSize = 10.sp,
                    color = if (place.notifyExit) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onTest) {
                    Text("Test alert", fontSize = 11.sp)
                }
                TextButton(onClick = onEdit) {
                    Text("Edit", fontSize = 11.sp)
                }
                TextButton(onClick = onDelete) {
                    Text("Delete", fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
