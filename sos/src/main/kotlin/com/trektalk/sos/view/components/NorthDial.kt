package com.trektalk.sos.view.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.Space
import com.trektalk.sos.R
import kotlin.math.abs

/** Has room for text in the middle, also beside an arrow that points down. */
internal val LargeDial = 288.dp

/**
 * North is always at the top, and says so, because the app has no compass: the dial never turns with the phone. Nor is
 * it mirrored where people read from right to left, because east stays east. What it shows must also be written in
 * words, because screen readers skip it. A large one has the [content] in the middle, any other a needle.
 */
@Composable
internal fun NorthDial(bearing: Double, size: Dp, content: (@Composable () -> Unit)? = null) = Column(
    Modifier, Arrangement.Top, Alignment.CenterHorizontally,
) {
    NorthLabel()
    // The point of an arrow to the north protrudes 6.dp above the ring, so keep Space.s (8.dp) clearance.
    Box(Modifier.padding(top = Space.s).size(size), Alignment.Center) {
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            val isLarge = size >= LargeDial
            drawScale(step = if (isLarge) 5 else 15, bearing)
            rotate(bearing.toFloat()) { if (isLarge) drawPointer() else drawNeedle() }
        }
        content?.invoke()
    }
}

/** It stands outside of the ring, so that the arrow never covers it. */
@Composable
private fun NorthLabel() {
    val density = LocalDensity.current
    val limited = Density(density.density, density.fontScale.coerceAtMost(LARGE_TEXT))
    CompositionLocalProvider(LocalDensity provides limited) {
        Text(
            stringResource(R.string.north), Modifier.clearAndSetSemantics { },
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** A ruler bent to a ring: a mark every [step] degrees, longer at the eight directions, the longest at north. */
private fun DrawScope.drawScale(step: Int, bearing: Double) {
    for (degrees in 0 until 360 step step) {
        // The arrow stands free.
        val besideArrow = abs((degrees - bearing + 540) % 360 - 180) < ARROW_GAP
        if (besideArrow && degrees != 0) continue
        val (length, width) = when {
            degrees == 0 -> 22.dp to 6.dp
            degrees % 90 == 0 -> 18.dp to 4.dp
            degrees % 45 == 0 -> 14.dp to 3.dp
            else -> 8.dp to 2.dp
        }
        val part = if (size.width.toDp() >= LargeDial) 1f else 0.6f
        rotate(degrees.toFloat()) {
            drawLine(
                Color.White, Offset(center.x, 0f), Offset(center.x, length.toPx() * part), width.toPx() * part,
            )
        }
    }
}

private const val ARROW_GAP = 9

/** An arrowhead on the ring, pointing away from the middle. Its point stands out a little. */
private fun DrawScope.drawPointer() = drawArrow(top = -6.dp.toPx(), length = 48.dp.toPx(), half = 23.dp.toPx())

/** From the middle to the ring. */
private fun DrawScope.drawNeedle() = drawArrow(top = 0f, length = size.height * 0.72f, half = size.width * 0.17f)

private fun DrawScope.drawArrow(top: Float, length: Float, half: Float) {
    val arrow = Path().apply {
        moveTo(center.x, top)
        lineTo(center.x + half, top + length)
        lineTo(center.x, top + length * 0.76f)
        lineTo(center.x - half, top + length)
        close()
    }
    drawPath(arrow, Color.White)
}
