package com.trektalk.design.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.flowing
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Room opens, then what comes appears in it. */
fun flowIn(): EnterTransition =
    expandVertically(Flow.glideFor(GLIDE_MILLIS), Alignment.Top) + fadeIn(Flow.open(delay = Flow.CHANGE))

/** What goes fades, and the others close the gap. */
fun flowOut(): ExitTransition =
    fadeOut(Flow.gather()) + shrinkVertically(Flow.glideFor(GLIDE_MILLIS), Alignment.Top)

/** Something that enters a column or leaves it. Its own room above and below belongs inside [content]. */
@Composable
fun FlowRoom(isThere: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    AnimatedVisibility(isThere, modifier, enter = flowIn(), exit = flowOut(), label = "room") { content() }

/** The same for a value that is null when there is nothing to show. The last one stays until it is out of sight. */
@Composable
fun <T : Any> FlowRoomOf(value: T?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    FlowRoom(value != null, modifier) { last?.let { content(it) } }
}

/** One content makes way for another in the same place, and the place flows to its new size. */
@Composable
fun <T> FlowSwap(
    target: T, modifier: Modifier = Modifier, alignment: Alignment = Alignment.TopStart,
    key: (T) -> Any? = { it }, content: @Composable (T) -> Unit,
) = AnimatedContent(
    target, modifier,
    transitionSpec = {
        fadeIn(Flow.open(delay = Flow.CHANGE)) togetherWith fadeOut(Flow.gather()) using
            SizeTransform(clip = false) { _, _ -> Flow.glideFor(GLIDE_MILLIS) }
    },
    contentAlignment = alignment, contentKey = key, label = "swap",
) { content(it) }

/** For a row of a lazy list: it opens, goes, or glides to its new place. The row needs a key. */
fun LazyItemScope.flowItem(modifier: Modifier = Modifier): Modifier = modifier.animateItem(
    fadeInSpec = Flow.open(delay = Flow.CHANGE), placementSpec = Flow.glideFor(GLIDE_MILLIS),
    fadeOutSpec = Flow.gather(),
)

/**
 * The mark behind the chosen one of several, which flows from one to the next like the container in the tab bar. Give
 * [flowMark] to what holds all of them, and [markPlace] to each.
 */
@Stable
class FlowMark {
    internal val places = mutableStateMapOf<Any, Rect>()
    private val seats = mutableMapOf<Any, LayoutCoordinates>()
    private var holder: LayoutCoordinates? = null

    internal fun seat(key: Any, place: LayoutCoordinates) {
        seats[key] = place
        measure(key, place)
    }

    /** What holds the choices can be told its place after them, so all of them are measured again. */
    internal fun hold(place: LayoutCoordinates) {
        holder = place
        for ((key, seat) in seats) measure(key, seat)
    }

    private fun measure(key: Any, place: LayoutCoordinates) {
        val around = holder?.takeIf { it.isAttached } ?: return
        if (place.isAttached) places[key] = around.localBoundingBoxOf(place, clipBounds = false)
    }
}

@Composable
fun rememberFlowMark(): FlowMark = remember { FlowMark() }

/** Where the choice with this [key] is. */
fun Modifier.markPlace(mark: FlowMark, key: Any): Modifier = onGloballyPositioned { mark.seat(key, it) }

/** Draws the mark behind the [chosen] one. Nothing is drawn while it is null. */
fun Modifier.flowMark(mark: FlowMark, chosen: Any?, color: Color, radius: Dp): Modifier = composed {
    val edges = remember { List(EDGES) { Animatable(0f) } }
    val shown = remember { Animatable(0f) }
    var last by remember { mutableStateOf<Any?>(null) }
    val place = chosen?.let { mark.places[it] }
    val density = LocalDensity.current
    LaunchedEffect(chosen, place) {
        if (chosen == null) {
            last = null
            shown.animateTo(0f, Flow.gather())
            return@LaunchedEffect
        }
        if (place == null) return@LaunchedEffect
        val goals = listOf(place.left, place.top, place.right, place.bottom)
        val isMoving = edges.any { it.isRunning }
        if (last == null || (last == chosen && !isMoving)) {
            // It was not there before, or the choices themselves have moved.
            edges.forEachIndexed { i, edge -> edge.snapTo(goals[i]) }
        } else {
            val ways = goals.mapIndexed { i, goal -> abs(goal - edges[i].value) }
            val across = maxOf(ways[0], ways[2])
            val down = maxOf(ways[1], ways[3])
            edges.forEachIndexed { i, edge ->
                val way = with(density) { (if (i % 2 == 0) across else down).toDp() }
                val isForward = goals[i] > edge.value
                // The side in front goes first.
                val isBehind = if (i < 2) isForward else !isForward
                val lag = if (isBehind) (Flow.time(way) * REAR).toInt() else 0
                launch { edge.animateTo(goals[i], Flow.glide(way, lag)) }
            }
        }
        last = chosen
        if (shown.value < 1f) shown.animateTo(1f, Flow.open())
    }
    onGloballyPositioned { mark.hold(it) }.drawBehind {
        val (left, top, right, bottom) = edges.map { it.value }
        if (shown.value > 0f && right > left && bottom > top) {
            val size = Size(right - left, bottom - top)
            val round = minOf(radius.toPx(), size.minDimension / 2)
            drawRoundRect(color, Offset(left, top), size, CornerRadius(round), alpha = shown.value * color.alpha)
        }
    }
}

private const val EDGES = 4
private const val REAR = 0.3f

/**
 * Something that lies over the page and grows out of a [small] place at its own [corner], such as a menu out of its
 * button. [part] goes from 0 to 1, evenly in time, and is read only while drawing.
 */
fun Modifier.growsFrom(corner: Alignment, small: DpSize, radius: Dp, part: () -> Float): Modifier = composed {
    val direction = LocalLayoutDirection.current
    graphicsLayer { cutOut(corner, small, radius, part(), direction) }
}

private fun GraphicsLayerScope.cutOut(
    corner: Alignment, small: DpSize, radius: Dp, now: Float, direction: LayoutDirection,
) {
    alpha = if (now <= 0f) 0f else 1f
    if (now < 1f) {
        val whole = Rect(Offset.Zero, size)
        val seed = Size(small.width.toPx().coerceAtMost(size.width), small.height.toPx().coerceAtMost(size.height))
        val at = corner.align(seed.rounded(), size.rounded(), direction)
        val box = flowing(Rect(Offset(at.x.toFloat(), at.y.toFloat()), seed), whole, now)
        shape = Cutout(box, minOf(radius.toPx(), box.minDimension / 2))
        clip = true
    }
}

private fun Size.rounded() = IntSize(width.toInt(), height.toInt())
