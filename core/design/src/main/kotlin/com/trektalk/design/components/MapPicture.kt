package com.trektalk.design.components

import android.content.Context
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter

/** A square piece of the map around a place. Its side is [side] dp long, and [metersPerDp] says how much it shows. */
data class MapSquare(val latitude: Double, val longitude: Double, val metersPerDp: Double, val side: Int)

private const val EARTH_METERS = 40_075_017.0
private const val TILE_DP = 512
private const val PICTURE_WAIT_MILLIS = 10_000L

/** How close the map must be for this square. */
internal fun MapSquare.zoom(): Double =
    log2(EARTH_METERS * cos(latitude * PI / 180) / (TILE_DP * metersPerDp)).coerceIn(0.0, 18.0)

private val kept = LruCache<MapSquare, ImageBitmap>(40)

/** One after the other, because each one is a whole map for a moment. */
private val oneByOne = Mutex()

/**
 * A still picture of the map, or null until it is there. Without signal and without a downloaded area there is none.
 * It has no credits, so whoever shows it must name the source of the map.
 */
@Composable
fun mapPicture(square: MapSquare?): ImageBitmap? {
    if (square == null || LocalInspectionMode.current) return null
    val style = LocalMapStyle.current
    val context = LocalContext.current
    var picture by remember(square) { mutableStateOf(kept.get(square)) }
    LaunchedEffect(square, style) {
        if (picture != null) return@LaunchedEffect
        picture = oneByOne.withLock {
            kept.get(square) ?: withTimeoutOrNull(PICTURE_WAIT_MILLIS) { context.draw(square, style) }
                ?.also { kept.put(square, it) }
        }
    }
    return picture
}

private suspend fun Context.draw(square: MapSquare, style: String): ImageBitmap? =
    suspendCancellableCoroutine { result ->
        val camera = CameraPosition.Builder().target(LatLng(square.latitude, square.longitude))
            .zoom(square.zoom()).build()
        val options = MapSnapshotter.Options(square.side, square.side).withLogo(false)
            .withPixelRatio(resources.displayMetrics.density)
            .withStyleBuilder(Style.Builder().fromUri(style)).withCameraPosition(camera)
        val drawing = MapSnapshotter(this, options)
        result.invokeOnCancellation { drawing.cancel() }
        drawing.start({ if (result.isActive) result.resume(it.bitmap.asImageBitmap()) }) {
            if (result.isActive) result.resume(null)
        }
    }
