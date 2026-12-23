package com.trektalk.history.view.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.choosesPlace
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.ClimbPoint

/** A flat walk must not look like a mountain. */
private const val LEAST_RANGE_METERS = 80.0

/** What a chosen place on the climb says, in words. */
@Composable
internal fun ClimbPoint.text(): String =
    stringResource(R.string.place_spoken, formatElevation(altitude), formatDistance(meters))

/**
 * The climb of a trek with its highest and its lowest place. A finger that slides along it chooses a place. [drawn] is
 * how much of it is there already, from 0 to 1, and is read only while drawing.
 */
@Composable
internal fun ClimbView(
    climb: List<ClimbPoint>, chosen: Int?, onChoose: (Int) -> Unit, drawn: () -> Float, height: Dp,
    modifier: Modifier = Modifier,
) {
    val page = LocalPageColors.current
    val heights = remember(climb) { climb.map { HeightPoint(it.meters, it.altitude) } }
    val top = remember(climb) { climb.indices.maxBy { climb[it].altitude } }
    val bottom = remember(climb) { climb.indices.minBy { climb[it].altitude } }
    val highest = formatElevation(climb[top].altitude)
    val lowest = formatElevation(climb[bottom].altitude)
    val description = stringResource(R.string.climb_chart, highest, lowest)
    val chosenText = chosen?.let(climb::getOrNull)?.text()
    val marked by rememberUpdatedState(chosen)
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr)
    Box(
        modifier.fillMaxWidth().height(height)
            .semantics {
                contentDescription = description
                if (chosenText != null) stateDescription = chosenText
            }
            .choosesPlace(heights, chosen, onChoose)
            .drawWithCache {
                val high = measurer.measure(highest, style)
                val low = measurer.measure(lowest, style)
                val isRtl = layoutDirection == LayoutDirection.Rtl
                val end = climb.last().meters
                val least = climb[bottom].altitude
                val range = (climb[top].altitude - least).coerceAtLeast(LEAST_RANGE_METERS)
                // The names of both places have room above and below the line.
                val gap = 5.dp.toPx()
                val first = high.size.height + gap
                val last = size.height - low.size.height - gap
                fun place(point: ClimbPoint): Offset {
                    val x = (point.meters / end * size.width).toFloat()
                    return Offset(
                        if (isRtl) size.width - x else x,
                        (last - (last - first) * (point.altitude - least) / range).toFloat(),
                    )
                }
                val line = Path()
                climb.forEachIndexed { i, point ->
                    place(point).let { if (i == 0) line.moveTo(it.x, it.y) else line.lineTo(it.x, it.y) }
                }
                val ground = Path().apply {
                    addPath(line)
                    lineTo(place(climb.last()).x, size.height)
                    lineTo(place(climb.first()).x, size.height)
                    close()
                }
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                fun beside(text: TextLayoutResult, at: Offset, y: Float) =
                    Offset((at.x - text.size.width / 2).coerceIn(0f, maxOf(0f, size.width - text.size.width)), y)
                val highAt = place(climb[top]).let { beside(high, it, it.y - gap - high.size.height) }
                val lowAt = place(climb[bottom]).let { beside(low, it, it.y + gap) }
                onDrawBehind {
                    val now = drawn()
                    val shown = size.width * now
                    clipRect(
                        left = if (isRtl) size.width - shown else 0f, right = if (isRtl) size.width else shown,
                    ) {
                        drawPath(ground, page.tile)
                        drawPath(line, page.route, style = stroke)
                    }
                    val names = soft(part(now, 0.7f, 1f))
                    drawText(high, page.content, highAt, names)
                    drawText(low, page.content, lowAt, names)
                    val at = marked?.let(climb::getOrNull)?.let(::place) ?: return@onDrawBehind
                    val thin = 2.dp.toPx()
                    drawRect(page.route, Offset(at.x - thin / 2, at.y), Size(thin, size.height - at.y))
                    drawCircle(page.route, 9.dp.toPx(), at)
                    drawCircle(page.card, 5.dp.toPx(), at)
                }
            },
    )
}
