package com.looks.app.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.looks.app.data.LiveLocation
import com.looks.app.ui.designsystem.LooksAvatar
import com.looks.app.ui.designsystem.LooksAvatarTone
import com.looks.app.ui.designsystem.LooksLiveDot
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.theme.LooksTokens
import com.looks.app.tracking.TrackingState
import com.looks.app.tracking.TrackingStatusMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SOURCE_ID = "members-source"
private const val LAYER_ID = "members-layer"
private const val ACCURACY_SOURCE_ID = "accuracy-source"
private const val ACCURACY_LAYER_ID = "accuracy-layer"
private const val PLACES_SOURCE_ID = "places-source"
private const val PLACES_LAYER_ID = "places-layer"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveMapScreen(
  circleId: String,
  circleName: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  showTopBar: Boolean = true,
  showBack: Boolean = true,
) {
  val context = LocalContext.current
  val appContext = context.applicationContext
  val viewerUid = FirebaseAuth.getInstance().currentUser?.uid
  val vm: LiveMapViewModel = viewModel(
    key = "live-map-$circleId-${viewerUid ?: "anonymous"}",
  ) {
    LiveMapViewModel(circleId, appContext)
  }
  val state by vm.uiState.collectAsStateWithLifecycle()
  val tracking by TrackingState.status.collectAsStateWithLifecycle()

  val scope = rememberCoroutineScope()
  val viewerSession = remember(circleId, viewerUid) {
    viewerUid?.let {
      FirebaseDatabase.getInstance().getReference("viewerSessions/$circleId/$it")
    }
  }

  // Explicit foreground viewer session, refreshed for at most two minutes.
  DisposableEffect(viewerSession) {
    val job = scope.launch {
      while (true) {
        val now = System.currentTimeMillis()
        viewerSession?.setValue(
          mapOf("startedAtMs" to now, "expiresAtMs" to now + 120_000),
        )
        delay(60_000)
      }
    }
    onDispose {
      job.cancel()
      viewerSession?.removeValue()
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions(),
  ) {
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    if (fine || coarse) {
      vm.setSharing(true)
    } else {
      vm.showError("Location permission is required to share your position.")
    }
  }

  val onToggle: (Boolean) -> Unit = { enabled ->
    if (!enabled) {
      vm.setSharing(false)
    } else {
      val fine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
      val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED
      val notifications = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED

      if (fine && coarse && notifications) {
        vm.setSharing(true)
      } else {
        val requested = buildList {
          if (!fine) add(Manifest.permission.ACCESS_FINE_LOCATION)
          if (!coarse) add(Manifest.permission.ACCESS_COARSE_LOCATION)
          if (!notifications) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(requested.toTypedArray())
      }
    }
  }

  val mapView = remember { MapView(context).apply { onCreate(null) } }
  var map by remember { mutableStateOf<MapLibreMap?>(null) }
  var styleReady by remember { mutableStateOf(false) }

  DisposableEffect(mapView) {
    mapView.onStart()
    mapView.onResume()
    onDispose {
      mapView.onPause()
      mapView.onStop()
      mapView.onDestroy()
    }
  }

  LaunchedEffect(mapView) {
    mapView.getMapAsync { mapLibreMap ->
      map = mapLibreMap
      val density = mapView.resources.displayMetrics.density
      mapLibreMap.uiSettings.setAttributionMargins(
        (12 * density).toInt(),
        0,
        0,
        (210 * density).toInt(),
      )
      mapLibreMap.uiSettings.setAttributionEnabled(true)
      mapLibreMap.setStyle(Style.Builder().fromUri("asset://osm_style.json")) { style ->
        style.addSource(
          GeoJsonSource(PLACES_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
        style.addLayer(
          FillLayer(PLACES_LAYER_ID, PLACES_SOURCE_ID).withProperties(
            PropertyFactory.fillColor("#F9A825"),
            PropertyFactory.fillOpacity(0.10f),
            PropertyFactory.fillOutlineColor("#F9A825"),
          ),
        )
        style.addSource(
          GeoJsonSource(ACCURACY_SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
        style.addLayer(
          FillLayer(ACCURACY_LAYER_ID, ACCURACY_SOURCE_ID).withProperties(
            PropertyFactory.fillColor(Expression.get("color")),
            PropertyFactory.fillOpacity(0.12f),
            PropertyFactory.fillOutlineColor(Expression.get("color")),
          ),
        )
        style.addSource(
          GeoJsonSource(SOURCE_ID, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
        style.addLayer(
          CircleLayer(LAYER_ID, SOURCE_ID).withProperties(
            PropertyFactory.circleColor(Expression.get("color")),
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleStrokeWidth(2f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
          ),
        )
        styleReady = true
      }
    }
  }

  val focus = state.members.firstOrNull { it.isSelf }?.location
    ?: state.members.firstOrNull { it.location != null }?.location

  LaunchedEffect(state.members, styleReady) {
    if (!styleReady) return@LaunchedEffect
    val style = map?.style ?: return@LaunchedEffect

    val features = state.members.mapNotNull { member ->
      val location = member.location ?: return@mapNotNull null
      Feature.fromGeometry(Point.fromLngLat(location.lng, location.lat)).apply {
        addStringProperty("color", if (member.isSelf) "#1E88E5" else "#2E7D32")
      }
    }
    style.getSourceAs<GeoJsonSource>(SOURCE_ID)
      ?.setGeoJson(FeatureCollection.fromFeatures(features))

    val accuracyFeatures = state.members.mapNotNull { member ->
      val location = member.location ?: return@mapNotNull null
      Feature.fromGeometry(
        accuracyPolygon(location.lat, location.lng, location.accuracyM.coerceAtLeast(5.0)),
      ).apply {
        addStringProperty("color", if (member.isSelf) "#1E88E5" else "#2E7D32")
      }
    }
    style.getSourceAs<GeoJsonSource>(ACCURACY_SOURCE_ID)
      ?.setGeoJson(FeatureCollection.fromFeatures(accuracyFeatures))
  }

  LaunchedEffect(state.places, styleReady) {
    if (!styleReady) return@LaunchedEffect
    val style = map?.style ?: return@LaunchedEffect
    val features = state.places.map { place ->
      Feature.fromGeometry(accuracyPolygon(place.lat, place.lng, place.radiusM))
    }
    style.getSourceAs<GeoJsonSource>(PLACES_SOURCE_ID)
      ?.setGeoJson(FeatureCollection.fromFeatures(features))
  }

  var centered by rememberSaveable { mutableStateOf(false) }
  var showPlaceDialog by rememberSaveable { mutableStateOf(false) }
  var showSosDialog by rememberSaveable { mutableStateOf(false) }
  var showSharingOptions by rememberSaveable { mutableStateOf(false) }
  var ringTarget by remember { mutableStateOf<MemberLive?>(null) }
  val selfLocation = state.members.firstOrNull { it.isSelf }?.location
  LaunchedEffect(styleReady, focus) {
    if (styleReady && !centered && focus != null) {
      map?.animateCamera(
        CameraUpdateFactory.newLatLngZoom(LatLng(focus.lat, focus.lng), 14.0),
      )
      centered = true
    }
  }

  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    topBar = {
      if (showTopBar) {
        TopAppBar(
          title = { Text(circleName) },
          navigationIcon = {
            if (showBack) {
              TextButton(onClick = onBack) { Text("Back") }
            }
          },
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize(),
      )

      if (state.loading) {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
      }

      Surface(
        modifier = Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .padding(12.dp),
        shape = LooksTokens.CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        border = BorderStroke(
          1.dp,
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = LooksTokens.OutlineAlpha),
        ),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Sharing", style = MaterialTheme.typography.titleMedium)
              Text(
                text = when {
                  !state.sharing -> "Off - you are not sharing"
                  tracking.mode == TrackingStatusMode.INTERRUPTED -> tracking.detail
                  !tracking.running -> "Starting..."
                  else -> tracking.detail
                },
                style = MaterialTheme.typography.bodySmall,
                color = when {
                  tracking.mode == TrackingStatusMode.INTERRUPTED ->
                    MaterialTheme.colorScheme.error
                  state.sharing -> MaterialTheme.colorScheme.primary
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
              )
            }
            Switch(
              checked = state.sharing,
              onCheckedChange = onToggle,
              enabled = !state.busy,
            )
          }
          val error = state.error
          if (error != null) {
            Text(
              text = error,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.error,
            )
          }
          val message = state.message
          if (message != null) {
            Text(
              text = message,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
              onClick = { showPlaceDialog = true },
              enabled = !state.busy && selfLocation != null,
            ) {
              Text("Add place")
            }
            TextButton(
              onClick = { showSharingOptions = true },
              enabled = !state.busy,
            ) {
              Text("Sharing options")
            }
          }
          if (state.sharing && state.expiresAtMs > 0) {
            Text(
              text = "Temporary share until ${formatClock(state.expiresAtMs)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      Surface(
        onClick = {
          focus?.let {
            map?.animateCamera(
              CameraUpdateFactory.newLatLngZoom(LatLng(it.lat, it.lng), 14.0),
            )
          }
        },
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 16.dp, bottom = 282.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Icon(
          Icons.Filled.Place,
          contentDescription = "Recenter",
          modifier = Modifier.padding(12.dp),
        )
      }

      Surface(
        onClick = { showSosDialog = true },
        enabled = !state.busy,
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(end = 16.dp, bottom = 214.dp),
        shape = LooksTokens.CardShape,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
      ) {
        Text(
          "SOS",
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        )
      }

      Text(
        text = "© OpenStreetMap contributors",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
          .align(Alignment.BottomStart)
          .padding(start = 12.dp, bottom = 210.dp)
          .background(
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
            shape = MaterialTheme.shapes.small,
          )
          .padding(horizontal = 6.dp, vertical = 3.dp),
      )

      Surface(
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(12.dp),
        shape = LooksTokens.CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f),
        border = BorderStroke(
          1.dp,
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = LooksTokens.OutlineAlpha),
        ),
      ) {
        Column(
          modifier = Modifier.padding(10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          LooksSectionLabel("Members")
          if (state.members.isEmpty()) {
            Text(
              text = "No members found.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(state.members, key = { it.uid }) { member ->
                MemberCard(
                  member = member,
                  now = state.now,
                  onRing = if (!member.isSelf) {
                    { ringTarget = member }
                  } else {
                    null
                  },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showPlaceDialog) {
    AddPlaceDialog(
      onDismiss = { showPlaceDialog = false },
      onConfirm = { name, radius ->
        showPlaceDialog = false
        vm.addPlace(name, radius)
      },
    )
  }

  ringTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { ringTarget = null },
      title = { Text("Ring ${target.displayName}?") },
      text = {
        Text(
          "Their phone rings for up to 20 seconds if they enabled ringing. " +
            "Do Not Disturb and powered-off phones are not bypassed.",
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            ringTarget = null
            vm.ring(target.uid)
          },
        ) {
          Text("Ring")
        }
      },
      dismissButton = {
        TextButton(onClick = { ringTarget = null }) { Text("Cancel") }
      },
    )
  }

  if (showSosDialog) {
    AlertDialog(
      onDismissRequest = { showSosDialog = false },
      title = { Text("Send SOS?") },
      text = {
        Text(
          "This alerts your circle. It is not a substitute for emergency services; " +
            "call local emergency services if you are in danger.",
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showSosDialog = false
            vm.sendSos()
          },
        ) {
          Text("Send SOS", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showSosDialog = false }) { Text("Cancel") }
      },
    )
  }

  if (showSharingOptions) {
    SharingOptionsDialog(
      state = state,
      onDismiss = { showSharingOptions = false },
      onTemporary = { minutes ->
        showSharingOptions = false
        vm.setTemporaryShare(minutes)
      },
      onStop = {
        showSharingOptions = false
        vm.setSharing(false)
      },
      onHistoryRecord = vm::setHistoryRecording,
      onHistoryVisible = vm::setHistoryVisible,
    )
  }
}

@Composable
private fun MemberCard(
  member: MemberLive,
  now: Long,
  onRing: (() -> Unit)? = null,
) {
  Surface(
    modifier = Modifier.width(200.dp),
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LooksAvatar(
          initials = member.displayName.take(1).uppercase(),
          size = 30.dp,
          tone = if (member.isSelf) LooksAvatarTone.Primary else LooksAvatarTone.Peer,
        )
        Column(Modifier.weight(1f)) {
          Text(
            text = member.displayName + if (member.isSelf) " · you" else "",
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            val location = member.location
            if (location != null) LooksLiveDot()
            Text(
              text = if (location == null) {
                "Not sharing"
              } else {
                ageLabel(((now - location.updatedAtMs) / 1000).coerceAtLeast(0))
              },
              style = MaterialTheme.typography.bodySmall,
              color = if (location != null && (now - location.updatedAtMs) > 120_000) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      val location = member.location
      if (location != null) {
        Text(
          text = "±${location.accuracyM.roundToInt()} m · Battery ${location.batteryPct}%" +
            if (location.charging) " (charging)" else "",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = location.motion,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (location.degraded) {
          Text(
            text = "Power save",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
          )
        }
      }

      if (onRing != null) {
        TextButton(
          onClick = onRing,
          modifier = Modifier.align(Alignment.End),
        ) {
          Text("Ring")
        }
      }
    }
  }
}

private fun ageLabel(seconds: Long): String = when {
  seconds < 10 -> "Updated just now"
  seconds < 60 -> "Updated ${seconds}s ago"
  seconds < 3600 -> "Updated ${seconds / 60}m ago"
  else -> "Updated ${seconds / 3600}h ago"
}

@Composable
private fun SharingOptionsDialog(
  state: LiveMapUiState,
  onDismiss: () -> Unit,
  onTemporary: (Int) -> Unit,
  onStop: () -> Unit,
  onHistoryRecord: (Boolean) -> Unit,
  onHistoryVisible: (Boolean) -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sharing options") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Temporary location sharing", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { onTemporary(15) }) { Text("15 min") }
          OutlinedButton(onClick = { onTemporary(60) }) { Text("1 hour") }
          TextButton(onClick = onStop) { Text("Stop") }
        }
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Record history", style = MaterialTheme.typography.titleSmall)
            Text(
              "One point per 60 s or 75 m while sharing.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.historyRecordEnabled,
            onCheckedChange = onHistoryRecord,
          )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Show history to circle", style = MaterialTheme.typography.titleSmall)
            Text(
              "Members can replay your last 7 days.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = state.historyVisible,
            onCheckedChange = onHistoryVisible,
          )
        }
        Text(
          "History records while live sharing is on. Samples older than 7 days are pruned.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

private fun formatClock(epochMs: Long): String =
  SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))

@Composable
private fun AddPlaceDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, Double) -> Unit,
) {
  var name by rememberSaveable { mutableStateOf("") }
  var radius by rememberSaveable { mutableStateOf("200") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add place") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text("Name") },
          singleLine = true,
        )
        OutlinedTextField(
          value = radius,
          onValueChange = { input -> radius = input.filter { it.isDigit() } },
          label = { Text("Radius (meters)") },
          singleLine = true,
        )
        Text(
          text = "50-1000 m. Enter and exit alerts are enabled.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(name, radius.toDoubleOrNull() ?: 0.0) }) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

private fun accuracyPolygon(lat: Double, lng: Double, radiusMeters: Double): Polygon {
  val ring = (0 until 64).map { index ->
    val angle = 2.0 * Math.PI * index / 64.0
    val dLat = radiusMeters * cos(angle) / 111_320.0
    val dLng = radiusMeters * sin(angle) / (111_320.0 * cos(Math.toRadians(lat)))
    Point.fromLngLat(lng + dLng, lat + dLat)
  }
  return Polygon.fromLngLats(listOf(ring + ring.first()))
}
