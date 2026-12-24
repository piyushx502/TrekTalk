package com.trektalk.history.view.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.HeightPoint
import com.trektalk.design.components.choosesPlace
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.part
import com.trektalk.design.components.soft
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.PageColors
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.ClimbPoint
import com.trektalk.shared.domain.trek.Slope
import kotlinx.coroutines.flow.collectLatest

/** A flat walk must not look like a mountain. */
private const val LEAST_RANGE_METERS = 80.0

/** What a chosen place on the climb says, in words. */
@Composable
internal fun ClimbPoint.text(): String =
    stringResource(R.string.place_spoken, formatElevation(altitude), formatDistance(meters), clockText(time))

/** The lines of the climb, already as large as they are drawn. */
private class ClimbShape(scope: CacheDrawScope, private val climb: List<ClimbPoint>) {
    private val width = scope.size.width
    private val isRtl = scope.layoutDirection == LayoutDirection.Rtl
    private val end = climb.last().meters
    private val least = climb.minOf { it.altitude }
    private val range = (climb.maxOf { it.altitude } - least).coerceAtLeast(LEAST_RANGE_METERS)

    // The mark is wider than the line, and the lowest place still has some ground below it.
    private val first = with(scope) { 14.dp.toPx() }
    private val last = with(scope) { size.height - 16.dp.toPx() }

    fun x(meters: Double): Float =
        (if (end > 0.0) meters / end * width else 0.0).toFloat().let { if (isRtl) width - it else it }

    fun place(point: ClimbPoint) = place(point.meters, point.altitude)

    private fun place(meters: Double, altitude: Double) =
        Offset(x(meters), (last - (last - first) * (altitude - least) / range).toFloat())

    /** A place between two points lies on the line between them. */
    fun place(part: Float): Offset {
        val meters = part * end
        val next = climb.binarySearchBy(meters) { it.meters }.let { if (it >= 0) it else -it - 1 }
        if (next !in 1..climb.lastIndex) return place(climb[next.coerceIn(0, climb.lastIndex)])
        val from = climb[next - 1]
        val to = climb[next]
        val along = (meters - from.meters) / (to.meters - from.meters)
        return place(meters, from.altitude + (to.altitude - from.altitude) * along)
    }

    val line = Path().apply {
        climb.forEachIndexed { i, point -> place(point).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
    }
    val ground = Path().apply {
        addPath(line)
        lineTo(place(climb.last()).x, scope.size.height)
        lineTo(place(climb.first()).x, scope.size.height)
        close()
    }
}

/** What stands over the mark. Its [width] only ever grows, so it does not twitch with each new number. */
private class PlaceLabel {
    var lines by mutableStateOf(emptyList<TextLayoutResult>())
        private set
    var width by mutableIntStateOf(0)
        private set

    fun show(lines: List<TextLayoutResult>) {
        this.lines = lines
        width = maxOf(width, lines.maxOf { it.size.width })
    }
}

/**
 * The climb of a trek. Its colours say how steep it is. A finger that slides along it chooses a place, whose height,
 * distance and time stand above it. The mark itself is where [glide] is. [drawn] is how much of the climb is there
 * already, from 0 to 1, and [above] how much room there is over it. All of these are read only while drawing.
 */
@Composable
internal fun ClimbView(
    climb: List<ClimbPoint>, slopes: List<Slope>, chosen: Int?, glide: PlaceGlide, onChoose: (Int) -> Unit,
    onSlide: (Float?) -> Unit, drawn: () -> Float, above: () -> Float, height: Dp, modifier: Modifier = Modifier,
) {
    val page = LocalPageColors.current
    if (climb.size < 2 || climb.last().meters <= 0.0) return
    val heights = remember(climb) { climb.map { HeightPoint(it.meters, it.altitude) } }
    val description = remember(climb) { climb.maxOf { it.altitude } to climb.minOf { it.altitude } }.let {
        stringResource(R.string.climb_chart, formatElevation(it.first), formatElevation(it.second))
    }
    val point = chosen?.let(climb::getOrNull)
    val chosenText = point?.text()
    val label = rememberLabel(point, page)
    Box(
        modifier.fillMaxWidth().height(height)
            .semantics {
                contentDescription = description
                if (chosenText != null) stateDescription = chosenText
            }
            .choosesPlace(heights, chosen, onSlide, onChoose),
    ) {
        // The climb has its own layer, so it is not drawn again while only the mark moves.
        Spacer(
            Modifier.matchParentSize().graphicsLayer().drawWithCache {
                val shape = ClimbShape(this, climb)
                val stroke = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    val until = drawn() * climb.last().meters
                    for (slope in slopes) {
                        if (slope.from >= until) break
                        val a = shape.x(slope.from)
                        val b = shape.x(minOf(slope.to, until))
                        val kind = slope.steepness.ordinal
                        clipRect(minOf(a, b), -size.height, maxOf(a, b), size.height) {
                            drawPath(shape.ground, page.steepGround[kind])
                            drawPath(shape.line, page.steepness[kind], style = stroke)
                        }
                    }
                }
            },
        )
        ClimbMark(climb, glide, label, above, Modifier.matchParentSize())
    }
}

/** The words over the mark. They stay while it disappears. */
@Composable
private fun rememberLabel(point: ClimbPoint?, page: PageColors): PlaceLabel {
    val measurer = rememberTextMeasurer()
    val large = MaterialTheme.typography.titleSmall.copy(color = page.onKey, fontFeatureSettings = "tnum")
    val small = MaterialTheme.typography.bodySmall.copy(color = page.onKey, fontFeatureSettings = "tnum")
    val label = remember(large, small) { PlaceLabel() }
    if (point != null) {
        val high = stringResource(R.string.place_high, formatElevation(point.altitude))
        val where = stringResource(R.string.place_when, formatDistance(point.meters), clockText(point.time))
        val lines = remember(high, where, large, small) {
            listOf(measurer.measure(high, large), measurer.measure(where, small))
        }
        SideEffect { label.show(lines) }
    }
    return label
}

@Composable
private fun ClimbMark(
    climb: List<ClimbPoint>, glide: PlaceGlide, label: PlaceLabel, above: () -> Float, modifier: Modifier,
) {
    val page = LocalPageColors.current
    var width by remember { mutableIntStateOf(0) }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val room = with(LocalDensity.current) { (LabelGap + LabelEdge * 2).toPx() }
    // Only where there is no room over the mark, the label stands beside it. It then changes sides softly.
    val side = remember { Animatable(1f) }
    LaunchedEffect(glide, label, isRtl, room) {
        snapshotFlow { sideOf(if (isRtl) 1 - glide.at else glide.at, width, label.width + room, side.targetValue) }
            .collectLatest { side.animateTo(it, tween(SIDE_MILLIS, easing = FastOutSlowInEasing)) }
    }
    Spacer(
        modifier.onSizeChanged { width = it.width }.drawWithCache {
            val shape = ClimbShape(this, climb)
            onDrawBehind {
                val alpha = glide.strength
                if (alpha <= 0f) return@onDrawBehind
                val at = shape.place(glide.at)
                val thin = 2.dp.toPx()
                drawRect(page.content, Offset(at.x - thin / 2, at.y), Size(thin, size.height - at.y), alpha)
                drawCircle(page.content, 9.dp.toPx(), at, alpha)
                drawCircle(page.ground, 5.dp.toPx(), at, alpha)
                if (label.lines.isNotEmpty()) drawLabel(label, at, above(), side.value, alpha, page)
            }
        },
    )
}

private const val SIDE_MILLIS = 240
private val LabelGap = 16.dp
private val LabelEdge = 12.dp

/** 1 is right of the mark and -1 left of it. It changes only when there is no room any more. */
internal fun sideOf(part: Float, width: Int, needed: Float, now: Float): Float {
    val x = part * width
    return when {
        width == 0 -> now
        now > 0 && x + needed > width && x >= needed -> -1f
        now < 0 && x < needed && x + needed <= width -> 1f
        else -> now
    }
}

/**
 * Where the label begins, if the mark is [at]. It stands over the mark. The less room there is [above] the drawing, the
 * more it moves to the [side], so it neither covers the mark nor jumps.
 */
internal fun labelCorner(at: Offset, room: Size, width: Float, above: Float, side: Float, gap: Float): Offset {
    val over = at.y - gap - room.height
    val y = maxOf(over, -above)
    // It may come a little closer to the mark before it has to go aside.
    val aside = soft(part(y - over, 0f, gap / 2))
    val x = at.x - room.width / 2 + side * aside * (room.width / 2 + gap)
    return Offset(x.coerceIn(0f, (width - room.width).coerceAtLeast(0f)), y)
}

private fun DrawScope.drawLabel(
    label: PlaceLabel, at: Offset, above: Float, side: Float, alpha: Float, page: PageColors,
) {
    val lines = label.lines
    val room = Size(label.width + 2 * LabelEdge.toPx(), lines.sumOf { it.size.height } + 10.dp.toPx())
    val corner = labelCorner(at, room, size.width, above.coerceAtMost(size.height), side, LabelGap.toPx())
    drawRoundRect(page.key, corner, room, CornerRadius(14.dp.toPx()), alpha = alpha)
    var y = corner.y + 5.dp.toPx()
    for (line in lines) {
        drawText(line, topLeft = Offset(corner.x + (room.width - line.size.width) / 2, y), alpha = alpha)
        y += line.size.height
    }
}
