package com.looks.app.ui.history

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.looks.app.data.HistoryPoint
import com.looks.app.data.HistorySegment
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

@Composable
fun HistoryMap(
    points: List<HistoryPoint>,
    segments: List<HistorySegment>,
    selectedPoint: HistoryPoint?,
    darkTheme: Boolean,
    onSelectPoint: (HistoryPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentPoints by rememberUpdatedState(points)
    val currentOnSelectPoint by rememberUpdatedState(onSelectPoint)
    val mapView = remember { MapView(context).apply { onCreate(null) } }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    DisposableEffect(mapView, lifecycle) {
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!destroyed) mapView.onStart()
                Lifecycle.Event.ON_RESUME -> if (!destroyed) mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> if (!destroyed) mapView.onPause()
                Lifecycle.Event.ON_STOP -> if (!destroyed) mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    if (!destroyed) {
                        destroyed = true
                        mapView.onDestroy()
                    }
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        when {
            lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) -> {
                mapView.onStart()
                mapView.onResume()
            }
            lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> mapView.onStart()
        }
        onDispose {
            lifecycle.removeObserver(observer)
            if (!destroyed) {
                mapView.onDestroy()
                destroyed = true
            }
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { mapLibre ->
            map = mapLibre
            mapLibre.uiSettings.isAttributionEnabled = true
            mapLibre.addOnMapClickListener { latLng ->
                val tap = mapLibre.projection.toScreenLocation(latLng)
                val nearest = currentPoints.minByOrNull { point ->
                    val screen = mapLibre.projection.toScreenLocation(
                        LatLng(point.lat, point.lng),
                    )
                    (screen.x - tap.x) * (screen.x - tap.x) +
                        (screen.y - tap.y) * (screen.y - tap.y)
                }
                if (nearest == null) {
                    false
                } else {
                    val screen = mapLibre.projection.toScreenLocation(
                        LatLng(nearest.lat, nearest.lng),
                    )
                    val radius = with(density) { 44.dp.toPx() }
                    val dx = screen.x - tap.x
                    val dy = screen.y - tap.y
                    if (dx * dx + dy * dy <= radius * radius) {
                        currentOnSelectPoint(nearest)
                        true
                    } else {
                        false
                    }
                }
            }
            mapLibre.setStyle(if (darkTheme) DARK_STYLE else LIGHT_STYLE) { loadedStyle ->
                style = loadedStyle
                configureHistoryStyle(loadedStyle)
            }
        }
    }

    LaunchedEffect(style, points, segments) {
        val loadedStyle = style ?: return@LaunchedEffect
        updateHistorySources(loadedStyle, points, segments)
    }

    LaunchedEffect(style, points, selectedPoint) {
        val loadedStyle = style ?: return@LaunchedEffect
        val selected = selectedPoint?.let { point ->
            FeatureCollection.fromFeatures(
                arrayOf(
                    Feature.fromGeometry(
                        Point.fromLngLat(point.lng, point.lat),
                    ),
                ),
            )
        } ?: FeatureCollection.fromFeatures(emptyArray())
        (loadedStyle.getSourceAs<GeoJsonSource>(SELECTED_SOURCE))?.setGeoJson(selected)
    }

    LaunchedEffect(map, style, points) {
        val mapLibre = map ?: return@LaunchedEffect
        if (points.isEmpty()) return@LaunchedEffect
        if (points.size == 1) {
            val point = points.first()
            mapLibre.moveCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(point.lat, point.lng),
                    15.0,
                ),
            )
        } else {
            val builder = LatLngBounds.Builder()
            points.forEach { builder.include(LatLng(it.lat, it.lng)) }
            mapLibre.moveCamera(
                CameraUpdateFactory.newLatLngBounds(builder.build(), 72),
            )
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.fillMaxSize(),
    )
}

private fun configureHistoryStyle(style: Style) {
    if (style.getSource(TRAIL_SOURCE) != null) return
    style.addSource(GeoJsonSource(TRAIL_SOURCE, emptyFeatureCollection()))
    style.addSource(GeoJsonSource(MARKERS_SOURCE, emptyFeatureCollection()))
    style.addSource(GeoJsonSource(SELECTED_SOURCE, emptyFeatureCollection()))

    style.addLayer(
        LineLayer(TRAIL_LAYER, TRAIL_SOURCE).withProperties(
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            PropertyFactory.lineColor("#2F6BFF"),
            PropertyFactory.lineWidth(4f),
            PropertyFactory.lineOpacity(0.85f),
        ),
    )
    style.addLayer(
        CircleLayer(MARKERS_LAYER, MARKERS_SOURCE).withProperties(
            PropertyFactory.circleColor(Expression.get("color")),
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(2.5f),
        ),
    )
    style.addLayer(
        CircleLayer(SELECTED_LAYER, SELECTED_SOURCE).withProperties(
            PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleRadius(6f),
            PropertyFactory.circleStrokeColor("#2F6BFF"),
            PropertyFactory.circleStrokeWidth(4f),
        ),
    )
}

private fun updateHistorySources(
    style: Style,
    points: List<HistoryPoint>,
    segments: List<HistorySegment>,
) {
    val lines = segments.mapNotNull { segment ->
        if (segment.points.size < 2) return@mapNotNull null
        Feature.fromGeometry(
            LineString.fromLngLats(
                segment.points.map { Point.fromLngLat(it.lng, it.lat) },
            ),
        )
    }
    (style.getSourceAs<GeoJsonSource>(TRAIL_SOURCE))
        ?.setGeoJson(FeatureCollection.fromFeatures(lines.toTypedArray()))

    val markers = mutableListOf<Feature>()
    points.firstOrNull()?.let { first ->
        markers += Feature.fromGeometry(Point.fromLngLat(first.lng, first.lat)).apply {
            addStringProperty("color", "#12B76A")
        }
    }
    segments.filter { it.kind == com.looks.app.data.HistorySegmentKind.Stop }
        .forEach { stop ->
            markers += Feature.fromGeometry(
                Point.fromLngLat(stop.representative.lng, stop.representative.lat),
            ).apply {
                addStringProperty("color", "#F79009")
            }
        }
    points.lastOrNull()?.takeIf { points.size > 1 }?.let { last ->
        markers += Feature.fromGeometry(Point.fromLngLat(last.lng, last.lat)).apply {
            addStringProperty("color", "#F04438")
        }
    }
    (style.getSourceAs<GeoJsonSource>(MARKERS_SOURCE))
        ?.setGeoJson(FeatureCollection.fromFeatures(markers.toTypedArray()))
}

private fun emptyFeatureCollection(): FeatureCollection =
    FeatureCollection.fromFeatures(emptyArray<Feature>())

private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val TRAIL_SOURCE = "looks-history-trail-source"
private const val TRAIL_LAYER = "looks-history-trail-layer"
private const val MARKERS_SOURCE = "looks-history-markers-source"
private const val MARKERS_LAYER = "looks-history-markers-layer"
private const val SELECTED_SOURCE = "looks-history-selected-source"
private const val SELECTED_LAYER = "looks-history-selected-layer"
