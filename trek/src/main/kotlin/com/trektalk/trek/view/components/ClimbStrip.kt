package com.trektalk.trek.view.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.isPanelBeside
import com.trektalk.design.components.tabRoom
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.climb
import com.trektalk.trek.R
import kotlin.coroutines.CoroutineContext
import kotlin.math.floor
import kotlinx.coroutines.withContext

/** On a shorter way, the wobble of GPS would look like hills. */
private const val LEAST_METERS = 500.0

/** A flat walk must not look like a mountain, so the drawing is never stretched to less than this. */
private const val LEAST_RANGE_METERS = 80.0

/** The lowest place still has some ground below it. */
private const val LOWEST = 0.12

private val STRIP_HEIGHT = 78.dp

/** The line of the kilometres is so far below the upper edge. */
private val BASE = 68.dp

/** Half of the dot with its edge, and the least distance of its middle from the upper edge and the end. */
private val DOT = 8.dp
private val DOT_ROOM = 12.dp

/** Kilometres between two marks. */
private val MARK_STEPS = listOf(0.1, 0.5, 1.0, 2.0, 5.0, 10.0, 25.0, 50.0)
private const val MOST_MARKS = 16
private const val LONG_EVERY = 5

/**
 * The height along the way walked so far. The dot at its end is where the phone is now. Without [heights] there is only
 * a pale line, but the strip is as high as always, so that nothing beside it moves when the first ones come.
 */
@Composable
internal fun ClimbStrip(heights: List<HeightPoint>, modifier: Modifier = Modifier) {
    val title = stringResource(R.string.climb_so_far)
    val colors = LocalPageColors.current
    var titleSize by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier.fillMaxWidth().height(STRIP_HEIGHT).clearAndSetSemantics { contentDescription = title }
            .drawWithCache {
                val base = BASE.toPx()
                val end = size.width - DOT_ROOM.toPx()
                val names = Size(titleSize.width + DOT.toPx(), titleSize.height + DOT.toPx() / 2)
                val places = climbLine(heights, end, base, DOT_ROOM.toPx(), names)
                val line = Path()
                places.forEachIndexed { i, at -> if (i == 0) line.moveTo(at.x, at.y) else line.lineTo(at.x, at.y) }
                val ground = Path().apply {
                    if (places.isEmpty()) return@apply
                    addPath(line)
                    lineTo(places.last().x, base)
                    lineTo(places.first().x, base)
                    close()
                }
                val marks = if (places.isEmpty()) emptyList() else kilometerMarks(heights.last().meters / 1000)
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val thin = 1.6.dp.toPx()
                onDrawBehind {
                    // Where people read from right to left, the way begins at the right.
                    scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                        if (places.isEmpty()) {
                            val from = Offset(Space.xs.toPx(), base)
                            val to = Offset(size.width - from.x, base)
                            drawLine(colors.tile, from, to, 4.dp.toPx(), StrokeCap.Round)
                            return@scale
                        }
                        drawPath(ground, colors.tile)
                        drawPath(line, colors.route, style = stroke)
                        drawRect(colors.route, Offset(0f, base - thin / 2), Size(end, thin))
                        marks.forEachIndexed { i, part ->
                            val length = (if (i % LONG_EVERY == 0) 9.dp else 5.dp).toPx()
                            val x = (end * part).coerceAtMost(end - thin)
                            drawRect(colors.route, Offset(x, base), Size(thin, length))
                        }
                        drawCircle(colors.ground, DOT.toPx(), places.last())
                        drawCircle(colors.route, 5.5.dp.toPx(), places.last())
                    }
                }
            },
    ) {
        Text(
            title, Modifier.onSizeChanged { titleSize = it }.padding(start = Space.xs),
            color = colors.quiet, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/**
 * Where the line of the climb goes: from 0 to [end], above [base] and not higher than [top]. It is as high as it can be
 * without running through the [title] at its start. Without a way there is no line.
 */
internal fun climbLine(heights: List<HeightPoint>, end: Float, base: Float, top: Float, title: Size): List<Offset> {
    val way = heights.lastOrNull()?.meters ?: 0.0
    if (heights.size < 2 || way <= 0.0 || end <= 0f) return emptyList()
    val lowest = heights.minOf { it.altitude }
    val range = (heights.maxOf { it.altitude } - lowest).coerceAtLeast(LEAST_RANGE_METERS)
    val parts = heights.map {
        (it.meters / way * end).toFloat() to LOWEST + (1 - LOWEST) * (it.altitude - lowest) / range
    }
    // The first place beyond the title counts too, because the line to it begins below the title.
    val pastTitle = parts.indexOfFirst { it.first > title.width }.takeIf { it >= 0 } ?: parts.lastIndex
    val highestAtTitle = parts.take(pastTitle + 1).maxOf { it.second }
    val room = minOf((base - top).toDouble(), (base - title.height) / highestAtTitle).coerceAtLeast(0.0)
    return parts.map { (x, part) -> Offset(x, (base - room * part).toFloat()) }
}

/** Where on a way of so many [kilometers] the marks stand, from 0 to 1. There are neither two nor fifty of them. */
internal fun kilometerMarks(kilometers: Double): List<Float> {
    if (!kilometers.isFinite() || kilometers <= 0.0) return emptyList()
    val step = MARK_STEPS.firstOrNull { kilometers / it <= MOST_MARKS } ?: MARK_STEPS.last()
    return List(floor(kilometers / step).toInt() + 1) { (it * step / kilometers).toFloat() }
}

/** On a small phone or with large text, the map needs the height more than the climb does. */
@Composable
internal fun hasRoomForClimb(): Boolean {
    val window = LocalWindowInfo.current.containerDpSize
    val least = if (isPanelBeside(window.width, window.height)) 520.dp else 692.dp
    return window.height - tabRoom() >= least * LocalDensity.current.fontScale.coerceAtLeast(1f)
}

/**
 * The climb of these [points], or nothing if there are too few heights. It is worked out in the [background] and only
 * when a point is added, because a long trek has thousands of them.
 */
@Composable
internal fun rememberClimb(points: List<TrackPoint>?, background: CoroutineContext): List<HeightPoint> {
    val heights by produceState(emptyList<HeightPoint>(), points, background) {
        value = if (points == null) {
            emptyList()
        } else {
            withContext(background) {
                climb(points).takeIf { it.isNotEmpty() && it.last().meters >= LEAST_METERS }.orEmpty()
                    .map { HeightPoint(it.meters, it.altitude) }
            }
        }
    }
    return heights
}
