package com.trektalk.history.view.components

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.trektalk.design.components.soft
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where the sheet can rest: with more numbers, in the middle, and with nearly the whole map. */
enum class SheetStop { High, Middle, Low }

/** The upper edge of the sheet at each stop, in pixels from the top of the page. */
internal data class SheetStops(val high: Float, val middle: Float, val low: Float) {
    fun top(stop: SheetStop): Float = when (stop) {
        SheetStop.High -> high
        SheetStop.Middle -> middle
        SheetStop.Low -> low
    }

    /** [position] is 0 at the highest stop, 1 in the middle and 2 at the lowest one. */
    fun top(position: Float): Float =
        if (position < 1) high + (middle - high) * position else middle + (low - middle) * (position - 1)

    fun position(top: Float): Float = when {
        top < middle -> ((top - high) / (middle - high)).coerceAtLeast(0f)
        low > middle -> 1 + ((top - middle) / (low - middle)).coerceAtMost(1f)
        else -> 1f
    }

    /** Where a sheet comes to rest that is let go at [top] while it moves with so many pixels in a second. */
    fun rest(top: Float, velocity: Float): SheetStop {
        val aim = top + velocity * GLIDE_SECONDS
        return SheetStop.entries.minBy { abs(top(it) - aim) }
    }
}

private const val GLIDE_SECONDS = 0.15f
private const val SHEET_MILLIS = 460
private val Soft = Easing(::soft)

/** The sheet of a trek. It keeps its stop when the phone is turned. */
@Stable
class SheetState(start: SheetStop = SheetStop.Middle) {
    var stop: SheetStop by mutableStateOf(start)
        private set
    internal var position: Float by mutableFloatStateOf(start.ordinal.toFloat())
        private set

    /** So much of the page lies under the sheet. */
    internal var height: Float by mutableFloatStateOf(0f)

    /** So much of the map does not count. At the highest stop, the map goes on as in the middle. */
    internal val covered: Float get() = minOf(height, middleHeight)
    private var middleHeight: Float by mutableFloatStateOf(0f)
    internal var stops = SheetStops(0f, 0f, 0f)
        private set

    /** How high the list is while the sheet stands in the middle. */
    internal var middleRoom = 0f
        private set

    /** Called by the page whenever it is laid out. Beside the map, the sheet covers nothing. */
    internal fun placed(stops: SheetStops, height: Float, middleHeight: Float, middleRoom: Float) {
        this.stops = stops
        this.height = height
        this.middleHeight = middleHeight
        this.middleRoom = middleRoom
    }
    private var moving: Job? = null

    internal fun hold() {
        moving?.cancel()
    }

    internal fun moveBy(pixels: Float) {
        position = stops.position((stops.top(position) + pixels).coerceIn(stops.high, stops.low))
    }

    internal suspend fun rest(velocity: Float) = moveTo(stops.rest(stops.top(position), velocity))

    suspend fun moveTo(goal: SheetStop, animate: Boolean = true) {
        stop = goal
        if (!animate) {
            position = goal.ordinal.toFloat()
            return
        }
        try {
            animate(position, goal.ordinal.toFloat(), animationSpec = tween(SHEET_MILLIS, easing = Soft)) { now, _ ->
                position = now
            }
        } finally {
            position = stop.ordinal.toFloat()
        }
    }

    /** For a tap on the handle. */
    internal val next: SheetStop get() = if (stop == SheetStop.Middle) SheetStop.High else SheetStop.Middle

    internal fun follow(job: Job) {
        hold()
        moving = job
    }

    companion object {
        val Saver: Saver<SheetState, String> = Saver({ it.stop.name }, { SheetState(SheetStop.valueOf(it)) })
    }
}

/** A finger on this part moves the sheet. */
@Composable
internal fun Modifier.movesSheet(sheet: SheetState): Modifier {
    val scope = rememberCoroutineScope()
    return draggable(
        rememberDraggableState(sheet::moveBy), Orientation.Vertical, onDragStarted = { sheet.hold() },
        onDragStopped = { velocity -> sheet.follow(scope.launch { sheet.rest(velocity) }) },
    )
}
