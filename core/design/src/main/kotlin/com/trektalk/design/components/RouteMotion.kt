package com.trektalk.design.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.exp

/** Which share of its way something goes in a step, if it always goes the same share in the same time. */
fun shareOfWay(millis: Double, calm: Double): Double = 1 - exp(-millis / calm)

/** A mark appears and disappears in this time. */
const val FADE_MILLIS = 180.0

/**
 * Moves the map. It begins slowly as well, because it follows something that follows the goal. So it can never go past
 * the goal, and a change from calm to quick is not a jolt.
 */
internal class SightGlide(start: MapSight, private var calm: Double) {
    private var ahead = start
    var sight = start
        private set

    /** Goes most of the way in [calm] milliseconds. */
    fun step(goal: MapSight, millis: Double, calm: Double): MapSight {
        this.calm += (calm - this.calm) * shareOfWay(millis, CHANGE_MILLIS)
        ahead = ahead.towards(goal, millis, this.calm / 2)
        sight = sight.towards(ahead, millis, this.calm / 2)
        return sight
    }

    fun isAt(goal: MapSight, density: Float) = sight.isAt(goal, density) && ahead.isAt(goal, density)

    private companion object {
        const val CHANGE_MILLIS = 160.0
    }
}

/**
 * What of a route is pale, because a mark or a part is shown. The mark moves at once, but it comes and goes softly, and
 * so does everything that is pale. One thing goes before the next one comes.
 */
internal class RouteShade {
    var mark: Float? by mutableStateOf(null)
        private set
    private var part: ClosedFloatingPointRange<Float>? by mutableStateOf(null)
    private var drawn by mutableFloatStateOf(1f)

    /** From 0 to 1. */
    var strength = 0f
        private set

    val markStrength: Float get() = if (mark == null) 0f else strength

    val pale: List<ClosedFloatingPointRange<Float>>
        get() {
            val from = mark
            val shown = part
            return when {
                shown != null -> listOf(0f..shown.start, shown.endInclusive..1f)
                from != null -> listOf(from..drawn)
                else -> emptyList()
            }.filter { it.start < it.endInclusive }
        }

    fun step(want: RouteLook, millis: Double) {
        drawn = want.drawn
        if (strength <= 0f) {
            mark = null
            part = null
        }
        val isFree = mark == null && part == null
        val fits = when {
            want.part != null -> isFree || part == want.part
            want.mark != null -> isFree || mark != null
            else -> false
        }
        if (fits) {
            part = want.part
            mark = want.mark.takeIf { want.part == null }
        }
        strength = (strength + (millis / FADE_MILLIS).toFloat() * if (fits) 1 else -1).coerceIn(0f, 1f)
    }

    /** Without animations. */
    fun jump(want: RouteLook) {
        strength = 0f
        step(want, FADE_MILLIS)
    }

    fun isAt(want: RouteLook): Boolean = when {
        want.part != null -> part == want.part && strength == 1f
        want.mark != null -> mark == want.mark && strength == 1f
        else -> strength == 0f
    }
}
