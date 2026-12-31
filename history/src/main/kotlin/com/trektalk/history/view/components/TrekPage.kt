package com.trektalk.history.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.lerp
import com.trektalk.design.components.*
import com.trektalk.design.components.part
import com.trektalk.design.theme.*
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.ShapePoint
import kotlin.math.roundToInt

/** So much of the map lies under the sheet. */
private val SheetOverlap = 56.dp

/** Room above a route on the map, so that the way back does not cover it. */
internal val MapTop = 40.dp
private val SheetRadius = 32.dp

/** The highest stop of the sheet is just below the way back. */
private val HighestSheet = 76.dp

/** In the middle, the sheet begins here, but it always takes at least half of the page above the tabs. */
private const val MIDDLE_SHEET = 0.41f
private const val MIDDLE_LEAST = 0.5f

/**
 * Where the parts of the page are once it is open. Of the [map], only what is above the sheet, and [covered] of it
 * lies under the round corners of the sheet.
 */
private data class Frame(val size: Size, val map: Rect, val covered: Float)

/** How far each part of the page has come when it is [at] a point of its way from the card, from 0 to 1. */
private class Growth(private val frame: Frame, private val from: Rect, at: Float, density: Density, isRtl: Boolean) {
    private val whole = calm(at)
    private val inner = calm(part(at, 0f, 0.8f))
    val box = flowing(from, Rect(Offset.Zero, frame.size), at)
    val boxRadius = with(density) { CardRadius.toPx() } * (1 - whole)
    val picture: Rect = run {
        val edge = with(density) { Space.m.toPx() }
        val tile = with(density) { TileSize.toPx() }
        val left = if (isRtl) from.width - edge - tile else edge
        val small = Rect(Offset(left, (from.height - tile) / 2), Size(tile, tile))
        lerp(small, frame.map, inner).translate(box.topLeft)
    }
    val pictureRadius = with(density) { TileRadius.toPx() } * (1 - inner)
    val mapScale = maxOf(
        picture.width / frame.map.width.coerceAtLeast(1f),
        picture.height / frame.map.height.coerceAtLeast(1f),
    )
    val mapAlpha = soft(part(at, 0.3f, 0.75f))
    val smallRouteAlpha = 1 - soft(part(at, 0.45f, 0.95f))
    val wordsAlpha = 1 - soft(part(at, 0f, 0.28f))
    val sheetAlpha = soft(part(at, 0.3f, 0.8f))
    val backAlpha = soft(part(at, 0.7f, 1f))
    val routeWidth = with(density) { lerp(RouteWidth.toPx(), 5.dp.toPx(), inner) }

    /** The sheet hangs at the lower edge of the map, in the middle of what has grown so far. */
    val sheetShift = Offset(
        box.center.x - frame.size.width / 2,
        if (frame.covered > 0f) picture.bottom - frame.map.bottom else 0f,
    )

    /** The small route is first the one of the tile, and lies exactly on that of the map before it fades. */
    private val onMap = soft(part(at, 0f, 0.45f))

    fun routeUnit(route: Size, top: Float): Float {
        val free = Size(
            (frame.map.width - 2 * ROUTE_EDGE).coerceAtLeast(1f),
            (frame.map.height - 2 * ROUTE_EDGE - top - frame.covered).coerceAtLeast(1f),
        )
        // A single place has no size, and dividing by zero gives infinity.
        val fits = minOf(free.width / route.width, free.height / route.height)
        val unit = if (fits.isFinite()) fits else free.minDimension
        return lerp(picture.size.minDimension * ROUTE_PART, unit * mapScale, onMap)
    }

    fun routeMiddle(top: Float): Offset {
        val offCentre = (top - frame.covered) / 2 * mapScale
        return lerp(picture.center, picture.center + Offset(0f, offCentre), onMap)
    }
}

/** The page on its way out of the card [from] the list. All of it is read only while drawing. */
private class Growing(
    frame: MutableState<Frame?>, val from: Rect?, val part: () -> Float, val loaded: () -> Float,
    private val isRtl: Boolean,
) {
    var frame by frame

    fun now(density: Density): Growth? = frame?.let {
        Growth(it, from ?: Rect(Offset.Zero, it.size), if (from == null) 1f else part(), density, isRtl)
    }
}

/**
 * The page of a trek: a [map], and a sheet over it that stands where [place] says, or beside it in a wide window. The
 * [head] of the sheet always stays in sight, and the [body] gets what is left.
 * [part] goes from 0, where the page is the card [from] the list, to 1, where it is open. Without a card it only fades.
 * [loaded] is how much of the map can be seen. Both are read only while drawing.
 */
@Composable
internal fun TrekPage(
    trek: FinishedTrek?, from: Rect?, part: () -> Float, loaded: () -> Float,
    place: SheetState, map: @Composable (isBeside: Boolean) -> Unit,
    head: @Composable (isBeside: Boolean) -> Unit, body: @Composable () -> Unit,
    back: @Composable () -> Unit, more: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val page = LocalPageColors.current
    val tabs = LocalTabRoom.current
    val direction = LocalLayoutDirection.current
    val frame = remember { mutableStateOf<Frame?>(null) }
    val route = trek?.summary?.route ?: emptyList()
    val sides = remember(route) { extent(route) }
    val picture = trek?.picture()

    val growing = remember(from, part, loaded, direction) {
        Growing(frame, from, part, loaded, direction == LayoutDirection.Rtl)
    }
    BoxWithConstraints(
        // Nothing below the page can be touched, also while it is still small.
        modifier.fillMaxSize().pointerInput(Unit) { }.growingPage(growing)
            .drawBehind { drawRect(lerp(page.card, page.ground, if (from == null) 1f else calm(part()))) },
    ) {
        val isBeside = isPanelBeside(maxWidth, maxHeight)
        val onSheet = Modifier.graphicsLayer {
            val now = growing.now(this) ?: return@graphicsLayer
            alpha = now.sheetAlpha
            translationX = now.sheetShift.x
            translationY = now.sheetShift.y
        }
        val onMap = Modifier.graphicsLayer { alpha = growing.now(this)?.backAlpha ?: 0f }.padding(Space.m)
        Layout(
            contents = listOf(
                { StillPicture(growing, picture, sides) },
                { Box(Modifier.growingMap(growing)) { map(isBeside) } },
                { SmallRoute(growing, route, sides, hasPicture = picture != null) },
                {
                    val start = RoundedCornerShape(topStart = SheetRadius, bottomStart = SheetRadius)
                    val top = RoundedCornerShape(topStart = SheetRadius, topEnd = SheetRadius)
                    // Nothing below the sheet can be touched through it.
                    Box(onSheet.pointerInput(Unit) { }.background(page.ground, if (isBeside) start else top))
                },
                { Box(onSheet) { head(isBeside) } },
                { Box(onSheet) { body() } },
                { Box(onMap) { back() } },
                { Box(onMap) { more() } },
                { if (trek != null && from != null) CardWords(growing, trek) },
            ),
        ) { parts, limits ->
            arrange(parts, limits, isBeside, place, from, tabs.getBottom(this)) { growing.frame = it }
        }
    }
}

/** Cuts the page down to what has grown so far. */
@Composable
private fun Modifier.growingPage(growing: Growing) = graphicsLayer {
    val now = growing.now(this)
    val part = growing.part()
    alpha = when {
        now == null || part <= 0f -> 0f
        growing.from == null -> part
        else -> 1f
    }
    if (now != null && part < 1f) {
        shape = Cutout(now.box, now.boxRadius)
        clip = true
    }
}

/** The words of the card are gone by then, and need not be there for screen readers either. */
private const val WORDS_GONE = 0.28f

/** The still picture of the card grows with the route until the real map covers it. */
@Composable
private fun StillPicture(growing: Growing, picture: ImageBitmap?, sides: Size) {
    val page = LocalPageColors.current
    Canvas(Modifier.fillMaxSize()) {
        val now = growing.now(this) ?: return@Canvas
        if (growing.part() >= 1f && growing.loaded() >= 1f) return@Canvas
        val radius = CornerRadius(now.pictureRadius)
        drawRoundRect(page.tile, now.picture.topLeft, now.picture.size, radius)
        if (picture == null) return@Canvas
        val side = now.routeUnit(sides, MapTop.toPx()) / ROUTE_PART
        val corner = now.routeMiddle(MapTop.toPx()) - Offset(side / 2, side / 2)
        clipPath(Path().apply { addRoundRect(RoundRect(now.picture, radius)) }) {
            drawImage(picture, dstOffset = corner.round(), dstSize = Size(side, side).roundToIntSize())
        }
    }
}

private fun Modifier.growingMap(growing: Growing) = graphicsLayer {
    val now = growing.now(this) ?: return@graphicsLayer
    alpha = now.mapAlpha * growing.loaded()
    if (growing.part() >= 1f) return@graphicsLayer
    val scale = now.mapScale
    // The map goes on below the sheet. Only what is above it grows out of the card.
    val free = growing.frame?.map ?: return@graphicsLayer
    val at = free.topLeft
    val shown = now.picture.size / scale
    val middle = free.size.center
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = scale
    scaleY = scale
    translationX = now.picture.center.x - middle.x * scale - at.x
    translationY = now.picture.center.y - middle.y * scale - at.y
    shape = Cutout(Rect(middle - shown.center, shown), now.pictureRadius / scale)
    clip = true
}

@Composable
private fun SmallRoute(growing: Growing, route: List<ShapePoint>, sides: Size, hasPicture: Boolean) {
    val page = LocalPageColors.current
    Canvas(Modifier.fillMaxSize()) {
        val now = growing.now(this) ?: return@Canvas
        val alpha = 1 - (1 - now.smallRouteAlpha) * growing.loaded()
        if (alpha <= 0f) return@Canvas
        val top = MapTop.toPx()
        val middle = now.routeMiddle(top)
        val unit = now.routeUnit(sides, top)
        if (hasPicture) drawRoute(route, middle, unit, now.routeWidth * 2, MapColors.Edge, alpha)
        val color = if (hasPicture) MapColors.Trail else page.route
        drawRoute(route, middle, unit, now.routeWidth, color, alpha)
    }
}

/** What the card said. It goes first. */
@Composable
private fun CardWords(growing: Growing, trek: FinishedTrek) {
    val showWords by remember(growing.part) { derivedStateOf { growing.part() < WORDS_GONE } }
    Box(
        Modifier.graphicsLayer {
            val now = growing.now(this) ?: return@graphicsLayer
            alpha = now.wordsAlpha
            translationX = now.box.left
            translationY = now.box.top
        },
    ) { if (showWords) CardFace(trek, hasTile = false) }
}

/** Measures and places the parts of the page, in the order in which they are drawn. */
private fun MeasureScope.arrange(
    parts: List<List<Measurable>>, limits: Constraints, isBeside: Boolean, place: SheetState, from: Rect?,
    tabs: Int, onFrame: (Frame) -> Unit,
): MeasureResult {
    val (tiles, maps, routes, grounds, heads) = parts
    // A list can be taken apart into five at most.
    val (bodies, backs, mores, words) = parts.drop(5)
    val width = limits.maxWidth
    val height = limits.maxHeight
    // The sheet goes on behind the tabs. That part of it cannot be used, so it does not count.
    val free = (height - tabs).coerceIn(0, height)
    val sheetWidth = if (isBeside) panelWidth(width.toDp()).roundToPx() else width
    val sheetX = width - sheetWidth
    val head = heads.first().measure(Constraints.fixedWidth(sheetWidth))
    val sheetTop = placeSheet(place, isBeside, height, free, head.height)
    val bodyTop = sheetTop + head.height
    val mapWidth = if (isBeside) sheetX + SheetRadius.roundToPx() else width
    val ground = grounds.first().measure(Constraints.fixed(sheetWidth, height - sheetTop))
    val body = bodies.first().measure(Constraints.fixed(sheetWidth, (free - bodyTop).coerceAtLeast(0)))
    onFrame(frame(IntSize(width, height), mapWidth, sheetTop, isBeside))
    val whole = Constraints.fixed(width, height)
    val tile = tiles.first().measure(whole)
    val map = maps.first().measure(Constraints.fixed(mapWidth, height))
    val route = routes.first().measure(whole)
    val back = backs.first().measure(Constraints())
    val more = mores.first().measure(Constraints())
    val card = from?.size ?: Size.Zero
    val cardWords = words.firstOrNull()?.measure(Constraints.fixed(card.width.toInt(), card.height.toInt()))
    return layout(width, height) {
        tile.place(0, 0)
        map.placeRelative(0, 0)
        route.place(0, 0)
        ground.placeRelative(sheetX, sheetTop)
        body.placeRelative(sheetX, bodyTop)
        head.placeRelative(sheetX, sheetTop)
        back.placeRelative(0, 0)
        // At the other end of the map, not on a sheet that stands beside it.
        more.placeRelative((if (isBeside) sheetX else width) - more.width, 0)
        cardWords?.place(0, 0)
    }
}

/** Tells the sheet where it can rest on a page of this [height], and gives back where its upper edge is now. */
private fun Density.placeSheet(place: SheetState, isBeside: Boolean, height: Int, free: Int, head: Int): Int {
    val low = (free - head).coerceAtLeast(0).toFloat()
    val middle = minOf(height * MIDDLE_SHEET, free * MIDDLE_LEAST, low)
    val stops = SheetStops(minOf(HighestSheet.toPx(), middle), middle, low)
    if (isBeside) {
        place.placed(stops, 0f, 0f, middleRoom = low)
        return 0
    }
    val top = stops.top(place.position).roundToInt()
    place.placed(stops, (height - top).toFloat(), height - middle, middleRoom = low - middle)
    return top
}

private fun MeasureScope.frame(page: IntSize, mapWidth: Int, sheetTop: Int, isBeside: Boolean): Frame {
    val overlap = if (isBeside) 0 else SheetOverlap.roundToPx()
    val mapHeight = if (isBeside) page.height else sheetTop + overlap
    val left = if (layoutDirection == LayoutDirection.Rtl) page.width - mapWidth else 0
    val map = Rect(Offset(left.toFloat(), 0f), Size(mapWidth.toFloat(), mapHeight.toFloat()))
    return Frame(page.toSize(), map, overlap.toFloat())
}
