package com.trektalk.design.components

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.trektalk.design.R
import com.trektalk.design.theme.DrawnMapColors
import com.trektalk.design.theme.Space
import kotlin.math.ceil
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point

private const val PLACE = "place"

/** Near enough to see the paths around it. */
private const val ZOOM = 14.5

/** The mark, from its point upwards. */
private const val MARK = "M0 0C-10 -12 -15 -19 -15 -27A15 15 0 0 1 15 -27C15 -19 10 -12 0 0Z"
private val MarkWidth = 30.dp
private val MarkHeight = 42.dp
private const val MARK_MIDDLE = 27f

/** The mark of a place. Its point is at [at]. */
fun DrawScope.placeMark(at: Offset) = translate(at.x, at.y) {
    scale(density, Offset.Zero) {
        drawPath(PathParser().parsePathString(MARK).toPath(), DrawnMapColors.Mark)
        drawCircle(DrawnMapColors.Path, 5f, Offset(0f, -MARK_MIDDLE))
    }
}

/**
 * One place on the real map, which can be moved, and where this phone is. As long as the map is not there, for example
 * without a signal, the mark stands on a plain ground.
 */
@Composable
fun PlaceMap(latitude: Double, longitude: Double, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.map)
    var ready by remember { mutableStateOf<Pair<MapLibreMap, Style>?>(null) }
    Box(modifier.background(DrawnMapColors.Land).clipToBounds().semantics { contentDescription = description }) {
        val isDrawing = LocalInspectionMode.current
        // The real map cannot be drawn in a preview.
        if (!isDrawing) RealMap(latitude, longitude) { map, style -> ready = map to style }
        MapCredit(ready != null, Modifier.align(Alignment.BottomStart).padding(Space.s))
        if (ready == null) {
            Box(Modifier.fillMaxSize().drawBehind { placeMark(Offset(size.width / 2, size.height / 2)) })
        }
    }
    val context = LocalContext.current
    LaunchedEffect(ready) {
        val (map, style) = ready ?: return@LaunchedEffect
        map.followPhone(context, style, moveCamera = false, moveMillis = 0)
    }
}

@Composable
private fun RealMap(latitude: Double, longitude: Double, onReady: (MapLibreMap, Style) -> Unit) {
    val density = LocalDensity.current.density
    val shown by rememberUpdatedState(onReady)
    // It fades together with its page.
    MapSurface(Modifier.fillMaxSize(), canMove = true) { map, style ->
        map.uiSettings.isRotateGesturesEnabled = false
        map.uiSettings.isTiltGesturesEnabled = false
        map.uiSettings.isLogoEnabled = false
        map.uiSettings.isAttributionEnabled = false
        style.addImage(PLACE, markImage(density))
        style.addSource(GeoJsonSource(PLACE, Point.fromLngLat(longitude, latitude)))
        style.addLayer(
            SymbolLayer(PLACE, PLACE).withProperties(
                iconImage(PLACE), iconAnchor(Property.ICON_ANCHOR_BOTTOM), iconAllowOverlap(true),
                iconIgnorePlacement(true),
            ),
        )
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(latitude, longitude), ZOOM))
        shown(map, style)
    }
}

private fun markImage(density: Float): Bitmap {
    val scale = density.coerceAtLeast(0.1f)
    val wide = ceil(MarkWidth.value * scale).toInt()
    val high = ceil(MarkHeight.value * scale).toInt()
    val image = createBitmap(wide, high)
    CanvasDrawScope().draw(
        Density(scale), LayoutDirection.Ltr, Canvas(image.asImageBitmap()), Size(wide.toFloat(), high.toFloat()),
    ) { placeMark(Offset(size.width / 2, size.height)) }
    return image
}

/** The drawing is as wide as this, and goes on below. */
private const val DRAWN_WIDTH = 270f
private const val HILL = "M0 90C60 60 90 110 150 84S230 40 270 56V260C200 300 90 230 0 280Z"
private const val LOW_HILL = "M0 380C70 340 170 410 270 350V480C180 520 80 450 0 500Z"
private const val RIVER = "M-5 30C60 44 100 20 150 40S230 90 275 84"
private const val PATH = "M40 700C60 560 160 420 130 300S60 180 110 120S200 60 210 -5"

/** Where the point of the mark stands, from the upper edge. */
private const val MARK_AT = 0.76f

/** A map that is only drawn, so it needs no signal. It says that this is a place, but not which one. */
@Composable
fun DrawnMap(modifier: Modifier = Modifier) {
    val parts = remember {
        listOf(HILL, LOW_HILL, RIVER, PATH).map { PathParser().parsePathString(it).toPath() }
    }
    Box(
        modifier.clipToBounds().drawBehind {
            drawRect(DrawnMapColors.Land)
            scale(size.width / DRAWN_WIDTH, Offset.Zero) {
                drawPath(parts[0], DrawnMapColors.Hill)
                drawPath(parts[1], DrawnMapColors.LowHill)
                drawPath(parts[2], DrawnMapColors.River, style = Stroke(9f))
                drawPath(
                    parts[3], DrawnMapColors.Path,
                    style = Stroke(4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))),
                )
            }
            placeMark(Offset(size.width / 2, size.height * MARK_AT))
        },
    )
}
