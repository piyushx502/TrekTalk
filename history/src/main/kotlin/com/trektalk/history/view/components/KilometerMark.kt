package com.trektalk.history.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.find
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.flowing
import com.trektalk.design.theme.following
import com.trektalk.design.theme.leading
import kotlinx.coroutines.flow.collectLatest

/**
 * The ground of the chosen kilometre, which flows from one row to the next. While it is on its way, [from] is where
 * it left, which can be between two rows, and the list draws it. Otherwise the row [at] draws it, so that it folds with
 * the row.
 */
@Stable
internal class KilometerMark(first: Int?) {
    var at by mutableStateOf(first)
        private set
    var from by mutableStateOf<Float?>(null)
        private set
    val shown = Animatable(if (first == null) 0f else 1f)
    val way = Animatable(1f)

    suspend fun goTo(goal: Int?) {
        if (goal == null) {
            from = null
            shown.animateTo(0f, Flow.gather())
            at = null
            return
        }
        val last = at
        if (last == null) {
            at = goal
            shown.animateTo(1f, Flow.open())
            return
        }
        if (last != goal) {
            // Halfway to another row it turns around from where it is.
            val now = from?.let { it + (last - it) * (leading(way.value) + following(way.value)) / 2 }
            way.snapTo(0f)
            from = now ?: last.toFloat()
            at = goal
        }
        shown.snapTo(1f)
        // Even in time, because flowing shapes it itself.
        if (from != null) way.animateTo(1f, tween(GLIDE_MILLIS, easing = LinearEasing))
        from = null
    }
}

@Composable
internal fun rememberKilometerMark(marked: () -> Marked): KilometerMark {
    val mark = remember { KilometerMark(marked().kilometer) }
    LaunchedEffect(mark, marked) { snapshotFlow { marked().kilometer }.collectLatest { mark.goTo(it) } }
    return mark
}

/** The mark on its way, behind the rows. */
internal fun DrawScope.drawKilometerMark(folding: Folding, mark: KilometerMark, color: Color, edge: Float) {
    val from = mark.from ?: return
    val to = mark.at ?: return
    val info = folding.list.layoutInfo
    // Any row that can be seen tells where the others are. Every row but the last is as high as the next one.
    val rows = listOf(from.toInt(), from.toInt() + 1, to).mapNotNull { row ->
        info.find(kilometerKey(row))?.let { row to it }
    }
    val rowHeight = rows.minOfOrNull { it.second.size }?.toFloat() ?: return
    val (index, seen) = rows.first()
    val start = seen.offset + (from - index) * rowHeight
    val end = seen.offset + (to - index) * rowHeight
    val left = Space.l.toPx() + edge
    fun row(top: Float) = Rect(left, top, size.width - left, top + rowHeight)
    val box = flowing(row(start), row(end), mark.way.value)
    drawRoundRect(color, box.topLeft, box.size, CornerRadius(18.dp.toPx()))
}
