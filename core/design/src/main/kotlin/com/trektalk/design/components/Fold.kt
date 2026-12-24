package com.trektalk.design.components

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** How far [value] is on the way between two others, from 0 to 1. */
fun part(value: Float, from: Float, to: Float): Float =
    if (to == from) {
        if (value >= to) 1f else 0f
    } else {
        ((value - from) / (to - from)).coerceIn(0f, 1f)
    }

/** Begins and ends slowly, and never goes past the end. */
fun soft(part: Float): Float = part * part * (3 - 2 * part)

/** Cuts out one [area] of something larger. Touches outside of it do not count. */
data class Cutout(val area: Rect, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(area, CornerRadius(radius)))
}

/** Below this part of its height, a card is only a strip that is about to close. It cannot be tapped. */
private const val LEAST_TOUCHED = 0.15f

/**
 * A card that is partly past a line. [top] and [bottom] are cut off, so what is left always ends at the line. Every
 * other value follows from how much is left.
 */
data class Fold(val top: Float, val bottom: Float, val full: Float) {
    val height: Float get() = (full - top - bottom).coerceAtLeast(0f)
    val left: Float get() = if (full > 0f) height / full else 0f
    val isFolded: Boolean get() = top > 0f || bottom > 0f
    val canBeTouched: Boolean get() = left > LEAST_TOUCHED

    /** The card, which vanishes just before it is closed. */
    val alpha: Float get() = soft(part(left, 0f, 0.14f))
    val contentAlpha: Float get() = soft(part(left, 0.1f, 0.3f))

    /** The day, the time and the climb. */
    val detailAlpha: Float get() = soft(part(left, 0.62f, 0.95f))
    val distanceScale: Float get() = 0.55f + 0.45f * soft(part(left, 0.2f, 0.85f))
    val width: Float get() = 0.94f + 0.06f * soft(left)

    /** The content stays in the middle of what is left. */
    val shift: Float get() = (top - bottom) / 2

    companion object {
        /** A card at [y] with this [full] height, between the line below the month and the one above the tabs. */
        fun at(y: Float, full: Float, topLine: Float, endLine: Float): Fold {
            val safeFull = full.coerceAtLeast(0f)
            return Fold(
                top = (topLine - y).coerceIn(0f, safeFull),
                bottom = (y + safeFull - endLine).coerceIn(0f, safeFull),
                full = safeFull,
            )
        }
    }
}

fun LazyListLayoutInfo.find(key: Any): LazyListItemInfo? = visibleItemsInfo.firstOrNull { it.key == key }

/** How the item with this [key] folds. Below it are [gap] pixels of room, and [topLine] is the line above the list. */
fun LazyListLayoutInfo.foldAt(key: Any, gap: Float, topLine: Float): Fold? = find(key)?.let {
    Fold.at(it.offset.toFloat(), it.size - gap, topLine, viewportEndOffset.toFloat())
}
