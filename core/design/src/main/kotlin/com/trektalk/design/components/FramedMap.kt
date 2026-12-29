package com.trektalk.design.components

import android.graphics.PointF
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.Space
import org.maplibre.android.maps.MapLibreMap

private val FRAME_INSET = 24.dp

data class FrameBounds(val south: Double, val west: Double, val north: Double, val east: Double)

/**
 * A map with a frame, to choose an area. [onBounds] gets what is inside the frame each time the map or its size
 * changes, or null while that is not known. The map begins at the first [start] that is known.
 */
@Composable
fun FramedMap(start: MapPoint?, onBounds: (FrameBounds?) -> Unit, modifier: Modifier = Modifier) {
    // Only the first one counts, or the map would jump away while an area is being chosen.
    var firstPlace by remember { mutableStateOf(start) }
    LaunchedEffect(start) { if (firstPlace == null && start != null) firstPlace = start }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val changed by rememberUpdatedState(onBounds)
    val inset = with(LocalDensity.current) { FRAME_INSET.toPx() }

    DisposableEffect(map) {
        val readyMap = map ?: return@DisposableEffect onDispose {}
        // The frame must not be tilted or turned, because an area is always a straight rectangle.
        readyMap.uiSettings.isRotateGesturesEnabled = false
        readyMap.uiSettings.isTiltGesturesEnabled = false
        onDispose {}
    }

    DisposableEffect(map, size, inset) {
        val readyMap = map ?: return@DisposableEffect onDispose {}
        val update = MapLibreMap.OnCameraIdleListener { changed(readyMap.frame(size, inset)) }
        readyMap.addOnCameraIdleListener(update)
        update.onCameraIdle()
        onDispose { readyMap.removeOnCameraIdleListener(update) }
    }

    Box(modifier.onSizeChanged { size = it }) {
        TrackMap(
            points = emptyList(), followPosition = false, focus = firstPlace, focusZoom = 11.0, onReady = { map = it },
            // Inside the frame, or its line would run through the sign that names the source.
            modifier = Modifier.fillMaxSize(), creditEdge = FRAME_INSET + Space.m,
        )
        // The white line around the green one keeps the frame visible on woods. It is drawn first, or it would hide it.
        Box(Modifier.fillMaxSize().appearsSoftly()) {
            Box(Modifier.fillMaxSize().padding(FRAME_INSET - 2.dp).border(7.dp, MapColors.Edge))
            Box(Modifier.fillMaxSize().padding(FRAME_INSET).border(3.dp, MapColors.Frame))
        }
    }
}

private fun MapLibreMap.frame(size: IntSize, inset: Float): FrameBounds? {
    if (size.width <= 2 * inset || size.height <= 2 * inset) return null
    val topLeft = projection.fromScreenLocation(PointF(inset, inset))
    val bottomRight = projection.fromScreenLocation(PointF(size.width - inset, size.height - inset))
    if (bottomRight.longitude <= topLeft.longitude || topLeft.latitude <= bottomRight.latitude) return null
    return FrameBounds(bottomRight.latitude, topLeft.longitude, topLeft.latitude, bottomRight.longitude)
}
