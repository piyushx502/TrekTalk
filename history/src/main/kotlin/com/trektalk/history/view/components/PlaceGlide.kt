package com.trektalk.history.view.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.trektalk.design.components.FADE_MILLIS
import com.trektalk.design.components.shareOfWay
import kotlin.math.abs
import kotlinx.coroutines.flow.first

/** Under a finger, the mark goes most of its way in this time, so nobody sees it lag. After a tap it is calmer. */
private const val FINGER_MILLIS = 28.0
private const val TAP_MILLIS = 110.0

/** A finger that comes down far from the mark does not tear it along. */
private const val GRAB_MILLIS = 90.0
private const val LONGEST_FRAME_MILLIS = 40.0

/** So close to the goal, nobody sees a difference. Places are parts of the way, from 0 to 1. */
private const val CLOSE = 0.0002f

/**
 * The mark on the climb, and with it the one on the map. It glides to its goal instead of jumping from one recorded
 * point to the next, and never goes past it. All of this is read only while drawing.
 */
@Stable
internal class PlaceGlide(start: Float?) {
    /** Where the mark is drawn. It stays there while it disappears. */
    var at: Float by mutableFloatStateOf(start ?: 0f)
        private set
    var strength: Float by mutableFloatStateOf(if (start == null) 0f else 1f)
        private set
    private var isOn by mutableStateOf(start != null)
    private var pace = TAP_MILLIS

    /** Null as soon as nothing is chosen any more. */
    val mark: Float? get() = at.takeIf { isOn }

    fun step(goal: Float?, isHeld: Boolean, millis: Double) {
        val safeGoal = goal?.takeIf { it.isFinite() }
        val change = (millis / FADE_MILLIS).toFloat()
        isOn = safeGoal != null
        pace += ((if (isHeld) FINGER_MILLIS else TAP_MILLIS) - pace) * shareOfWay(millis, GRAB_MILLIS)
        if (safeGoal == null) {
            strength = (strength - change).coerceAtLeast(0f)
            return
        }
        // A new mark appears where it was asked for.
        val isThere = strength <= 0f || abs(safeGoal - at) < CLOSE
        at = if (isThere) safeGoal else at + (safeGoal - at) * shareOfWay(millis, pace).toFloat()
        strength = (strength + change).coerceAtMost(1f)
    }

    /** Without animations. */
    fun jump(goal: Float?) {
        val safeGoal = goal?.takeIf { it.isFinite() }
        isOn = safeGoal != null
        if (safeGoal != null) at = safeGoal
        strength = if (safeGoal == null) 0f else 1f
    }

    fun isAt(goal: Float?): Boolean {
        val safeGoal = goal?.takeIf { it.isFinite() }
        return if (safeGoal == null) !isOn && strength == 0f else isOn && at == safeGoal && strength == 1f
    }

    /** Goes on as long as the page is there. It rests while nothing moves. */
    suspend fun follow(hasAnimations: Boolean, isHeld: () -> Boolean, goal: () -> Float?) {
        var last = 0L
        while (true) {
            val want = goal()
            if (hasAnimations) {
                val frame = withFrameNanos { it }
                step(want, isHeld(), ((frame - last) / 1_000_000.0).coerceIn(0.0, LONGEST_FRAME_MILLIS))
                last = frame
            } else {
                jump(want)
            }
            if (isAt(want)) snapshotFlow { goal() }.first { it != want }
        }
    }
}
