package com.trektalk.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalDeckColors
import kotlin.math.ceil

/** How high it was after so many metres of the way. */
@Immutable
data class HeightPoint(val meters: Double, val altitude: Double)

/** A flat walk must not look like a mountain, so the drawing is never stretched to less than this. */
private const val LEAST_RANGE_METERS = 80.0

private const val DRAW_MILLIS = 600
private val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

private val MARK_STEPS = listOf(0.1, 0.5, 1.0, 2.0, 5.0, 10.0, 25.0, 50.0)

/** Kilometres between two marks, so that there are neither two nor fifty of them. */
private fun markKilometers(kilometers: Double): Double =
    MARK_STEPS.first { kilometers / it <= 16 || it == 50.0 }

/**
 * The climb of a trek, standing on a ruler of kilometres. With [onChoose], a finger that slides along it chooses a
 * place, and [chosen] is marked. [description] says what it is, and [chosenText] what is at the chosen place.
 */
@Composable
fun ClimbChart(
    heights: List<HeightPoint>,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 132.dp,
    chosen: Int? = null,
    chosenText: String? = null,
    onChoose: ((Int) -> Unit)? = null,
) {
    if (heights.size < 2 || heights.last().meters <= 0.0) return
    val deck = LocalDeckColors.current
    // Only the first time. Coming back or turning the phone shows it at once.
    var wasDrawn by rememberSaveable { mutableStateOf(false) }
    val drawn = remember { Animatable(if (wasDrawn) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (wasDrawn) return@LaunchedEffect
        drawn.animateTo(1f, tween(DRAW_MILLIS, easing = Decelerate))
        wasDrawn = true
    }
    val marked by rememberUpdatedState(chosen)
    Box(
        modifier.fillMaxWidth().height(height)
            .semantics {
                contentDescription = description
                if (chosenText != null) stateDescription = chosenText
            }
            .then(if (onChoose != null) Modifier.choosesPlace(heights, chosen, onChoose = onChoose) else Modifier)
            .drawWithCache {
                val end = heights.last().meters
                val lowest = heights.minOf { it.altitude }
                val range = (heights.maxOf { it.altitude } - lowest).coerceAtLeast(LEAST_RANGE_METERS)
                val base = (size.height - RulerHeight.toPx()).coerceAtLeast(0f)
                val room = (base - 14.dp.toPx()).coerceAtLeast(0f) // For the mark, which is wider than the line.
                fun place(point: HeightPoint) = Offset(
                    (point.meters / end * size.width).toFloat().let {
                        if (layoutDirection == LayoutDirection.Rtl) size.width - it else it
                    },
                    // The lowest place still has some ground below it.
                    (base - room * (0.12 + 0.88 * (point.altitude - lowest) / range)).toFloat(),
                )
                val line = Path()
                heights.forEachIndexed { i, point ->
                    val at = place(point)
                    if (i == 0) line.moveTo(at.x, at.y) else line.lineTo(at.x, at.y)
                }
                val ground = Path().apply {
                    addPath(line)
                    lineTo(place(heights.last()).x, base)
                    lineTo(place(heights.first()).x, base)
                    close()
                }
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val kilometers = end / 1000
                val mark = markKilometers(kilometers)
                onDrawBehind {
                    val shown = size.width * drawn.value
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    clipRect(left = if (isRtl) size.width - shown else 0f, right = if (isRtl) size.width else shown) {
                        drawPath(ground, deck.recess)
                        drawPath(line, deck.content, style = stroke)
                    }
                    drawKilometers(kilometers, mark, base, deck.content)
                    val at = marked?.let(heights::getOrNull)?.let(::place) ?: return@onDrawBehind
                    val thin = 2.dp.toPx()
                    drawRect(deck.content, Offset(at.x - thin / 2, 0f), Size(thin, size.height))
                    val half = 8.dp.toPx()
                    drawRect(deck.content, Offset(at.x - half, at.y - half), Size(2 * half, 2 * half))
                    val inner = 5.dp.toPx()
                    drawRect(deck.paleKey, Offset(at.x - inner, at.y - inner), Size(2 * inner, 2 * inner))
                }
            },
    )
}

private fun DrawScope.drawKilometers(kilometers: Double, mark: Double, base: Float, color: Color) {
    if (!kilometers.isFinite() || kilometers <= 0.0 || mark <= 0.0) return
    // The way does not end on a mark, so the marks are laid on their own ruler inside the line.
    val rawSteps = ceil(kilometers / mark)
    val steps = if (rawSteps.isFinite()) rawSteps.coerceIn(1.0, 500.0).toInt() else return
    val full = (size.width * (steps * mark / kilometers)).toFloat()
    val line = 2.dp.toPx()
    drawRect(color, Offset(0f, base), Size(size.width, line))
    for (step in 0..steps) {
        val x = full * step / steps
        if (x > size.width - line) break
        val length = (if (step % 5 == 0) 11.dp else 6.dp).toPx()
        drawRect(color, Offset(alongRuler(x, line), base), Size(line, length))
    }
}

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
