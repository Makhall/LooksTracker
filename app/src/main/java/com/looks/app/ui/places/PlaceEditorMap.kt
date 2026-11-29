package com.looks.app.ui.places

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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.cos
import kotlin.math.sin
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

@Composable
fun PlaceEditorMap(
    centerLat: Double,
    centerLng: Double,
    radiusM: Float,
    darkTheme: Boolean,
    onLongPress: (Double, Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnLongPress by rememberUpdatedState(onLongPress)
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
            mapLibre.addOnMapLongClickListener { latLng ->
                currentOnLongPress(latLng.latitude, latLng.longitude)
                true
            }
            mapLibre.setStyle(if (darkTheme) DARK_STYLE else LIGHT_STYLE) { loadedStyle ->
                style = loadedStyle
                configurePlaceStyle(loadedStyle)
            }
        }
    }

    LaunchedEffect(style, centerLat, centerLng, radiusM) {
        val loadedStyle = style ?: return@LaunchedEffect
        updatePlaceSources(loadedStyle, centerLat, centerLng, radiusM)
    }

    LaunchedEffect(map, style, centerLat, centerLng) {
        val mapLibre = map ?: return@LaunchedEffect
        if (centerLat == 0.0 && centerLng == 0.0) return@LaunchedEffect
        mapLibre.moveCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(centerLat, centerLng), 15.0),
        )
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier.fillMaxSize(),
    )
}

private fun configurePlaceStyle(style: Style) {
    if (style.getSource(PLACE_FILL_SOURCE) != null) return
    style.addSource(GeoJsonSource(PLACE_FILL_SOURCE, emptyFeatures()))
    style.addSource(GeoJsonSource(PLACE_LINE_SOURCE, emptyFeatures()))
    style.addSource(GeoJsonSource(PLACE_CENTER_SOURCE, emptyFeatures()))

    style.addLayer(
        FillLayer(PLACE_FILL_LAYER, PLACE_FILL_SOURCE).withProperties(
            PropertyFactory.fillColor("#2F6BFF"),
            PropertyFactory.fillOpacity(0.14f),
        ),
    )
    style.addLayer(
        LineLayer(PLACE_LINE_LAYER, PLACE_LINE_SOURCE).withProperties(
            PropertyFactory.lineColor("#2F6BFF"),
            PropertyFactory.lineWidth(2f),
            PropertyFactory.lineOpacity(0.9f),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        ),
    )
    style.addLayer(
        CircleLayer(PLACE_CENTER_LAYER, PLACE_CENTER_SOURCE).withProperties(
            PropertyFactory.circleColor("#FFFFFF"),
            PropertyFactory.circleRadius(8f),
            PropertyFactory.circleStrokeColor("#2F6BFF"),
            PropertyFactory.circleStrokeWidth(4f),
        ),
    )
}

private fun updatePlaceSources(
    style: Style,
    centerLat: Double,
    centerLng: Double,
    radiusM: Float,
) {
    if (centerLat == 0.0 && centerLng == 0.0) {
        (style.getSourceAs<GeoJsonSource>(PLACE_FILL_SOURCE))
            ?.setGeoJson(emptyFeatures())
        (style.getSourceAs<GeoJsonSource>(PLACE_LINE_SOURCE))
            ?.setGeoJson(emptyFeatures())
        (style.getSourceAs<GeoJsonSource>(PLACE_CENTER_SOURCE))
            ?.setGeoJson(emptyFeatures())
        return
    }

    val ring = radiusRing(centerLat, centerLng, radiusM)
    val polygon = Feature.fromGeometry(Polygon.fromLngLats(listOf(ring)))
    val line = Feature.fromGeometry(LineString.fromLngLats(ring + ring.first()))
    val center = Feature.fromGeometry(Point.fromLngLat(centerLng, centerLat))
    (style.getSourceAs<GeoJsonSource>(PLACE_FILL_SOURCE))
        ?.setGeoJson(FeatureCollection.fromFeatures(arrayOf(polygon)))
    (style.getSourceAs<GeoJsonSource>(PLACE_LINE_SOURCE))
        ?.setGeoJson(FeatureCollection.fromFeatures(arrayOf(line)))
    (style.getSourceAs<GeoJsonSource>(PLACE_CENTER_SOURCE))
        ?.setGeoJson(FeatureCollection.fromFeatures(arrayOf(center)))
}

private fun radiusRing(lat: Double, lng: Double, radiusM: Float): List<Point> {
    val steps = 64
    val latRadians = Math.toRadians(lat)
    val metersPerDegreeLat = 111_320.0
    val metersPerDegreeLng = 111_320.0 * cos(latRadians).coerceAtLeast(0.0001)
    return (0..steps).map { index ->
        val angle = 2.0 * Math.PI * index / steps
        val dLat = radiusM * cos(angle) / metersPerDegreeLat
        val dLng = radiusM * sin(angle) / metersPerDegreeLng
        Point.fromLngLat(lng + dLng, lat + dLat)
    }
}

private fun emptyFeatures(): FeatureCollection =
    FeatureCollection.fromFeatures(emptyArray<Feature>())

private const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val PLACE_FILL_SOURCE = "looks-place-fill-source"
private const val PLACE_FILL_LAYER = "looks-place-fill-layer"
private const val PLACE_LINE_SOURCE = "looks-place-line-source"
private const val PLACE_LINE_LAYER = "looks-place-line-layer"
private const val PLACE_CENTER_SOURCE = "looks-place-center-source"
private const val PLACE_CENTER_LAYER = "looks-place-center-layer"
