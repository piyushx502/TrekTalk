package com.trektalk.design.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection

/** How high it was after so many metres of the way. */
@Immutable
data class HeightPoint(val meters: Double, val altitude: Double)

/**
 * A tap or a slide along the climb chooses the nearest place. Sliding up or down still scrolls. With a screen reader,
 * the volume keys or a swipe move the mark. [onSlide] says exactly where on the way a finger is, from 0 to 1, and null
 * once it has left.
 */
@Composable
fun Modifier.choosesPlace(
    heights: List<HeightPoint>, chosen: Int?, onSlide: (Float?) -> Unit = {}, onChoose: (Int) -> Unit,
): Modifier {
    if (heights.isEmpty()) return this
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val current by rememberUpdatedState(chosen)
    val choose by rememberUpdatedState(onChoose)
    val slide by rememberUpdatedState(onSlide)
    return this
        .semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(
                (current ?: 0).toFloat(), 0f..heights.lastIndex.toFloat(), steps = CHOICE_STEPS,
            )
            setProgress { value ->
                choose(value.toInt().coerceIn(0, heights.lastIndex))
                true
            }
        }
        .pointerInput(heights, isRtl) {
            fun part(x: Float) =
                if (size.width <= 0) 0f else ((if (isRtl) size.width - x else x) / size.width).coerceIn(0f, 1f)
            fun chooseAt(x: Float) {
                val nearest = heights.nearest(part(x) * heights.last().meters)
                val before = current?.let(heights::getOrNull)
                if (before != null && (before.meters / 1000).toInt() != (heights[nearest].meters / 1000).toInt()) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                if (nearest != current) choose(nearest)
            }
            fun slideTo(x: Float) {
                slide(part(x))
                chooseAt(x)
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                if (first != null) {
                    try {
                        slideTo(first.position.x)
                        horizontalDrag(first.id) {
                            slideTo(it.position.x)
                            it.consume()
                        }
                    } finally {
                        slide(null)
                    }
                } else if (currentEvent.changes.none { it.isConsumed }) {
                    chooseAt(down.position.x)
                }
            }
        }
}

/** The place that is nearest to so many [meters] of the way. */
internal fun List<HeightPoint>.nearest(meters: Double): Int {
    if (size <= 1) return 0
    val found = binarySearchBy(meters) { it.meters }
    if (found >= 0) return found
    val after = (-found - 1).coerceIn(0, lastIndex)
    val before = (after - 1).coerceAtLeast(0)
    return if (meters - this[before].meters <= this[after].meters - meters) before else after
}

/** So many places can be reached with a screen reader. */
private const val CHOICE_STEPS = 19
