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
import androidx.compose.ui.graphics.asAndroidBitmap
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

/**
 * A square piece of the map around a place. Its side is [side] dp long, and [metersPerDp] says how much it shows. If
 * only a strip in its middle is seen, it is as [high] as this, and nothing else is drawn or kept.
 */
data class MapSquare(
    val latitude: Double, val longitude: Double, val metersPerDp: Double, val side: Int, val high: Int = side,
)

/** The square that shows all of an area, and a little around its shorter side. */
fun squareAround(south: Double, west: Double, north: Double, east: Double, side: Int): MapSquare {
    val safeSide = side.coerceAtLeast(1)
    val middle = (south + north) / 2
    val degree = EARTH_METERS / 360
    val meters = maxOf((north - south) * degree, (east - west) * degree * cos(middle * PI / 180), 1.0)
    return MapSquare(middle, (west + east) / 2, meters / safeSide, safeSide)
}

private const val EARTH_METERS = 40_075_017.0
private const val TILE_DP = 512
private const val PICTURE_WAIT_MILLIS = 10_000L

/** How close the map must be for this square. */
internal fun MapSquare.zoom(): Double {
    if (!metersPerDp.isFinite() || metersPerDp <= 0.0) return 0.0
    val lat = latitude.coerceIn(-85.05112878, 85.05112878)
    val raw = log2(EARTH_METERS * cos(lat * PI / 180) / (TILE_DP * metersPerDp))
    return if (raw.isFinite()) raw.coerceIn(0.0, 18.0) else 0.0
}

/** Room for about 35 pictures of History. */
private const val MOST_BYTES = 8 * 1024 * 1024

private data class PictureKey(val square: MapSquare, val style: String)

private val kept = object : LruCache<PictureKey, ImageBitmap>(MOST_BYTES) {
    override fun sizeOf(key: PictureKey, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
}

/** For a phone that needs the memory for something else. What is on the screen stays there. */
fun forgetMapPictures() = kept.evictAll()

/** One after the other, because each one is a whole map for a moment. */
private val oneByOne = Mutex()

/**
 * A still picture of the map, or null until it is there. Without signal and without a downloaded area there is none.
 * It has no credits. The large map that opens from it names the source.
 */
@Composable
fun mapPicture(square: MapSquare?): ImageBitmap? {
    val hasArea = square != null && square.side > 0 && square.high > 0
    if (!hasArea || LocalInspectionMode.current) return null
    val style = LocalMapStyle.current
    val key = PictureKey(square, style)
    val context = LocalContext.current
    var picture by remember(key) { mutableStateOf(kept.get(key)) }
    LaunchedEffect(key) {
        if (picture != null) return@LaunchedEffect
        picture = oneByOne.withLock {
            kept.get(key) ?: withTimeoutOrNull(PICTURE_WAIT_MILLIS) { context.draw(square, style) }
                ?.also { kept.put(key, it) }
        }
    }
    return picture
}

private suspend fun Context.draw(square: MapSquare, style: String): ImageBitmap? =
    suspendCancellableCoroutine { result ->
        val camera = CameraPosition.Builder().target(LatLng(square.latitude, square.longitude))
            .zoom(square.zoom()).build()
        val options = MapSnapshotter.Options(square.side.coerceIn(1, 2048), square.high.coerceIn(1, 2048))
            .withLogo(false)
            .withPixelRatio(resources.displayMetrics.density)
            .withStyleBuilder(Style.Builder().fromUri(style)).withCameraPosition(camera)
        val drawing = MapSnapshotter(this, options)
        result.invokeOnCancellation { drawing.cancel() }
        try {
            drawing.start({ if (result.isActive) result.resume(it.bitmap.asImageBitmap()) }) {
                if (result.isActive) result.resume(null)
            }
        } catch (_: RuntimeException) {
            if (result.isActive) result.resume(null)
        }
    }
