package com.trektalk.design.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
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
import com.trektalk.design.R
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.areAnimationsOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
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

internal fun trailLine(id: String, source: String, color: Color, width: Float) = LineLayer(id, source).withProperties(
    lineColor(color.toArgb()), lineWidth(width), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
)

/**
 * With [followPosition], shows the phone's own position and moves with it. Increase [recenter] to go back to it. With
 * [focus], the map shows that place instead.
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
) = TrackMap(points, followPosition, modifier, recenter, markers, onMarker, focus, focusZoom, onReady = { })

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
    onReady: (MapLibreMap) -> Unit,
) {
    if (LocalInspectionMode.current) {
        // The real map cannot be drawn in a preview.
        Box(modifier.background(MaterialTheme.colorScheme.surfaceDim))
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val hasAnimations by rememberUpdatedState(areAnimationsOn())
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var layer by remember { mutableStateOf<MapMarkers?>(null) }
    val tapped by rememberUpdatedState(onMarker)
    val readyCallback by rememberUpdatedState(onReady)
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
    ) {
        MapSurface(Modifier.fillMaxSize()) { readyMap, readyStyle ->
            readyStyle.addSource(GeoJsonSource(TRAIL))
            readyStyle.addLayer(trailLine("trail-edge", TRAIL, MapColors.Edge, width = 9f))
            readyStyle.addLayer(trailLine("trail-line", TRAIL, MapColors.Trail, width = 5f))
            val readyMarkers = MapMarkers(readyStyle, density.density, density.fontScale.coerceIn(1f, 1.5f))
            readyMap.addOnMapClickListener { place ->
                val found = readyMarkers.find(readyMap, place)
                tapped(found)
                found != null
            }
            layer = readyMarkers
            map = readyMap
            style = readyStyle
            readyCallback(readyMap)
        }
    }

    LaunchedEffect(style, points) {
        val readyStyle = style ?: return@LaunchedEffect
        // A long trek has thousands of points.
        val line = withContext(Dispatchers.Default) {
            LineString.fromLngLats(points.map { Point.fromLngLat(it.longitude, it.latitude) })
        }
        readyStyle.getSourceAs<GeoJsonSource>(TRAIL)?.setGeoJson(line)
    }

    LaunchedEffect(layer, markers) { layer?.show(markers) }

    LaunchedEffect(map, style, followPosition, recenter, focus, focusZoom) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        if (followPosition) {
            readyMap.followPhone(
                context, readyStyle, moveCamera = focus == null, moveMillis = if (hasAnimations) 750L else 0L,
            )
        } else if (readyMap.locationComponent.isLocationComponentActivated) {
            readyMap.locationComponent.isLocationComponentEnabled = false
        }
        if (focus != null) {
            val target = LatLng(focus.latitude, focus.longitude)
            val camera = CameraUpdateFactory.newLatLngZoom(target, focusZoom)
            if (hasAnimations) readyMap.animateCamera(camera) else readyMap.moveCamera(camera)
        }
    }

    DisposableEffect(map) {
        val readyMap = map
        onDispose {
            if (readyMap != null && readyMap.locationComponent.isLocationComponentActivated) {
                readyMap.locationComponent.isLocationComponentEnabled = false
            }
        }
    }
}

// Guarded by a runtime check in case permission was revoked before state updated.
@SuppressLint("MissingPermission")
internal suspend fun MapLibreMap.followPhone(
    context: Context, style: Style, moveCamera: Boolean, moveMillis: Long,
) {
    val hasLocation = context.hasPreciseLocation() || context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (!hasLocation) return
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
