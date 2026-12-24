package com.trektalk.design.components

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

/**
 * An empty map that lives as long as its screen. [onStyle] is called once, when things can be drawn on it. Android
 * draws a map apart from the rest of the app. One that [canMove] can fade and grow with its page instead.
 */
@Composable
internal fun MapSurface(
    modifier: Modifier = Modifier, canMove: Boolean = false, onStyle: (MapLibreMap, Style) -> Unit,
) {
    // Comes first, because the map library must be set up before the map is made. Otherwise it would not find the
    // downloaded areas.
    val styleUrl = LocalMapStyle.current
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val mapView = remember {
        // Screen readers get our own description and the people. The credits inside can still be reached.
        val options = MapLibreMapOptions.createFromAttributes(context).textureMode(canMove)
        MapView(context, options).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
    }
    val ready by rememberUpdatedState(onStyle)

    DisposableEffect(mapView) {
        mapView.onCreate(null)
        onDispose { mapView.onDestroy() }
    }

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
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
            started = true
        }
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
            resumed = true
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    if (!started) mapView.onStart()
                    started = true
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!resumed) mapView.onResume()
                    resumed = true
                }
                Lifecycle.Event.ON_PAUSE -> pause()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            pause()
            stop()
        }
    }

    DisposableEffect(mapView, styleUrl) {
        var disposed = false
        mapView.getMapAsync { map ->
            if (disposed) return@getMapAsync
            map.cameraPosition = CameraPosition.Builder().target(LatLng(22.0, 79.0)).zoom(3.5).build()
            map.setStyle(styleUrl) { style -> if (!disposed) ready(map, style) }
        }
        onDispose { disposed = true }
    }
    AndroidView(factory = { mapView }, modifier = modifier)
}
