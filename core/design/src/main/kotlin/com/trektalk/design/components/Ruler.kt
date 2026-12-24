package com.trektalk.design.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Thickness of the line and of the marks. */
private val RulerLine = 2.dp
private val ShortMark = 6.dp
private val LongMark = 11.dp

/** The end of the scale stands up. A talk cannot go past it. */
private val EndStop = 4.dp

/** How much height the line and its marks take below what stands on them. */
val RulerHeight = LongMark + RulerLine

/** Mirrors a place along the ruler where people read from right to left. */
fun DrawScope.alongRuler(x: Float, width: Float = 0f): Float =
    if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x

/**
 * The ruler that everything measured stands on: a line with [steps] marks below it, every [longEvery]th one longer. Its
 * upper edge is at [top]. The last mark is at the very end of the line.
 */
fun DrawScope.drawRuler(steps: Int, longEvery: Int, color: Color, top: Float = size.height - RulerHeight.toPx()) {
    val line = RulerLine.toPx()
    drawRect(color, Offset(0f, top), Size(size.width, line))
    if (steps <= 0 || longEvery <= 0) return
    val gap = (size.width - line).coerceAtLeast(0f) / steps
    // Marks that nearly touch would look like a second line.
    val shows = if (gap < 3 * line) longEvery else 1
    for (step in 0..steps step shows) {
        val height = (if (step % longEvery == 0) LongMark else ShortMark).toPx()
        drawRect(color, Offset(alongRuler(step * gap, line), top), Size(line, height))
    }
}

/**
 * A bar that fills up on a ruler, for a talk or a download. [fraction] is read only while drawing. What it means must
 * also be written in words, because screen readers skip it.
 */
@Composable
fun RulerBar(
    fraction: () -> Float,
    steps: Int,
    longEvery: Int,
    color: Color,
    ruler: Color,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp,
) = Canvas(modifier.fillMaxWidth().height(height).clearAndSetSemantics { }) {
    val top = size.height - RulerHeight.toPx()
    val stop = EndStop.toPx()
    val filled = (size.width - stop) * fraction().coerceIn(0f, 1f)
    drawRect(color, Offset(alongRuler(0f, filled), top * 0.25f), Size(filled, top * 0.75f))
    drawRuler(steps, longEvery, ruler, top)
    drawRect(ruler, Offset(alongRuler(size.width - stop, stop), 0f), Size(stop, size.height))
}
