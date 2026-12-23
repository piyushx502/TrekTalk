package com.trektalk.app.view.components

import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** How thick the bar is, and how far its bump around Talk rises above it. */
internal const val BAR_THICK = 76f
internal const val BUMP = 13f

/** Talk reaches from here, above the edge of the bar, to 56 below it. */
internal const val TALK_TOP = -10f
internal const val TALK_SIZE = 66f

/**
 * The bar is thought of as lying: `along` counts from the middle of Talk in the direction of reading, `down` from the
 * edge that faces the page. This puts it on the screen, lying below the page or standing beside it. [unit] is how
 * large one step of the drawing is.
 */
internal class BarSpace(val length: Float, val isUpright: Boolean, val isRtl: Boolean, val unit: Dp) {
    val width: Dp = unit * if (isUpright) BAR_THICK + BUMP else length
    val height: Dp = unit * if (isUpright) length else BAR_THICK + BUMP

    private fun x(along: Float, down: Float) = when {
        isUpright -> if (isRtl) BUMP + down else BAR_THICK - down
        else -> length / 2 + if (isRtl) -along else along
    }

    private fun y(along: Float, down: Float) = if (isUpright) length / 2 + along else BUMP + down

    /** Where a point is on the screen, in units. */
    fun point(along: Float, down: Float) = Offset(x(along, down), y(along, down))

    /** Where a part of the bar is for a finger. */
    fun Modifier.part(along: Float, size: Float, down: Float, depth: Float): Modifier {
        val a = point(along, down)
        val b = point(along + size, down + depth)
        return absoluteOffset(unit * minOf(a.x, b.x), unit * minOf(a.y, b.y))
            .requiredSize(unit * abs(a.x - b.x), unit * abs(a.y - b.y))
    }

    /** Draws something that was thought of as lying. Not for texts and icons, which would be turned too. */
    fun DrawScope.lying(draw: DrawScope.() -> Unit) {
        val px = unit.toPx()
        withTransform({ lay(px) }, draw)
    }

    private fun DrawTransform.lay(px: Float) {
        val middle = point(0f, 0f) * px
        translate(middle.x, middle.y)
        if (isUpright) {
            if (isRtl) scale(-1f, 1f, Offset.Zero)
            rotate(90f, Offset.Zero)
        } else if (isRtl) {
            scale(-1f, 1f, Offset.Zero)
        }
        scale(px, px, Offset.Zero)
    }

    companion object {
        /** On a wider screen the bar does not grow any more. The way past Talk would take too long. */
        const val MOST_LENGTH = 380f
        val Lying = 1.dp

        /** Beside the page there is room for a larger bar, and names must fit across it. */
        val Upright = 1.1.dp
    }
}
