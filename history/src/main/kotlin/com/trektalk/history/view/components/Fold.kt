package com.trektalk.history.view.components

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import com.trektalk.design.components.*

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

/** The same for the month with this [key] in the list. */
internal fun LazyListLayoutInfo.monthPlace(key: Any, dp: Float): MonthPlace {
    val here = find(key) ?: return MonthPlace(0f, 1f)
    val next = months().firstOrNull { it.index > here.index }
    return monthPlace(here.offset.toFloat(), next?.offset?.toFloat(), viewportEndOffset.toFloat(), dp)
}

internal const val MONTH = "month"

private fun LazyListLayoutInfo.months(): List<LazyListItemInfo> =
    visibleItemsInfo.filter { it.contentType == MONTH }.sortedBy { it.index }

/** How an item folds. The line above the list is below the locked month. */
internal fun LazyListLayoutInfo.fold(key: Any, gap: Float): Fold? =
    foldAt(key, gap, topLine = months().firstOrNull()?.size?.toFloat() ?: 0f)
