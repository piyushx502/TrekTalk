package com.trektalk.design.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PointF
import android.view.Gravity
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.createBitmap
import com.trektalk.design.R
import com.trektalk.design.theme.DrawnMapColors
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.areAnimationsOn
import com.trektalk.design.theme.glide
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponent
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.LocationComponentOptions
import org.maplibre.android.location.OnCameraTrackingChangedListener
import org.maplibre.android.location.OnLocationCameraTransitionListener
import org.maplibre.android.location.engine.LocationEngineDefault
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

/** Close enough to see the paths around the own place. */
private const val PHONE_ZOOM = 15.0

/** The sign that names the source is so high. Above it is the map's own compass. */
private val CREDIT_SIZE = 21.dp

internal fun trailLine(id: String, source: String, color: Color, width: Float) = LineLayer(id, source).withProperties(
    lineColor(color.toArgb()), lineWidth(width), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND),
)

/** How much of the map lies behind something else: a sheet at the [bottom], and what is at the sides. */
data class Covered(val bottom: Dp = 0.dp, val start: Dp = 0.dp, val end: Dp = 0.dp)

/** The same in pixels, for a map that knows nothing about languages read from right to left. */
internal data class CoveredPixels(val left: Int = 0, val right: Int = 0, val bottom: Int = 0)

private fun Covered.toPixels(density: Density, isRtl: Boolean) = with(density) {
    val (left, right) = if (isRtl) end to start else start to end
    CoveredPixels(left.roundToPx(), right.roundToPx(), bottom.roundToPx())
}

/**
 * With [followPosition], shows the phone's own position and moves with it. Increase [recenter] to go back to it. With
 * [focus], the map shows that place instead. A part of the map is [covered]. What it shows is in the middle of the
 * rest. If that changes, the map moves along, unless a finger has moved it.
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
    covered: Covered = Covered(),
    ownPicture: ByteArray? = null,
) = TrackMap(
    points, followPosition, modifier, recenter, markers, onMarker, focus, focusZoom, covered, ownPicture = ownPicture,
    onReady = { },
)

/** Calls [onReady] once the map can be used. The sign that names the source is [creditEdge] away from the edges. */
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
    covered: Covered = Covered(),
    creditEdge: Dp = Space.m,
    ownPicture: ByteArray? = null,
    onReady: (MapLibreMap) -> Unit,
) {
    val tapped by rememberUpdatedState(onMarker)
    val description = stringResource(R.string.map)
    val about = markers.map { it.id to stringResource(R.string.about_person, it.name) }
    val spoken = Modifier.semantics {
        contentDescription = description
        // A screen reader cannot find people in the picture of the map.
        customActions = about.map { (id, label) ->
            CustomAccessibilityAction(label) {
                tapped(id)
                true
            }
        }
    }
    if (LocalInspectionMode.current) {
        // The real map cannot be drawn in a preview.
        Box(modifier.then(spoken).background(DrawnMapColors.Land))
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val hasAnimations by rememberUpdatedState(areAnimationsOn())
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var layer by remember { mutableStateOf<MapMarkers?>(null) }
    val readyCallback by rememberUpdatedState(onReady)
    val coveredPixels by rememberUpdatedState(
        covered.toPixels(density, LocalLayoutDirection.current == LayoutDirection.Rtl),
    )
    val hand = remember { MovedByHand() }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Box(
        modifier.onGloballyPositioned { bounds = Rect(it.positionInWindow(), it.size.toSize()) }.then(spoken),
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
            readyMap.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) hand.hasMoved = true
            }
            layer = readyMarkers
            map = readyMap
            style = readyStyle
            readyCallback(readyMap)
        }
        MapSigns(map, bounds, covered, creditEdge)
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

    // Read by the next effect, which may switch the own place on.
    val latestPicture by rememberUpdatedState(ownPicture)
    var isShown by remember { mutableStateOf(false) }
    LaunchedEffect(map, style, ownPicture, isShown) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        if (readyMap.locationComponent.isLocationComponentActivated) {
            readyMap.locationComponent.showAs(context, readyStyle, latestPicture)
        }
    }

    val steady = LocalSteadyPlace.current
    LaunchedEffect(map, style, followPosition, recenter, focus, focusZoom) {
        val readyMap = map ?: return@LaunchedEffect
        val readyStyle = style ?: return@LaunchedEffect
        var shown = coveredPixels
        hand.hasMoved = false
        if (followPosition) {
            readyMap.followPhone(
                context, readyStyle, moveCamera = focus == null, moveMillis = if (hasAnimations) 750L else 0L,
                steady, covered = { coveredPixels.also { shown = it } },
                onActivated = { isShown = true },
            )
        } else if (readyMap.locationComponent.isLocationComponentActivated) {
            readyMap.locationComponent.isLocationComponentEnabled = false
        }
        if (focus != null) {
            val camera = place(focus, focusZoom, shown)
            if (hasAnimations) readyMap.animateCamera(camera) else readyMap.moveCamera(camera)
        }
        snapshotFlow { coveredPixels }.collect { now ->
            if (now == shown) return@collect
            shown = now
            // As long as the sheet glides. The sign that names the source goes exactly with the sheet.
            val millis = if (hasAnimations) GLIDE_MILLIS else 0
            when (roomMove(readyMap.isFollowing, focus != null, hand.hasMoved)) {
                RoomMove.WithPhone ->
                    readyMap.locationComponent.paddingWhileTracking(roomAround(now), millis.toLong())
                RoomMove.ToPlace -> if (focus != null) {
                    val camera = place(focus, focusZoom, now)
                    if (millis > 0) readyMap.easeCamera(camera, millis) else readyMap.moveCamera(camera)
                }
                RoomMove.Stay -> Unit
            }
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

/** What a finger has done since the map last went to a place by itself. */
private class MovedByHand {
    var hasMoved = false
}

/** How the map answers when more or less of it is covered. */
internal enum class RoomMove { WithPhone, ToPlace, Stay }

/** A finger that moves the map also ends [isFollowing], but not a place that is shown. */
internal fun roomMove(isFollowing: Boolean, hasPlace: Boolean, isMovedByHand: Boolean): RoomMove = when {
    isFollowing -> RoomMove.WithPhone
    hasPlace && !isMovedByHand -> RoomMove.ToPlace
    else -> RoomMove.Stay
}

/** What MapLibre keeps free at the left, the top, the right and the bottom, in pixels. */
internal fun roomAround(covered: CoveredPixels): DoubleArray =
    doubleArrayOf(covered.left.toDouble(), 0.0, covered.right.toDouble(), covered.bottom.toDouble())

/** How far a sign must stay away from the start and the bottom of the map, in pixels. */
internal data class SignRoom(val start: Int, val bottom: Int)

/**
 * The map at [map] may lie under the phone's own bars or the hole of its camera, which take [left], [right] and [bottom]
 * of the [window]. A sheet that is higher than the bar at the bottom covers it. The tabs may take [start] of the map.
 */
internal fun signRoom(
    map: Rect, window: Size, left: Int, right: Int, bottom: Int, covered: Int, edge: Int, isRtl: Boolean,
    start: Int = 0,
): SignRoom {
    val beside = if (isRtl) right - (window.width - map.right) else left - map.left
    val below = bottom - (window.height - map.bottom)
    return SignRoom(edge + maxOf(beside.toInt(), start, 0), edge + maxOf(covered, below.toInt(), 0))
}

/**
 * The map's terms ask for the sign that names its source, so it stays in sight. The compass, which comes when the map
 * is turned, stands above it, because the top belongs to SOS.
 */
@Composable
private fun BoxScope.MapSigns(map: MapLibreMap?, bounds: Rect, covered: Covered, edge: Dp) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize.toSize()
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val sheet by animateIntAsState(
        with(density) { covered.bottom.roundToPx() }, glide(), label = "sheet",
    )
    var credit by remember { mutableStateOf<IntOffset?>(null) }
    // Read only while placing, because it glides with the sheet.
    MapCredit(credit != null, Modifier.align(Alignment.BottomStart).offset { credit ?: IntOffset.Zero })
    LaunchedEffect(map, bounds, window, bars, density, direction, edge, covered.start) {
        val signs = map?.uiSettings ?: return@LaunchedEffect
        signs.isLogoEnabled = false
        signs.isAttributionEnabled = false
        signs.compassGravity = Gravity.BOTTOM or Gravity.START
        val margin = with(density) { edge.roundToPx() }
        val start = with(density) { covered.start.roundToPx() }
        val aboveCredit = with(density) { (CREDIT_SIZE + Space.m).roundToPx() }
        snapshotFlow {
            signRoom(
                bounds, window, bars.getLeft(density, direction), bars.getRight(density, direction),
                bars.getBottom(density), sheet, margin, isRtl = direction == LayoutDirection.Rtl, start,
            )
        }.collect {
            // MapLibre takes the left one for the start.
            credit = IntOffset(it.start, -it.bottom)
            signs.setCompassMargins(it.start, margin, margin, it.bottom + aboveCredit)
        }
    }
}

private fun place(at: MapPoint, zoom: Double, covered: CoveredPixels): CameraUpdate =
    CameraUpdateFactory.newCameraPosition(
        CameraPosition.Builder().target(LatLng(at.latitude, at.longitude)).zoom(zoom).padding(roomAround(covered))
            .build(),
    )

private val MapLibreMap.isFollowing: Boolean
    get() = locationComponent.isLocationComponentActivated && locationComponent.cameraMode == CameraMode.TRACKING

/** Tells the map what is covered, and leaves the picture as it is. The next move then goes to the right place. */
private fun MapLibreMap.makeRoom(covered: CoveredPixels) {
    if (width <= covered.left + covered.right || height <= covered.bottom) return
    val middle = projection.fromScreenLocation(
        PointF((width + covered.left - covered.right) / 2, (height - covered.bottom) / 2),
    )
    moveCamera(
        CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder().target(middle).padding(roomAround(covered)).build(),
        ),
    )
}

// Guarded by a runtime check in case permission was revoked before state updated.
@SuppressLint("MissingPermission")
internal suspend fun MapLibreMap.followPhone(
    context: Context, style: Style, moveCamera: Boolean, moveMillis: Long,
    steady: SteadyPlace? = null, covered: () -> CoveredPixels = { CoveredPixels() }, onActivated: () -> Unit = {},
) {
    val hasLocation = context.hasPreciseLocation() || context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (!hasLocation) return
    if (!locationComponent.isLocationComponentActivated) {
        locationComponent.activateLocationComponent(
            LocationComponentActivationOptions.builder(context, style).locationComponentOptions(
                ownLook(context).build(),
            ).apply {
                if (steady != null) {
                    locationEngine(SteadyEngine(LocationEngineDefault.getDefaultLocationEngine(context), steady))
                }
            }.build(),
        )
        locationComponent.stopRoomByHand()
    }
    locationComponent.isLocationComponentEnabled = true
    onActivated()
    locationComponent.renderMode = RenderMode.COMPASS
    if (moveCamera) {
        // Without a position there is nothing to zoom to, and the map would stay zoomed out.
        while (locationComponent.lastKnownLocation == null) delay(500)
        val room = covered()
        if (!isFollowing) makeRoom(room)
        // While it is on its way, MapLibre would ignore a change of what is covered.
        suspendCancellableCoroutine { arrival ->
            locationComponent.setCameraMode(
                CameraMode.TRACKING, moveMillis, PHONE_ZOOM, null, null,
                object : OnLocationCameraTransitionListener {
                    override fun onLocationCameraTransitionFinished(cameraMode: Int) = arrive()
                    override fun onLocationCameraTransitionCanceled(cameraMode: Int) = arrive()
                    private fun arrive() {
                        if (arrival.isActive) arrival.resume(Unit)
                    }
                },
            )
        }
    } else {
        locationComponent.cameraMode = CameraMode.NONE
    }
}

/** The own place has the colour of the own route. */
private fun ownLook(context: Context) = LocationComponentOptions.builder(context)
    .accuracyColor(MapColors.Trail.toArgb()).elevation(0f).foregroundTintColor(MapColors.Trail.toArgb())
    .bearingTintColor(MapColors.Trail.toArgb())

private const val OWN_FACE = "own-face"
private const val OWN_POINTER = "own-pointer"
private const val OWN_NOTHING = "own-nothing"

/** With a [picture] it takes the place of the dot. The colours of the dot must not paint over it. */
private fun LocationComponent.showAs(context: Context, style: Style, picture: ByteArray?) {
    val face = picture?.let(::readPicture)
    if (face == null) {
        applyStyle(ownLook(context).build())
        return
    }
    val density = context.resources.displayMetrics.density
    val color = MapColors.Trail.toArgb()
    style.addImage(OWN_FACE, faceImage(face, density, color, isPale = false, isGrey = false))
    style.addImage(OWN_POINTER, pointerImage(density, color))
    style.addImage(OWN_NOTHING, createBitmap(1, 1))
    applyStyle(
        LocationComponentOptions.builder(context).accuracyColor(color).elevation(0f)
            .foregroundName(OWN_FACE).foregroundStaleName(OWN_FACE).gpsName(OWN_FACE).bearingName(OWN_POINTER)
            .backgroundName(OWN_NOTHING).backgroundStaleName(OWN_NOTHING).build(),
    )
}

/** Otherwise the map would go on making room under a finger that moves it. */
private fun LocationComponent.stopRoomByHand() = addOnCameraTrackingChangedListener(
    object : OnCameraTrackingChangedListener {
        override fun onCameraTrackingDismissed() = cancelPaddingWhileTrackingAnimation()
        override fun onCameraTrackingChanged(currentMode: Int) = Unit
    },
)
