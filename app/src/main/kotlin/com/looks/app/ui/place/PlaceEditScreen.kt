package com.looks.app.ui.place

import android.location.Geocoder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.looks.app.data.Place
import com.looks.app.data.WorkerClient
import com.looks.app.ui.designsystem.LooksButton
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.designsystem.LooksSectionLabel
import com.looks.app.ui.designsystem.LooksStatusPill
import com.looks.app.ui.designsystem.LooksStatusRow
import com.looks.app.ui.designsystem.LooksStatusTone
import com.looks.app.ui.designsystem.LooksTextField
import com.looks.app.ui.map.OpenFreeMapStyles
import com.looks.app.ui.theme.LocalLooksExtendedColors
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import kotlin.math.sin

private const val PLACE_RADIUS_SOURCE = "place-radius-source"
private const val PLACE_RADIUS_LAYER = "place-radius-layer"
private const val PLACE_POINT_SOURCE = "place-point-source"
private const val PLACE_POINT_LAYER = "place-point-layer"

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
  val viewModel: PlaceEditViewModel = viewModel(
    key = "place-edit-$circleId",
  ) {
    PlaceEditViewModel(circleId)
  }
  val members by viewModel.members.collectAsStateWithLifecycle()
  var selectedLat by remember(initial?.id) { mutableStateOf(lat) }
  var selectedLng by remember(initial?.id) { mutableStateOf(lng) }
  var pickedMember by remember { mutableStateOf<String?>(null) }
  var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
  var radius by remember(initial) { mutableStateOf(initial?.radiusM?.toFloat() ?: 200f) }
  var address by remember { mutableStateOf<String?>(null) }
  var saving by remember { mutableStateOf(false) }
  var deleting by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  var showDelete by remember { mutableStateOf(false) }

  LaunchedEffect(selectedLat, selectedLng) {
    address = withContext(Dispatchers.IO) {
      runCatching {
        if (!Geocoder.isPresent()) return@runCatching null
        Geocoder(context, Locale.getDefault())
          .getFromLocation(selectedLat, selectedLng, 1)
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
          lat = selectedLat,
          lng = selectedLng,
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

  val otherMembers = members.filter { it.uid != viewModel.selfUid }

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
        .padding(innerPadding),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 12.dp),
      ) {
        PlaceMapEditor(
          lat = selectedLat,
          lng = selectedLng,
          radiusM = radius,
          onPick = { latPick, lngPick ->
            selectedLat = latPick
            selectedLng = lngPick
            pickedMember = null
          },
          modifier = Modifier
            .fillMaxWidth()
            .height(250.dp),
        )
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        LooksCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            Modifier
              .size(32.dp)
              .clip(CircleShape)
              .background(LocalLooksExtendedColors.current.placeContainer),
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
              "${"%.5f".format(selectedLat)}, ${"%.5f".format(selectedLng)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (pickedMember != null) {
              Text(
                "Using ${pickedMember}'s location",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      LooksSectionLabel("Use a member's location")
      LooksCard(modifier = Modifier.fillMaxWidth()) {
        if (otherMembers.isEmpty()) {
          Text(
            "No other member is sharing a live location right now.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(otherMembers, key = { it.uid }) { member ->
              FilterChip(
                selected = pickedMember == member.displayName,
                onClick = {
                  selectedLat = member.lat
                  selectedLng = member.lng
                  pickedMember = member.displayName
                },
                label = { Text(member.displayName) },
              )
            }
          }
          Spacer(Modifier.height(4.dp))
          Text(
            "Captures their location at this moment. Long-press the map to move the pin.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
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
private fun PlaceMapEditor(
  lat: Double,
  lng: Double,
  radiusM: Float,
  onPick: (Double, Double) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val darkMap = MaterialTheme.colorScheme.surface.luminance() < 0.5f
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
        (12 * density).toInt(),
      )
      mapLibreMap.uiSettings.setAttributionEnabled(true)
    }
  }

  LaunchedEffect(map, darkMap) {
    val mapLibreMap = map ?: return@LaunchedEffect
    styleReady = false
    mapLibreMap.setStyle(
      Style.Builder().fromUri(OpenFreeMapStyles.forDarkMode(darkMap)),
    ) { style ->
      style.addSource(
        GeoJsonSource(PLACE_RADIUS_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())),
      )
      style.addLayer(
        FillLayer(PLACE_RADIUS_LAYER, PLACE_RADIUS_SOURCE).withProperties(
          PropertyFactory.fillColor("#F9A825"),
          PropertyFactory.fillOpacity(0.13f),
          PropertyFactory.fillOutlineColor("#F9A825"),
        ),
      )
      style.addSource(
        GeoJsonSource(PLACE_POINT_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())),
      )
      style.addLayer(
        CircleLayer(PLACE_POINT_LAYER, PLACE_POINT_SOURCE).withProperties(
          PropertyFactory.circleColor("#F9A825"),
          PropertyFactory.circleRadius(9f),
          PropertyFactory.circleStrokeWidth(2f),
          PropertyFactory.circleStrokeColor("#FFFFFF"),
        ),
      )
      styleReady = true
    }
  }

  DisposableEffect(map, styleReady) {
    val mapLibreMap = map
    if (mapLibreMap == null || !styleReady) {
      onDispose { }
    } else {
      val listener = MapLibreMap.OnMapLongClickListener { latLng ->
        onPick(latLng.latitude, latLng.longitude)
        true
      }
      mapLibreMap.addOnMapLongClickListener(listener)
      onDispose { mapLibreMap.removeOnMapLongClickListener(listener) }
    }
  }

  LaunchedEffect(styleReady, lat, lng, radiusM) {
    if (!styleReady) return@LaunchedEffect
    val style = map?.style ?: return@LaunchedEffect
    style.getSourceAs<GeoJsonSource>(PLACE_RADIUS_SOURCE)
      ?.setGeoJson(
        FeatureCollection.fromFeatures(
          listOf(Feature.fromGeometry(placePolygon(lat, lng, radiusM.toDouble()))),
        ),
      )
    style.getSourceAs<GeoJsonSource>(PLACE_POINT_SOURCE)
      ?.setGeoJson(FeatureCollection.fromFeatures(listOf(Feature.fromGeometry(Point.fromLngLat(lng, lat)))))
  }

  LaunchedEffect(styleReady, lat, lng) {
    if (!styleReady) return@LaunchedEffect
    map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lng), 16.0))
  }

  Box(
    modifier = modifier,
  ) {
    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
    Icon(
      Icons.Filled.Home,
      contentDescription = "Selected place",
      modifier = Modifier
        .align(Alignment.Center)
        .size(30.dp),
      tint = LocalLooksExtendedColors.current.place,
    )
    Surface(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(10.dp),
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
    ) {
      Text(
        "Long-press the map to move the pin",
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    val maskColor = MaterialTheme.colorScheme.surface
    Canvas(Modifier.matchParentSize()) {
      val radius = 20.dp.toPx()
      val mask = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(Rect(0f, 0f, size.width, size.height))
        addRoundRect(
          RoundRect(
            rect = Rect(0f, 0f, size.width, size.height),
            cornerRadius = CornerRadius(radius),
          ),
        )
      }
      drawPath(mask, maskColor)
    }
  }
}

private fun placePolygon(lat: Double, lng: Double, radiusMeters: Double): Polygon {
  val ring = (0 until 64).map { index ->
    val angle = 2.0 * Math.PI * index / 64.0
    val dLat = radiusMeters * cos(angle) / 111_320.0
    val dLng = radiusMeters * sin(angle) / (111_320.0 * kotlin.math.cos(Math.toRadians(lat)))
    Point.fromLngLat(lng + dLng, lat + dLat)
  }
  return Polygon.fromLngLats(listOf(ring + ring.first()))
}
