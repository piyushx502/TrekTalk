package com.trektalk.app.ui

import android.annotation.SuppressLint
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
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.map.STYLE_URL
import com.trektalk.app.squad.Marker
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val TRAIL = "trail"

/** Closer than this, a short trail fills the map and no streets are visible around it. */
private const val MAX_FIT_ZOOM = 17.0

/**
 * With [followPosition], shows the phone's own position and moves with it. Increase [recenter] to go back to it.
 * Without it, the map zooms to show the whole trail once. With [focus], the map shows that place instead.
 */
@Composable
fun TrackMap(
    points: List<TrackPoint>,
    followPosition: Boolean,
    modifier: Modifier = Modifier,
    recenter: Int = 0,
    members: List<Marker> = emptyList(),
    onMember: (Long?) -> Unit = {},
    focus: Place? = null,
    focusZoom: Double = 15.0,
    onReady: (MapLibreMap) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        // Sets up the map library, so that downloaded areas are found.
        (context.applicationContext as TrekTalkApplication).offlineMaps
        MapView(context)
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var fitted by remember { mutableStateOf(false) }
    var markers by remember { mutableStateOf<MemberMarkers?>(null) }
    val tapped by rememberUpdatedState(onMember)

    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        fun pause() { if (resumed) mapView.onPause(); resumed = false }
        fun stop() { if (started) mapView.onStop(); started = false }
        mapView.onCreate(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        var disposed = false
        mapView.getMapAsync { readyMap ->
            if (disposed) return@getMapAsync
            readyMap.cameraPosition = CameraPosition.Builder().target(LatLng(22.0, 79.0)).zoom(3.5).build()
            readyMap.setStyle(STYLE_URL) { readyStyle ->
                if (disposed) return@setStyle
                readyStyle.addSource(GeoJsonSource(TRAIL))
                readyStyle.addLayer(
                    LineLayer(TRAIL, TRAIL).withProperties(
                        lineColor("#D9480F"),
                        lineWidth(5f),
                        lineCap(Property.LINE_CAP_ROUND),
                        lineJoin(Property.LINE_JOIN_ROUND),
                    ),
                )
                val readyMarkers = MemberMarkers(readyStyle, context.resources.displayMetrics.density)
                readyMap.addOnMapClickListener { place ->
                    val found = readyMarkers.find(readyMap, place)
                    tapped(found)
                    found != null
                }
                markers = readyMarkers
                style = readyStyle
                onReady(readyMap)
            }
            map = readyMap
        }
        onDispose {
            disposed = true
            lifecycle.removeObserver(observer)
            pause()
            stop()
            mapView.onDestroy()
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier)

    LaunchedEffect(map, style, points) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        val line = points.map { Point.fromLngLat(it.longitude, it.latitude) }
        readyStyle.getSourceAs<GeoJsonSource>(TRAIL)?.setGeoJson(LineString.fromLngLats(line))
        if (!followPosition && !fitted && points.isNotEmpty()) {
            fitted = true
            readyMap.showAll(points)
        }
    }

    LaunchedEffect(markers, members) { markers?.show(members) }

    LaunchedEffect(map, style, followPosition, recenter, focus) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        if (followPosition) readyMap.followPhone(context, readyStyle, moveCamera = focus == null)
        if (focus != null) {
            readyMap.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(focus.latitude, focus.longitude), focusZoom))
        }
    }
}

private fun MapLibreMap.showAll(points: List<TrackPoint>) {
    val positions = points.map { LatLng(it.latitude, it.longitude) }
    if (positions.distinct().size < 2) {
        moveCamera(CameraUpdateFactory.newLatLngZoom(positions.first(), 15.0))
    } else {
        val bounds = LatLngBounds.Builder().includes(positions).build()
        val camera = getCameraForLatLngBounds(bounds, intArrayOf(80, 80, 80, 80)) ?: return
        val zoom = minOf(camera.zoom, MAX_FIT_ZOOM)
        moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(camera).zoom(zoom).build()))
    }
}

// The caller sets followPosition only after the location permission is granted.
@SuppressLint("MissingPermission")
private suspend fun MapLibreMap.followPhone(context: android.content.Context, style: Style, moveCamera: Boolean) {
    if (!locationComponent.isLocationComponentActivated) {
        locationComponent.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).build(),
        )
    }
    locationComponent.isLocationComponentEnabled = true
    locationComponent.renderMode = RenderMode.COMPASS
    if (moveCamera) {
        // Without a position there is nothing to zoom to, and the map would stay zoomed out.
        while (locationComponent.lastKnownLocation == null) delay(500)
        locationComponent.setCameraMode(CameraMode.TRACKING, 750L, 15.0, null, null, null)
    } else {
        locationComponent.cameraMode = CameraMode.NONE
    }
}
