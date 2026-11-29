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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looks.app.data.PlaceDraft
import com.looks.app.ui.MainUiState
import com.looks.app.ui.components.AvatarBadge
import com.looks.app.ui.components.SectionLabel
import kotlin.math.roundToInt

@Composable
fun PlaceEditorScreen(
    state: MainUiState,
    darkTheme: Boolean,
    onBack: () -> Unit,
    onSave: (PlaceDraft) -> Unit,
) {
    val existing = state.editingPlace
    val ownLive = state.liveMembers[state.uid]
    val ownTracking = if (state.tracking.lastLat != null && state.tracking.lastLng != null) {
        state.tracking.lastLat to state.tracking.lastLng
    } else {
        null
    }
    val firstFreshMember = state.members.firstNotNullOfOrNull { member ->
        state.liveMembers[member.uid]
            ?.takeIf { it.hasLocation && !it.isStale() }
            ?.let { it.lat to it.lng }
    }
    val initial = existing?.let { it.lat to it.lng }
        ?: ownLive?.takeIf { it.hasLocation && !it.isStale() }?.let { it.lat to it.lng }
        ?: ownTracking
        ?: firstFreshMember

    var name by rememberSaveable(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var latitude by rememberSaveable(existing?.id) {
        mutableFloatStateOf(existing?.lat?.toFloat() ?: (initial?.first ?: 0.0).toFloat())
    }
    var longitude by rememberSaveable(existing?.id) {
        mutableFloatStateOf(existing?.lng?.toFloat() ?: (initial?.second ?: 0.0).toFloat())
    }
    var hasLocation by rememberSaveable(existing?.id) { mutableStateOf(initial != null) }
    var radius by rememberSaveable(existing?.id) {
        mutableFloatStateOf(existing?.radiusM ?: 150f)
    }
    var notifyEnter by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.notifyEnter ?: true)
    }
    var notifyExit by rememberSaveable(existing?.id) {
        mutableStateOf(existing?.notifyExit ?: true)
    }
    var selectedMembers by remember(existing?.id) {
        mutableStateOf(
            existing?.memberUids?.takeIf { it.isNotEmpty() }?.toSet()
                ?: state.members.map { it.uid }.toSet(),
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
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) {
                    Text("<  Back", fontSize = 13.sp)
                }
                Text(
                    text = if (existing == null) "Add place" else "Edit place",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(8.dp))
            SectionLabel("Location source")
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Start from your location, a member's fresh location, or long-press the map.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    val freshOwnLive = ownLive?.takeIf { it.hasLocation && !it.isStale() }
                    val enabled = freshOwnLive != null || ownTracking != null
                    OutlinedButton(
                        onClick = {
                            if (freshOwnLive != null) {
                                latitude = freshOwnLive.lat!!.toFloat()
                                longitude = freshOwnLive.lng!!.toFloat()
                            } else if (ownTracking != null) {
                                latitude = ownTracking.first.toFloat()
                                longitude = ownTracking.second.toFloat()
                            }
                            hasLocation = true
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("My location", fontSize = 11.sp)
                    }
                }
                items(state.members, key = { it.uid }) { member ->
                    val live = state.liveMembers[member.uid]
                    val enabled = live?.let {
                        it.hasLocation && !it.isStale() && member.shareLocation
                    } == true
                    OutlinedButton(
                        onClick = {
                            live?.lat?.let { latitude = it.toFloat() }
                            live?.lng?.let { longitude = it.toFloat() }
                            hasLocation = true
                        },
                        enabled = enabled,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        AvatarBadge(
                            emoji = member.avatarEmoji,
                            colorHex = member.avatarColor,
                            size = 20.dp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (enabled) member.displayName else "${member.displayName} (stale)",
                            fontSize = 11.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            PlaceEditorMap(
                centerLat = latitude.toDouble(),
                centerLng = longitude.toDouble(),
                radiusM = radius,
                darkTheme = darkTheme,
                onLongPress = { lat, lng ->
                    latitude = lat.toFloat()
                    longitude = lng.toFloat()
                    hasLocation = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(284.dp),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (hasLocation) {
                    "Long-press the map to move the pin."
                } else {
                    "Choose a source above or long-press the map."
                },
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 40) name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Place name") },
                placeholder = { Text("Home") },
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Alert radius",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "${radius.roundToInt()} m",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = radius,
                        onValueChange = { radius = it },
                        valueRange = 100f..1000f,
                        steps = 17,
                    )
                    Text(
                        text = "100-1000 m. Android may batch geofence alerts by 1-5 minutes.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Notify when I arrive", fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Switch(checked = notifyEnter, onCheckedChange = { notifyEnter = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Notify when I leave", fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Switch(checked = notifyExit, onCheckedChange = { notifyExit = it })
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Alert members",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(5.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(state.members, key = { it.uid }) { member ->
                    FilterChip(
                        selected = member.uid in selectedMembers,
                        onClick = {
                            selectedMembers = if (member.uid in selectedMembers) {
                                selectedMembers - member.uid
                            } else {
                                selectedMembers + member.uid
                            }
                        },
                        label = { Text(member.displayName, fontSize = 10.sp) },
                    )
                }
            }

            if (state.placeError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = state.placeError,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    onSave(
                        PlaceDraft(
                            placeId = existing?.id,
                            name = name,
                            lat = latitude.toDouble(),
                            lng = longitude.toDouble(),
                            radiusM = radius,
                            notifyEnter = notifyEnter,
                            notifyExit = notifyExit,
                            memberUids = selectedMembers.toList(),
                            existing = existing,
                        ),
                    )
                },
                enabled = hasLocation && name.trim().isNotEmpty() && !state.placeSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = if (state.placeSaving) "Saving..." else "Save place",
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
