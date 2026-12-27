package com.trektalk.design.components

import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.trektalk.design.R
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.areAnimationsOn
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.sinh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

private const val EDGE = "route-edge"
private const val PALE = "route-pale"
private const val PIECES = "route-pieces"
private const val COLOR = "color"

/** So long the map takes for most of its way. Following a finger, it must not fall behind. */
private const val CALM_MILLIS = 420.0
private const val FOLLOW_MILLIS = 150.0

/** After a pause, the first step must not be a leap. */
private const val LONGEST_FRAME_MILLIS = 40.0

/**
 * The map of a finished [route] with its signs. [look] is read in every frame in which something moves, so the page
 * itself is not worked out again. The map moves to what it should show, unless a finger has moved it. Then it stays
 * until something else should be shown. [onTap] is a tap on the map, and [onShown] is called once the route can be
 * seen. The sign that names the source stands at the right, or at the left with [isSourceAtStart].
 */
@Composable
fun RouteMap(
    route: RouteOnMap, look: () -> RouteLook, modifier: Modifier = Modifier, isSourceAtStart: Boolean = false,
    onTap: () -> Unit = {}, onShown: () -> Unit = {},
) {
    if (LocalInspectionMode.current) {
        // The real map cannot be drawn in a preview.
        Box(modifier.background(MaterialTheme.colorScheme.surfaceDim))
        LaunchedEffect(Unit) { onShown() }
        return
    }
    val density = LocalDensity.current
    val hasAnimations by rememberUpdatedState(areAnimationsOn())
    val now by rememberUpdatedState(look)
    val tapped by rememberUpdatedState(onTap)
    val shown by rememberUpdatedState(onShown)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var ready by remember { mutableStateOf<Pair<MapLibreMap, Style>?>(null) }
    val hand = remember { Hand() }
    val description = stringResource(R.string.map)
    Box(
        modifier.onSizeChanged { size = it }.semantics { contentDescription = description }
            .pointerInput(hand) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    hand.isDown = true
                    try {
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                        } while (event.changes.any { it.pressed })
                    } finally {
                        hand.isDown = false
                    }
                }
            },
    ) {
        MapSurface(Modifier.fillMaxSize(), canMove = true) { map, style ->
            style.addRoute()
            map.uiSettings.run {
                isLogoEnabled = false
                // North stays at the top, as in the small map on the card.
                isRotateGesturesEnabled = false
                isTiltGesturesEnabled = false
                attributionGravity = Gravity.BOTTOM or if (isSourceAtStart) Gravity.START else Gravity.END
            }
            map.addOnMapClickListener {
                tapped()
                true
            }
            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) hand.hasMoved = true
            }
            ready = map to style
        }
    }

    LaunchedEffect(ready, route, density.density, density.fontScale) {
        val (_, style) = ready ?: return@LaunchedEffect
        if (route.points.isEmpty()) return@LaunchedEffect
        val signs = RouteSigns(style, route, density.density, density.fontScale.coerceIn(1f, 1.5f))
        try {
            val shade = RouteShade()
            launch {
                var isShown = false
                // Once it is there, the coloured line stays as it is. Only what is pale lies over it.
                snapshotFlow { now().drawn }.collect { drawn ->
                    val (edge, pieces) = withContext(Dispatchers.Default) { route.lines(drawn) }
                    style.getSourceAs<GeoJsonSource>(EDGE)?.setGeoJson(edge)
                    style.getSourceAs<GeoJsonSource>(PIECES)?.setGeoJson(pieces)
                    if (!isShown) shown()
                    isShown = true
                }
            }
            launch {
                snapshotFlow { shade.pale }.collect { pale ->
                    // When it goes, it first fades.
                    if (pale.isEmpty()) return@collect
                    val lines = withContext(Dispatchers.Default) { route.lines(pale) }
                    style.getSourceAs<GeoJsonSource>(PALE)?.setGeoJson(lines)
                }
            }
            var paleness = 0f
            var last = 0L
            while (true) {
                val want = now()
                if (hasAnimations) {
                    val frame = withFrameNanos { it }
                    shade.step(want, frameDeltaMillis(frame, last))
                    last = frame
                } else {
                    shade.jump(want)
                }
                signs.show(shade, want.drawn)
                val strength = if (shade.pale.isEmpty()) 0f else shade.strength
                if (strength != paleness) style.getLayer(PALE)?.setProperties(lineOpacity(strength))
                paleness = strength
                if (shade.isAt(want)) {
                    snapshotFlow { now().shown }.first { it != want.shown }
                    last = 0L
                }
            }
        } finally {
            // When the page is left, the map is already gone by now, and its style with everything on it.
            if (style.isFullyLoaded) signs.remove()
        }
    }

    LaunchedEffect(ready) {
        val (map, _) = ready ?: return@LaunchedEffect
        val edge = with(density) { 12.dp.roundToPx() }
        // It must stay in sight, because the map's terms ask for it.
        snapshotFlow { now().sheet.toInt() }.collect {
            map.uiSettings.setAttributionMargins(edge, edge, edge, edge + it)
        }
    }

    LaunchedEffect(ready, route, size, density.density) {
        val (map, _) = ready ?: return@LaunchedEffect
        if (route.points.isEmpty() || size == IntSize.Zero || density.density <= 0f) return@LaunchedEffect
        val aim = RouteAim(route, size.width, size.height, density.density)
        var glide: SightGlide? = null
        var last = 0L
        while (true) {
            val want = now()
            val goal = aim.sight(want)
            val from = glide?.takeIf { hasAnimations }
            val next = if (from == null) {
                goal
            } else {
                val frame = withFrameNanos { it }
                val millis = frameDeltaMillis(frame, last)
                last = frame
                from.step(goal, millis, if (want.isFollowed) FOLLOW_MILLIS else CALM_MILLIS)
            }
            // The finger comes first.
            snapshotFlow { hand.isDown }.first { !it }
            if (hand.hasMoved) {
                snapshotFlow { now() }.first { it != want }
                last = 0L
                hand.hasMoved = false
                glide = map.sight(now(), density.density)?.let { SightGlide(it, CALM_MILLIS) }
                continue
            }
            map.show(next, want, density.density)
            val moved = from ?: SightGlide(goal, CALM_MILLIS)
            glide = moved
            if (moved.isAt(goal, density.density)) {
                snapshotFlow { now() to hand.isDown }.first { it != want to false }
                last = 0L
            }
        }
    }
}

/** What a finger does with the map. */
private class Hand {
    var isDown by mutableStateOf(false)
    var hasMoved = false
}

private fun Style.addRoute() {
    addSource(GeoJsonSource(EDGE))
    addSource(GeoJsonSource(PIECES))
    addSource(GeoJsonSource(PALE))
    addLayer(trailLine(EDGE, EDGE, MapColors.Edge, width = 9f))
    addLayer(
        trailLine(PIECES, PIECES, MapColors.Trail, width = 5f)
            .withProperties(lineColor(Expression.toColor(Expression.get(COLOR)))),
    )
    // It ends exactly at the mark, and does not reach over what has its colour.
    addLayer(
        trailLine(PALE, PALE, MapColors.PaleTrail, width = 5.4f)
            .withProperties(lineOpacity(0f), lineCap(Property.LINE_CAP_BUTT)),
    )
}

/** The white edge, and the coloured pieces on it, as far as they are [drawn]. */
private fun RouteOnMap.lines(drawn: Float): Pair<LineString, FeatureCollection> {
    val features = pieces.mapNotNull { piece ->
        val line = light.between(piece.from, minOf(piece.to, drawn))
        if (line.size < 2) return@mapNotNull null
        Feature.fromGeometry(line.line()).apply { addStringProperty(COLOR, piece.color.hex()) }
    }
    return light.between(0f, drawn).line() to FeatureCollection.fromFeatures(features)
}

private fun frameDeltaMillis(frame: Long, last: Long): Double =
    if (last == 0L) 0.0 else ((frame - last) / 1_000_000.0).coerceIn(0.0, LONGEST_FRAME_MILLIS)

private fun RouteOnMap.lines(parts: List<ClosedFloatingPointRange<Float>>): FeatureCollection =
    FeatureCollection.fromFeatures(
        parts.mapNotNull { part ->
            val line = light.between(part.start, part.endInclusive)
            if (line.size < 2) null else Feature.fromGeometry(line.line())
        },
    )

/** What the lines and signs depend on. The rest only moves the map. */
private val RouteLook.shown: Triple<Float, Float?, ClosedFloatingPointRange<Float>?> get() = Triple(drawn, mark, part)

private fun List<MapPoint>.line(): LineString =
    LineString.fromLngLats(map { Point.fromLngLat(it.longitude, it.latitude) })

private fun Color.hex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

/** How far the middle of what is free lies from the middle of the map, in pixels. */
private val RouteLook.shift: Float get() = (top - covered) / 2

private fun MapLibreMap.show(sight: MapSight, look: RouteLook, density: Float) {
    val y = sight.y - look.shift / earth(sight.zoom, density)
    val target = LatLng(atan(sinh(PI * (1 - 2 * y))) * 180 / PI, sight.x * 360 - 180)
    moveCamera(
        CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(target).zoom(sight.zoom).build()),
    )
}

/** Where a finger has moved the map to. */
private fun MapLibreMap.sight(look: RouteLook, density: Float): MapSight? {
    val camera = cameraPosition
    val target = camera.target ?: return null
    val middle = MapPoint(target.latitude, target.longitude).sight(camera.zoom)
    return middle.copy(y = middle.y + look.shift / earth(camera.zoom, density))
}
