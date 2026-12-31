package com.trektalk.design.components

import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.*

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

    // In this order, so that the map is paused before it is stopped, and stopped before it is destroyed.
    LifecycleStartEffect(mapView) {
        mapView.onStart()
        onStopOrDispose { mapView.onStop() }
    }
    LifecycleResumeEffect(mapView) {
        mapView.onResume()
        onPauseOrDispose { mapView.onPause() }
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

/** North stays at the top, and nothing but the map is drawn. The page itself names the source. */
internal fun MapLibreMap.keepPlain() = uiSettings.run {
    isLogoEnabled = false
    isAttributionEnabled = false
    isRotateGesturesEnabled = false
    isTiltGesturesEnabled = false
}
