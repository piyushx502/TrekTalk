package com.trektalk.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.Space

/**
 * Scrolls, and shows it: as long as something is hidden there is a bar at the side, and a line where the text is cut.
 * Without them, a text that ends cleanly above a button looks complete. The bar is [outside] of the edge, and stays
 * away from round corners by [ends].
 */
@Composable
fun Modifier.scrollsVisibly(
    color: Color, outside: Dp = 0.dp, state: ScrollState = rememberScrollState(), ends: Dp = 0.dp,
): Modifier {
    // They fade softly in and out. All of this is read only while drawing, or while it changes.
    val isHiding by remember(state) { derivedStateOf { state.maxValue in 1 until Int.MAX_VALUE } }
    val isCut by remember(state) { derivedStateOf { isHiding && state.canScrollForward } }
    val bar = animateFloatAsState(if (isHiding) 1f else 0f, if (isHiding) Flow.open() else Flow.gather(), label = "bar")
    val cut = animateFloatAsState(if (isCut) 1f else 0f, if (isCut) Flow.open() else Flow.gather(), label = "cut")
    return drawWithContent {
        drawContent()
        // Before the first layout, the largest value is not known.
        if (bar.value > 0f && state.maxValue < Int.MAX_VALUE) {
            val width = Space.xs.toPx()
            val end = ends.toPx()
            val room = (size.height - 2 * end).coerceAtLeast(0f)
            val part = room / (size.height + state.maxValue)
            val x = size.width - width + outside.toPx()
            drawRoundRect(
                color,
                Offset(mirrored(x, width), end + state.value * part),
                Size(width, size.height * part), CornerRadius(width / 2), alpha = bar.value,
            )
            if (cut.value > 0f) {
                val line = Line.rule.toPx()
                drawRect(color, Offset(0f, size.height - line), Size(size.width, line), alpha = cut.value)
            }
        }
    }.verticalScroll(state)
}

/** Mirrors a place where people read from right to left. */
private fun DrawScope.mirrored(x: Float, width: Float): Float =
    if (layoutDirection == LayoutDirection.Rtl) size.width - x - width else x
