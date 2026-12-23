package com.trektalk.design.components

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.trektalk.design.R
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.areAnimationsOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val TRAIL = "trail"
private const val TRAIL_EDGE = "trail-edge"
private const val DRAWN = "trail-drawn"
private const val CHOSEN = "chosen"
private const val CHOSEN_EDGE = "chosen-edge"

private fun trailLine(id: String, source: String, color: Color, width: Float) = LineLayer(id, source).withProperties(
    lineColor(color.toArgb()), lineWidth(width), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
)

private fun chosenPlace(id: String, color: Color, radius: Float) =
    CircleLayer(id, CHOSEN).withProperties(circleColor(color.toArgb()), circleRadius(radius))

/** Closer than this, a short trail fills the map and no streets are visible around it. */
private const val MAX_FIT_ZOOM = 17.0

/**
 * With [followPosition], shows the phone's own position and moves with it. Increase [recenter] to go back to it.
 * Without it, the map zooms to show the whole trail once. With [focus], the map shows that place instead. A [chosen]
 * place on the trail is marked. [drawn] is how much of the trail has its colour, from 0 to 1; the rest is only a white
 * line. [room] stays free around the whole trail. [onShown] is called once the trail is on the map.
 * Android draws a map apart from the rest of the app. One that [canMove] can fade and grow with its page instead.
 */
@Composable
fun TrackMap(
    points: List<MapPoint>,
    followPosition: Boolean,
    modifier: Modifier = Modifier,
    recenter: Int = 0,
    markers: List<MapMarker> = emptyList(),
    onMarker: (Long?) -> Unit = {},
    focus: MapPoint? = null,
    focusZoom: Double = 15.0,
    chosen: MapPoint? = null,
    trail: Color = MapColors.Trail,
    room: MapRoom = MapRoom(),
    drawn: () -> Float = { 1f },
    onShown: () -> Unit = {},
    canMove: Boolean = false,
) = TrackMap(
    points, followPosition, modifier, recenter, markers, onMarker, focus, focusZoom, chosen, trail, room, drawn,
    onShown, canMove, onReady = { },
)

/** Calls [onReady] once the map can be used. */
@Composable
internal fun TrackMap(
    points: List<MapPoint>,
    followPosition: Boolean,
    modifier: Modifier = Modifier,
    recenter: Int = 0,
    markers: List<MapMarker> = emptyList(),
    onMarker: (Long?) -> Unit = {},
    focus: MapPoint? = null,
    focusZoom: Double = 15.0,
    chosen: MapPoint? = null,
    trail: Color = MapColors.Trail,
    room: MapRoom = MapRoom(),
    drawn: () -> Float = { 1f },
    onShown: () -> Unit = {},
    canMove: Boolean = false,
    onReady: (MapLibreMap) -> Unit,
) {
    if (LocalInspectionMode.current) {
        // The real map cannot be drawn in a preview.
        Box(modifier.background(MaterialTheme.colorScheme.surfaceDim))
        LaunchedEffect(Unit) { onShown() }
        return
    }
    // Comes first, because the map library must be set up before the map is made. Otherwise it would not find the
    // downloaded areas.
    val styleUrl = LocalMapStyle.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val hasAnimations by rememberUpdatedState(areAnimationsOn())
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        // Screen readers get our own description and the people. The credits inside can still be reached.
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(canMove)
        MapView(context, options).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var fitted by remember { mutableStateOf(false) }
    var layer by remember { mutableStateOf<MapMarkers?>(null) }
    val tapped by rememberUpdatedState(onMarker)
    val shown by rememberUpdatedState(onShown)

    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        fun pause() {
            if (resumed) mapView.onPause()
            resumed = false
        }
        fun stop() {
            if (started) mapView.onStop()
            started = false
        }
        mapView.onCreate(null)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    mapView.onStart()
                    started = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    mapView.onResume()
                    resumed = true
                }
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
            readyMap.setStyle(styleUrl) { readyStyle ->
                if (disposed) return@setStyle
                readyStyle.addSource(GeoJsonSource(TRAIL))
                readyStyle.addSource(GeoJsonSource(DRAWN))
                readyStyle.addLayer(trailLine(TRAIL_EDGE, TRAIL, MapColors.Edge, width = 9f))
                readyStyle.addLayer(trailLine(DRAWN, DRAWN, trail, width = 5f))
                readyStyle.addSource(GeoJsonSource(CHOSEN))
                readyStyle.addLayer(chosenPlace(CHOSEN_EDGE, MapColors.Edge, radius = 11f))
                readyStyle.addLayer(chosenPlace(CHOSEN, MapColors.Person, radius = 7f))
                val readyMarkers = MapMarkers(readyStyle, density.density, density.fontScale.coerceIn(1f, 1.5f))
                readyMap.addOnMapClickListener { place ->
                    val found = readyMarkers.find(readyMap, place)
                    tapped(found)
                    found != null
                }
                layer = readyMarkers
                style = readyStyle
                onReady(readyMap)
            }
            // What lies over the lower edge must not cover the credits.
            val covered = with(density) { room.covered.roundToPx() }
            readyMap.uiSettings.run {
                setLogoMargins(logoMarginLeft, logoMarginTop, logoMarginRight, logoMarginBottom + covered)
                setAttributionMargins(
                    attributionMarginLeft, attributionMarginTop, attributionMarginRight,
                    attributionMarginBottom + covered,
                )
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

    val description = stringResource(R.string.map)
    val about = markers.map { it.id to stringResource(R.string.about_person, it.name) }
    Box(
        modifier.semantics {
            contentDescription = description
            // A screen reader cannot find people in the picture of the map.
            customActions = about.map { (id, label) ->
                CustomAccessibilityAction(label) {
                    tapped(id)
                    true
                }
            }
        },
    ) { AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize()) }

    LaunchedEffect(map, style, points) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        // A long trek has thousands of points.
        val line = withContext(Dispatchers.Default) {
            LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) })
        }
        val part by lazy { RoutePart(points) }
        readyStyle.getSourceAs<GeoJsonSource>(TRAIL)?.setGeoJson(line)
        if (!followPosition && !fitted && points.isNotEmpty()) {
            fitted = true
            readyMap.showAll(points, room, density)
        }
        shown()
        snapshotFlow(drawn).collect { until ->
            val walked = if (until >= 1f) {
                line
            } else {
                LineString.fromLngLats(part.until(until).map { Point.fromLngLat(it.longitude, it.latitude) })
            }
            readyStyle.getSourceAs<GeoJsonSource>(DRAWN)?.setGeoJson(walked)
        }
    }

    LaunchedEffect(style, chosen) {
        val place = chosen?.let { Feature.fromGeometry(Point.fromLngLat(it.longitude, it.latitude)) }
        style?.getSourceAs<GeoJsonSource>(CHOSEN)?.setGeoJson(FeatureCollection.fromFeatures(listOfNotNull(place)))
    }

    LaunchedEffect(layer, markers) { layer?.show(markers) }

    LaunchedEffect(map, style, followPosition, recenter, focus) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        if (followPosition) {
            readyMap.followPhone(
                context, readyStyle, moveCamera = focus == null, moveMillis = if (hasAnimations) 750L else 0L,
            )
        }
        if (focus != null) {
            val target = LatLng(focus.latitude, focus.longitude)
            val camera = CameraUpdateFactory.newLatLngZoom(target, focusZoom)
            if (hasAnimations) readyMap.animateCamera(camera) else readyMap.moveCamera(camera)
        }
    }
}

private fun MapLibreMap.showAll(points: List<MapPoint>, room: MapRoom, density: Density) {
    val positions = points.map { LatLng(it.latitude, it.longitude) }
    if (positions.distinct().size < 2) {
        moveCamera(CameraUpdateFactory.newLatLngZoom(positions.first(), 15.0))
    } else {
        val bounds = LatLngBounds.Builder().includes(positions).build()
        val top = with(density) { room.top.roundToPx() }
        val covered = with(density) { room.covered.roundToPx() }
        val edges = intArrayOf(ROUTE_EDGE, ROUTE_EDGE + top, ROUTE_EDGE, ROUTE_EDGE + covered)
        val camera = getCameraForLatLngBounds(bounds, edges) ?: return
        val zoom = minOf(camera.zoom, MAX_FIT_ZOOM)
        moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(camera).zoom(zoom).build()))
    }
}

// The caller sets followPosition only after the location permission is granted.
@SuppressLint("MissingPermission")
private suspend fun MapLibreMap.followPhone(
    context: Context, style: Style, moveCamera: Boolean, moveMillis: Long,
) {
    if (!locationComponent.isLocationComponentActivated) {
        locationComponent.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).locationComponentOptions(
                // The own place has the colour of the own route.
                LocationComponentOptions.builder(context).foregroundTintColor(MapColors.Trail.toArgb())
                    .bearingTintColor(MapColors.Trail.toArgb()).accuracyColor(MapColors.Trail.toArgb())
                    .elevation(0f).build(),
            ).build(),
        )
    }
    locationComponent.isLocationComponentEnabled = true
    locationComponent.renderMode = RenderMode.COMPASS
    if (moveCamera) {
        // Without a position there is nothing to zoom to, and the map would stay zoomed out.
        while (locationComponent.lastKnownLocation == null) delay(500)
        locationComponent.setCameraMode(CameraMode.TRACKING, moveMillis, 15.0, null, null, null)
    } else {
        locationComponent.cameraMode = CameraMode.NONE
    }
}
