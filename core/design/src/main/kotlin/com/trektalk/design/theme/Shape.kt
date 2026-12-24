package com.trektalk.design.theme

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** How round corners are, for what is drawn by hand. Everything else uses the shapes of the theme. */
private object Corner {
    val tight = 4.dp
    val small = 6.dp
    val button = 8.dp
    val large = 12.dp
}

/** Nothing on the deck is as round as the SOS button, so it is found by its shape. */
internal val TrekTalkShapes = Shapes(
    extraSmall = RoundedCornerShape(Corner.tight),
    small = RoundedCornerShape(Corner.small),
    medium = RoundedCornerShape(Corner.button),
    large = RoundedCornerShape(Corner.large),
    extraLarge = RoundedCornerShape(Corner.large),
)

/** The main keys can be told apart by a thumb's glance, and without reading. */
object KeyShape {
    /** Goes ahead: the end has a point. */
    val Go: Shape = pointedShape()

    /** Ends something: nearly square. */
    val Stop: Shape = RoundedCornerShape(Corner.tight)
}

private const val POINT_PART = 0.28f

private fun pointedShape() = GenericShape { size, direction ->
    val point = (size.height.coerceAtLeast(0f) * POINT_PART).coerceAtMost(size.width.coerceAtLeast(0f) / 4)
    val round = (size.height.coerceAtLeast(0f) * 0.12f).coerceAtMost(point)
    fun x(value: Float) = if (direction == LayoutDirection.Rtl) size.width - value else value
    val shoulder = size.width - point
    moveTo(x(round), 0f)
    lineTo(x(shoulder - round), 0f)
    quadraticTo(x(shoulder), 0f, x(shoulder + round * 0.6f), round)
    lineTo(x(size.width - round * 0.4f), size.height / 2 - round)
    quadraticTo(x(size.width), size.height / 2, x(size.width - round * 0.4f), size.height / 2 + round)
    lineTo(x(shoulder + round * 0.6f), size.height - round)
    quadraticTo(x(shoulder), size.height, x(shoulder - round), size.height)
    lineTo(x(round), size.height)
    quadraticTo(x(0f), size.height, x(0f), size.height - round)
    lineTo(x(0f), round)
    quadraticTo(x(0f), 0f, x(round), 0f)
    close()
}
