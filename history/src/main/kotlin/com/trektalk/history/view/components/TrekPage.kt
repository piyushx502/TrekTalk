package com.trektalk.history.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.roundToIntSize
import androidx.compose.ui.util.lerp
import com.trektalk.design.components.Cutout
import com.trektalk.design.components.LocalTabRoom
import com.trektalk.design.components.ROUTE_EDGE
import com.trektalk.design.components.calm
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.panelWidth
import com.trektalk.design.components.part
import com.trektalk.design.components.soft
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MapColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.flowing
import com.trektalk.shared.domain.trek.FinishedTrek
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

/** Where the parts of the page are once it is open. */
private data class Frame(val size: Size, val map: Rect, val sheet: Rect, val covered: Float)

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
        val fits = minOf(
            if (route.width > 0f) free.width / route.width else Float.MAX_VALUE,
            if (route.height > 0f) free.height / route.height else Float.MAX_VALUE,
        ).let { if (it == Float.MAX_VALUE) free.minDimension else it }
        return lerp(minOf(picture.width, picture.height) * ROUTE_PART, fits * mapScale, onMap)
    }

    fun routeMiddle(top: Float): Offset {
        val offCentre = (top - frame.covered) / 2 * mapScale
        return lerp(picture.center, picture.center + Offset(0f, offCentre), onMap)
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
    var frame by remember { mutableStateOf<Frame?>(null) }
    val route = trek?.summary?.route ?: emptyList()
    val sides = remember(route) { extent(route) }
    val picture = trek?.picture()

    fun Density.growth(): Growth? = frame?.let {
        val whole = Rect(Offset.Zero, it.size)
        Growth(it, from ?: whole, if (from == null) 1f else part(), this, direction == LayoutDirection.Rtl)
    }
    BoxWithConstraints(
        // Nothing below the page can be touched, also while it is still small.
        modifier.fillMaxSize().pointerInput(Unit) { }
            .graphicsLayer {
                val now = growth()
                alpha = when {
                    now == null || part() <= 0f -> 0f
                    from == null -> part()
                    else -> 1f
                }
                if (now != null && part() < 1f) {
                    shape = Cutout(now.box, now.boxRadius)
                    clip = true
                }
            }
            .drawBehind { drawRect(lerp(page.card, page.ground, if (from == null) 1f else calm(part()))) },
    ) {
        val isBeside = isPanelBeside(maxWidth, maxHeight)
        val onSheet = Modifier.graphicsLayer {
            val now = growth() ?: return@graphicsLayer
            alpha = now.sheetAlpha
            translationX = now.sheetShift.x
            translationY = now.sheetShift.y
        }
        Layout(
            contents = listOf(
                {
                    Canvas(Modifier.fillMaxSize()) {
                        val now = growth() ?: return@Canvas
                        if (part() >= 1f && loaded() >= 1f) return@Canvas
                        drawRoundRect(
                            page.tile, now.picture.topLeft, now.picture.size, CornerRadius(now.pictureRadius),
                        )
                        if (picture == null) return@Canvas
                        // The still picture of the card grows with the route until the real map covers it.
                        val side = now.routeUnit(sides, MapTop.toPx()) / ROUTE_PART
                        val corner = now.routeMiddle(MapTop.toPx()) - Offset(side / 2, side / 2)
                        val shown = Path().apply {
                            addRoundRect(RoundRect(now.picture, CornerRadius(now.pictureRadius)))
                        }
                        clipPath(shown) {
                            drawImage(
                                picture, dstOffset = corner.round(), dstSize = Size(side, side).roundToIntSize(),
                            )
                        }
                    }
                },
                {
                    Box(
                        Modifier.graphicsLayer {
                            val now = growth() ?: return@graphicsLayer
                            alpha = now.mapAlpha * loaded()
                            if (part() >= 1f) return@graphicsLayer
                            val scale = now.mapScale
                            // The map goes on below the sheet. Only what is above it grows out of the card.
                            val free = frame?.map ?: return@graphicsLayer
                            val at = free.topLeft
                            val shown = now.picture.size / scale
                            val middle = Offset(free.width / 2, free.height / 2)
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = scale
                            scaleY = scale
                            translationX = now.picture.center.x - middle.x * scale - at.x
                            translationY = now.picture.center.y - middle.y * scale - at.y
                            shape = Cutout(
                                Rect(middle - Offset(shown.width / 2, shown.height / 2), shown),
                                now.pictureRadius / scale,
                            )
                            clip = true
                        },
                    ) { map(isBeside) }
                },
                {
                    Canvas(Modifier.fillMaxSize()) {
                        val now = growth() ?: return@Canvas
                        val alpha = 1 - (1 - now.smallRouteAlpha) * loaded()
                        if (alpha <= 0f) return@Canvas
                        val top = MapTop.toPx()
                        val middle = now.routeMiddle(top)
                        val unit = now.routeUnit(sides, top)
                        if (picture != null) {
                            drawRoute(route, middle, unit, now.routeWidth * 2, MapColors.Edge, alpha)
                        }
                        val color = if (picture == null) page.route else MapColors.Trail
                        drawRoute(route, middle, unit, now.routeWidth, color, alpha)
                    }
                },
                {
                    val end = if (isBeside) SheetRadius else 0.dp
                    val shape = RoundedCornerShape(SheetRadius, if (isBeside) 0.dp else SheetRadius, 0.dp, end)
                    // Nothing below the sheet can be touched through it.
                    Box(onSheet.pointerInput(Unit) { }.background(page.ground, shape))
                },
                { Box(onSheet) { head(isBeside) } },
                { Box(onSheet) { body() } },
                {
                    Box(
                        Modifier.graphicsLayer { alpha = growth()?.backAlpha ?: 0f }.padding(Space.m),
                    ) { back() }
                },
                {
                    Box(
                        Modifier.graphicsLayer { alpha = growth()?.backAlpha ?: 0f }.padding(Space.m),
                    ) { more() }
                },
                {
                    if (trek != null && from != null) {
                        val showWords by remember(part) { derivedStateOf { part() < WORDS_GONE } }
                        Box(
                            Modifier.graphicsLayer {
                                val now = growth() ?: return@graphicsLayer
                                alpha = now.wordsAlpha
                                translationX = now.box.left
                                translationY = now.box.top
                            },
                        ) { if (showWords) CardFace(trek, hasTile = false) }
                    }
                },
            ),
        ) { parts, limits ->
            val (tiles, maps, routes, grounds, heads) = parts
            val (bodies, backs, mores, words) = parts.drop(HEAD + 1)
            val width = limits.maxWidth
            val height = limits.maxHeight
            val whole = Constraints.fixed(width, height)
            val overlap = SheetOverlap.roundToPx()
            // The sheet goes on behind the tabs. That part of it cannot be used, so it does not count.
            val free = (height - tabs.getBottom(this)).coerceIn(0, height)
            val sheetWidth = if (isBeside) panelWidth(width.toDp()).roundToPx() else width
            val placedHead = heads.first().measure(Constraints(sheetWidth, sheetWidth))
            val low = (free - placedHead.height).coerceAtLeast(0).toFloat()
            val middle = minOf(height * MIDDLE_SHEET, free * MIDDLE_LEAST, low)
            val stops = SheetStops(minOf(HighestSheet.toPx(), middle), middle, low)
            val sheetTop = if (isBeside) 0 else stops.top(place.position).roundToInt()
            if (isBeside) {
                place.placed(stops, 0f, 0f, middleRoom = (free - placedHead.height).toFloat())
            } else {
                place.placed(stops, (height - sheetTop).toFloat(), height - middle, middleRoom = low - middle)
            }
            val placedSheet = grounds.first().measure(Constraints.fixed(sheetWidth, height - sheetTop))
            val bodyTop = sheetTop + placedHead.height
            val placedBody = bodies.first().measure(
                Constraints.fixed(sheetWidth, (free - bodyTop).coerceAtLeast(0)),
            )
            val mapSize = Constraints.fixed(
                if (isBeside) width - placedSheet.width + SheetRadius.roundToPx() else width, height,
            )
            val isRtl = layoutDirection == LayoutDirection.Rtl
            fun at(x: Int, y: Int, w: Int, h: Int) =
                Rect(Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
            val mapX = if (isRtl) width - mapSize.maxWidth else 0
            val sheetX = if (isRtl) 0 else width - placedSheet.width
            frame = Frame(
                Size(width.toFloat(), height.toFloat()),
                at(mapX, 0, mapSize.maxWidth, if (isBeside) height else sheetTop + overlap),
                at(sheetX, sheetTop, placedSheet.width, placedSheet.height),
                if (isBeside) 0f else overlap.toFloat(),
            )
            val placedTile = tiles.first().measure(whole)
            val placedMap = maps.first().measure(mapSize)
            val placedRoute = routes.first().measure(whole)
            val placedBack = backs.first().measure(Constraints())
            val placedMore = mores.first().measure(Constraints())
            val placedWords = words.firstOrNull()?.measure(
                Constraints.fixed(
                    (from?.width?.toInt() ?: 0).coerceAtLeast(0),
                    (from?.height?.toInt() ?: 0).coerceAtLeast(0),
                ),
            )
            layout(width, height) {
                placedTile.place(0, 0)
                placedMap.place(mapX, 0)
                placedRoute.place(0, 0)
                placedSheet.place(sheetX, sheetTop)
                placedBody.place(sheetX, bodyTop)
                placedHead.place(sheetX, sheetTop)
                placedBack.placeRelative(0, 0)
                // At the other end of the map, not on a sheet that stands beside it.
                placedMore.placeRelative(width - (if (isBeside) placedSheet.width else 0) - placedMore.width, 0)
                placedWords?.place(0, 0)
            }
        }
    }
}

/** The place of the head among the parts of the page. */
private const val HEAD = 4

/** The words of the card are gone by then, and need not be there for screen readers either. */
private const val WORDS_GONE = 0.28f
