package com.trektalk.history.view.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.trektalk.shared.domain.trek.FinishedTrek

/** A card takes so long to grow into its page, and to shrink back. */
const val GROW_MILLIS = 850

/** The map of a trek first comes close to the start. Then the route and the climb take so long to draw themselves. */
internal const val APPROACH_MILLIS = 450
internal const val DRAW_MILLIS = 2_700

/** So long after the finger has left the climb, the map shows the whole route again. */
internal const val LOOK_MILLIS = 1_600L

/** A folded card that is tapped takes so long to unfold. */
internal const val UNFOLD_MILLIS = 380

/** How far [value] is on the way between two others, from 0 to 1. */
internal fun part(value: Float, from: Float, to: Float): Float = ((value - from) / (to - from)).coerceIn(0f, 1f)

/** Begins and ends slowly, and never goes past the end. */
internal fun soft(part: Float): Float = part * part * (3 - 2 * part)

/** Like [soft], but even calmer at both ends. For long ways. */
internal fun calm(part: Float): Float = part * part * part * (part * (part * 6 - 15) + 10)

/** Cuts out one [area] of something larger. Touches outside of it do not count. */
internal data class Cutout(val area: Rect, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(area, CornerRadius(radius)))
}

/**
 * The card that grows into a page, and where it stood in the list. It outlives both screens, but not a turn of the
 * phone, after which the card is somewhere else.
 */
@Stable
class OpenCard {
    internal var trek: FinishedTrek? by mutableStateOf(null)
        private set
    internal var place: Rect by mutableStateOf(Rect.Zero)
        private set

    /** Only a tap on a card lets the page grow. A page that comes back with its tab is there at once. */
    internal var isOpening = false
        private set

    private val closed = mutableFloatStateOf(0f)
    private var part: State<Float> by mutableStateOf(closed)

    internal fun open(trek: FinishedTrek, place: Rect) {
        this.trek = trek
        this.place = place
        isOpening = true
    }

    internal fun isFor(trekId: Long) = trek?.trek?.id == trekId

    /** Null if the page was not opened from its card, or the phone was turned since. */
    internal fun placeOf(trekId: Long): Rect? = place.takeIf { isFor(trekId) }

    /** The card is not in the list while its page is on the way. */
    internal fun hides(trekId: Long) = isFor(trekId) && part.value > 0f

    internal fun follow(part: State<Float>) {
        this.part = part
    }

    internal fun arrived() {
        isOpening = false
    }

    internal fun left() {
        part = closed
    }
}
