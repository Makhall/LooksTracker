package com.looks.app.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.auth.FirebaseAuth
import com.looks.app.ui.designsystem.LooksCard
import com.looks.app.ui.theme.LooksTokens
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val LINE_SOURCE = "history-line-source"
private const val LINE_LAYER = "history-line-layer"
private const val POINT_SOURCE = "history-point-source"
private const val POINT_LAYER = "history-point-layer"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
  circleId: String,
  circleName: String,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val uid = FirebaseAuth.getInstance().currentUser?.uid
  val vm: HistoryViewModel = viewModel(
    key = "history-$circleId-${uid ?: "anonymous"}",
  ) {
    HistoryViewModel(circleId)
  }
  val state by vm.uiState.collectAsStateWithLifecycle()
  var showDelete by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = { Text("History") },
        navigationIcon = { TextButton(onClick = onBack) { Text("Back") } },
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(padding)
        .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LazyRow(
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(state.members, key = { it.uid }) { member ->
          FilterChip(
            selected = state.selectedUid == member.uid,
            onClick = { vm.selectMember(member.uid) },
            label = {
              Text(if (member.uid == state.myUid) "You" else member.displayName)
            },
          )
        }
      }

      LazyRow(
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(state.days, key = { it.key }) { day ->
          FilterChip(
            selected = state.selectedDay == day.key,
            onClick = { vm.selectDay(day.key) },
            label = { Text(day.label) },
          )
        }
      }

      LooksCard(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${"%.2f".format(state.distanceMeters / 1000.0)} km",
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = "${state.samples.size} samples · GPS trace",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (state.selectedUid == state.myUid) {
            TextButton(onClick = { showDelete = true }, enabled = !state.busy) {
              Text("Delete day", color = MaterialTheme.colorScheme.error)
            }
          }
        }
      }

      state.error?.let {
        Text(
          text = it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
        )
      }
      state.message?.let {
        Text(
          text = it,
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.bodySmall,
        )
      }

      Surface(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth(),
        shape = LooksTokens.CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
          1.dp,
          MaterialTheme.colorScheme.outlineVariant.copy(alpha = LooksTokens.OutlineAlpha),
        ),
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          HistoryMap(state)
          if (state.loading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
          }
          if (!state.loading && state.samples.isEmpty() && state.error == null) {
            Text(
              text = "No samples for this day.",
              modifier = Modifier.align(Alignment.Center),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Text(
        text = "© OpenStreetMap contributors · Straight-line GPS trace, not road " +
          "distance. Gaps over 5 minutes are not connected.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.outline,
      )
    }
  }

  if (showDelete) {
    AlertDialog(
      onDismissRequest = { showDelete = false },
      title = { Text("Delete this day?") },
      text = {
        Text(
          "This removes your GPS samples for the selected day. It cannot be undone.",
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showDelete = false
            vm.deleteSelectedDay()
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
private fun HistoryMap(state: HistoryUiState) {
  val context = LocalContext.current
  val mapView = remember { MapView(context).apply { onCreate(null) } }
  var map by remember { mutableStateOf<MapLibreMap?>(null) }
  var styleReady by remember { mutableStateOf(false) }
  var fittedKey by remember { mutableStateOf<String?>(null) }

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
      mapLibreMap.setStyle(Style.Builder().fromUri("asset://osm_style.json")) { style ->
        style.addSource(
          GeoJsonSource(LINE_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
        style.addLayer(
          LineLayer(LINE_LAYER, LINE_SOURCE).withProperties(
            PropertyFactory.lineColor("#1E88E5"),
            PropertyFactory.lineWidth(4f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
          ),
        )
        style.addSource(
          GeoJsonSource(POINT_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())),
        )
        style.addLayer(
          CircleLayer(POINT_LAYER, POINT_SOURCE).withProperties(
            PropertyFactory.circleColor(Expression.get("color")),
            PropertyFactory.circleRadius(7f),
            PropertyFactory.circleStrokeWidth(2f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
          ),
        )
        styleReady = true
      }
    }
  }

  LaunchedEffect(state.segments, state.samples, styleReady) {
    if (!styleReady) return@LaunchedEffect
    val style = map?.style ?: return@LaunchedEffect

    val lines = state.segments.filter { it.size >= 2 }.map { segment ->
      Feature.fromGeometry(
        LineString.fromLngLats(segment.map { Point.fromLngLat(it.lng, it.lat) }),
      )
    }
    style.getSourceAs<GeoJsonSource>(LINE_SOURCE)
      ?.setGeoJson(FeatureCollection.fromFeatures(lines))

    val points = buildList {
      state.samples.firstOrNull()?.let { first ->
        add(
          Feature.fromGeometry(Point.fromLngLat(first.lng, first.lat)).apply {
            addStringProperty("color", "#2E7D32")
          },
        )
      }
      if (state.samples.size > 1) {
        state.samples.lastOrNull()?.let { last ->
          add(
            Feature.fromGeometry(Point.fromLngLat(last.lng, last.lat)).apply {
              addStringProperty("color", "#E53935")
            },
          )
        }
      }
    }
    style.getSourceAs<GeoJsonSource>(POINT_SOURCE)
      ?.setGeoJson(FeatureCollection.fromFeatures(points))
  }

  LaunchedEffect(state.samples, styleReady, state.selectedUid, state.selectedDay) {
    if (!styleReady || state.samples.isEmpty()) return@LaunchedEffect
    val key = "${state.selectedUid}-${state.selectedDay}"
    if (fittedKey == key) return@LaunchedEffect

    if (state.samples.size == 1) {
      val sample = state.samples.first()
      map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(sample.lat, sample.lng), 16.0))
    } else {
      val builder = LatLngBounds.Builder()
      state.samples.forEach { builder.include(LatLng(it.lat, it.lng)) }
      map?.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 80))
    }
    fittedKey = key
  }

  AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
}
