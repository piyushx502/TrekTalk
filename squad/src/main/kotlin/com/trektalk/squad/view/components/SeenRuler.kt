package com.trektalk.squad.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.RulerHeight
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.drawRuler

/** Minutes on the ruler. Whoever was seen before that is beyond its end. */
internal const val SEEN_MINUTES = 15

private val MarkWidth = 6.dp

/** The time that has passed is darker than the rest of the ruler. */
private val PassedLine = 4.dp
private val RulerLine = 2.dp

/** Beyond the end there is room for the arrow, so every ruler ends at the same place. */
internal val ArrowRoom = 16.dp

/**
 * How long ago somebody was last seen, on a ruler from now to 15 minutes. An arrow past the end means longer ago.
 * [arrival] goes from 0 to 1 when the squad appears, and is read only while drawing. Screen readers skip the ruler,
 * because the same is written beside it.
 */
@Composable
internal fun SeenRuler(silentSeconds: Long, arrival: () -> Float, modifier: Modifier = Modifier) {
    val scale = MaterialTheme.colorScheme.outline
    val mark = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.height(RulerHeight + 10.dp).clearAndSetSemantics { }) {
        val room = ArrowRoom.toPx()
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val top = size.height - RulerHeight.toPx()
        val minutes = silentSeconds / 60f
        inset(left = if (isRtl) room else 0f, top = 0f, right = if (isRtl) 0f else room, bottom = 0f) {
            drawRuler(SEEN_MINUTES, longEvery = 5, scale, top)
            if (minutes <= SEEN_MINUTES) {
                val width = MarkWidth.toPx()
                val x = (size.width - width) * (minutes / SEEN_MINUTES).coerceAtLeast(0f) * arrival()
                val passed = PassedLine.toPx()
                drawRect(mark, Offset(alongRuler(0f, x), top + (RulerLine.toPx() - passed) / 2), Size(x, passed))
                drawRect(mark, Offset(alongRuler(x, width), 0f), Size(width, size.height))
            }
        }
        if (minutes > SEEN_MINUTES) drawArrow(mark, top, arrival())
    }
}

/** The whole time on the ruler has passed, so it is dark up to its end and goes on. */
private fun DrawScope.drawArrow(color: Color, top: Float, part: Float) {
    val line = PassedLine.toPx()
    val head = 12.dp.toPx()
    val middle = top + RulerLine.toPx() / 2
    val end = size.width * part
    val shaft = (end - head).coerceAtLeast(0f)
    drawRect(color, Offset(alongRuler(0f, shaft), middle - line / 2), Size(shaft, line))
    val arrow = Path().apply {
        moveTo(alongRuler(shaft), middle - head * 0.7f)
        lineTo(alongRuler(end), middle)
        lineTo(alongRuler(shaft), middle + head * 0.7f)
        close()
    }
    drawPath(arrow, color)
}
