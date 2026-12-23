package com.trektalk.history.view.components

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo

/** Below this part of its height, a card is only a strip that is about to close. It cannot be tapped. */
private const val LEAST_TOUCHED = 0.15f

/**
 * A card that is partly past a line. [top] and [bottom] are cut off, so what is left always ends at the line. Every
 * other value follows from how much is left.
 */
internal data class Fold(val top: Float, val bottom: Float, val full: Float) {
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
        fun at(y: Float, full: Float, topLine: Float, endLine: Float) = Fold(
            top = (topLine - y).coerceIn(0f, full), bottom = (y + full - endLine).coerceIn(0f, full), full = full,
        )
    }
}

/** How a month stands: [shift] is how far it is drawn from where the list has put it. */
internal data class MonthPlace(val shift: Float, val alpha: Float)

/**
 * A list pushes the locked month away when the [next] one comes. Here it stays and fades instead. All values are in
 * the same unit as [dp], which is one dp. [y] and [next] are where the list has put the two months.
 */
internal fun monthPlace(y: Float, next: Float?, endLine: Float, dp: Float): MonthPlace {
    val gone = if (next == null) 0f else 1 - soft(part(next, 6 * dp, 40 * dp))
    val hold = if (y < 0f) -y else 0f
    return MonthPlace(hold - 14 * dp * gone, (1 - gone) * soft(part(endLine - y, 20 * dp, 50 * dp)))
}

internal fun LazyListLayoutInfo.find(key: Any): LazyListItemInfo? = visibleItemsInfo.firstOrNull { it.key == key }

internal const val MONTH = "month"

internal fun LazyListLayoutInfo.months(): List<LazyListItemInfo> =
    visibleItemsInfo.filter { it.contentType == MONTH }.sortedBy { it.index }

/** The line below the locked month. */
internal fun LazyListLayoutInfo.topLine(): Float = months().firstOrNull()?.size?.toFloat() ?: 0f

internal fun LazyListLayoutInfo.fold(key: Any, gap: Float): Fold? = find(key)?.let {
    Fold.at(it.offset.toFloat(), it.size - gap, topLine(), viewportEndOffset.toFloat())
}
