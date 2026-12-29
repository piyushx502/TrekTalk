package com.trektalk.design.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.RidgeColors
import com.trektalk.design.theme.RidgeSky
import com.trektalk.design.theme.head
import com.trektalk.design.theme.ridges
import kotlin.math.sin

/** The drawing is thought in these measures and then stretched over its place. */
private const val WIDTH = 300f
private const val HEIGHT = 220f

/** The mountain of the trek stands here among the eight ridges, and never lower than its foot. */
private const val MOUNTAIN = 4
private const val FOOT = 158f
private const val MOUNTAIN_HEIGHT = 100f

/** The shape of the ridges that are only decoration. It begins as it ends, so it can be shifted. */
private val Shape = listOf(
    .05f, .12f, .2f, .34f, .3f, .46f, .62f, .78f, 1f, .82f, .6f, .66f, .5f, .34f, .24f, .12f,
)

/** What is drawn on an empty page. */
enum class EmptyLand {
    /** A dotted mountain that is not there. */
    Missing,

    /** A glass over flat land. */
    Searched,

    /** Flat land before the first trek, and the sun comes up. */
    Untouched,

    /** A frame around a part of the land. */
    Framed,

    /** Three people. */
    Together,
}

private class Sun(val x: Float, val y: Float, val radius: Float)

/** A smooth line through [heights], which go from 0 to 1. It never swings past them. */
private fun CacheDrawScope.skyline(heights: List<Float>, base: Float, high: Float) = Path().apply {
    val step = size.width / heights.lastIndex
    val y = heights.map { (base - it * high) / HEIGHT * size.height }
    // How much it rises at each place. It is level at every top and in every dip, and so it cannot go past them.
    val rise = y.indices.map { i ->
        val before = if (i > 0) y[i] - y[i - 1] else 0f
        val after = if (i < y.lastIndex) y[i + 1] - y[i] else 0f
        if (before * after > 0) 2 * before * after / (before + after) else 0f
    }
    moveTo(0f, y[0])
    for (i in 1..y.lastIndex) {
        cubicTo(
            step * (i - 2 / 3f), y[i - 1] + rise[i - 1] / 3, step * (i - 1 / 3f), y[i] - rise[i] / 3, step * i, y[i],
        )
    }
}

private fun CacheDrawScope.filled(line: Path) = Path().apply {
    addPath(line)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** The [i]th ridge from the back, [part] as high as it can be. The [seed] shifts all of them. */
private fun CacheDrawScope.ridge(i: Int, part: Float, seed: Int): Path {
    val heights = Shape.indices.map { j ->
        (0.75f * Shape[(j + i * 5 + seed) % Shape.size] + 0.12f * sin(j * 1.3f + i * 2)).coerceAtLeast(0f)
    }
    // Those in front stay below the foot of the mountain, so that its whole line can be seen.
    val high = if (i > MOUNTAIN) 26f else 58f - i * 3
    return filled(skyline(heights, base = 100f + i * 17, high * part))
}

private fun DrawScope.at(x: Float, y: Float) = Offset(x / WIDTH * size.width, y / HEIGHT * size.height)

private val DrawScope.unit get() = minOf(size.width / WIDTH, size.height / HEIGHT)

/**
 * Eight ridges below a sun. [middle] is drawn before the ridges in front of the mountain. With [hasMountain] it is the
 * mountain itself, and no other ridge stands in its place.
 */
private fun Modifier.landscape(
    colors: RidgeColors, sun: Sun, part: Float, seed: Int = 0, hasMountain: Boolean = false,
    middle: CacheDrawScope.() -> (DrawScope.() -> Unit),
) = drawWithCache {
    val ridges = colors.ridges.indices.map { ridge(it, part, seed) }
    val inside = middle()
    onDrawBehind {
        // Where people read from right to left, a way begins at the right.
        scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
            drawRect(colors.sky)
            drawCircle(colors.sun, sun.radius * unit, at(sun.x, sun.y))
            ridges.forEachIndexed { i, ridge ->
                if (i == MOUNTAIN + 1) inside()
                if (i != MOUNTAIN || !hasMountain) drawPath(ridge, colors.ridges[i])
            }
        }
    }
}

/**
 * The heights of a trek as a mountain among ridges, with a line along its way and a dot at its top. [shown] is how much
 * of the line is there, and is read only while drawing. Without [heights] there are only low ridges and no line. The
 * [seed] gives each trek its own ridges. It says nothing that the words beside it do not say.
 */
@Composable
fun TrekMountain(
    heights: List<Float>, sky: RidgeSky, seed: Int, shown: () -> Float, modifier: Modifier = Modifier,
) {
    val colors = LocalPageColors.current.ridges(sky)
    val hasMountain = heights.size > 1
    val part = if (hasMountain) 0.9f else 0.34f
    Box(
        modifier.clip(RoundedCornerShape(28.dp))
            .landscape(colors, Sun(214f, 52f, 30f), part, seed.mod(Shape.size), hasMountain) {
                if (!hasMountain) return@landscape { }
                val line = skyline(heights, FOOT, MOUNTAIN_HEIGHT)
                val ground = filled(line)
                val top = heights.indices.maxBy { heights[it] }
                val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                return@landscape {
                    drawPath(ground, colors.ridges[MOUNTAIN])
                    val along = shown()
                    // The line only ever goes forward, so uncovering it is enough.
                    clipRect(right = size.width * along) { drawPath(line, colors.line, style = stroke) }
                    val way = top.toFloat() / heights.lastIndex
                    if (along > 0f && along >= way) {
                        val place = at(way * WIDTH, FOOT - heights[top] * MOUNTAIN_HEIGHT)
                            .let { it.copy(x = it.x.coerceIn(7.dp.toPx(), size.width - 7.dp.toPx())) }
                        drawCircle(colors.line, 6.dp.toPx(), place)
                        drawCircle(colors.ridges.last(), 2.6.dp.toPx(), place)
                    }
                }
            },
    )
}

/** The sun of an empty page, and how high its ridges are. */
private val EmptyLand.sun
    get() = when (this) {
        EmptyLand.Missing, EmptyLand.Framed -> Sun(214f, 66f, 32f)
        EmptyLand.Searched -> Sun(92f, 60f, 26f)
        EmptyLand.Untouched -> Sun(150f, 92f, 46f)
        EmptyLand.Together -> Sun(154f, 84f, 48f)
    }

private val EmptyLand.height
    get() = when (this) {
        EmptyLand.Missing, EmptyLand.Together -> 0.34f
        EmptyLand.Searched -> 0.16f
        EmptyLand.Untouched -> 0.07f
        EmptyLand.Framed -> 0.8f
    }

/** The drawing of an empty page, as wide as [ratio] times its height. It says nothing that the words do not say. */
@Composable
fun EmptyRidges(
    land: EmptyLand, modifier: Modifier = Modifier, radius: Dp = 40.dp, ratio: Float = WIDTH / HEIGHT,
) {
    val colors = LocalPageColors.current.ridges()
    Box(
        modifier.aspectRatio(ratio).clip(RoundedCornerShape(radius)).landscape(colors, land.sun, land.height) {
            val missing = skyline(Shape, FOOT, 88f)
            return@landscape {
                when (land) {
                    EmptyLand.Missing -> {
                        val dots = PathEffect.dashPathEffect(floatArrayOf(1f, 10 * unit))
                        val stroke = Stroke(3.4f * unit, cap = StrokeCap.Round, pathEffect = dots)
                        drawPath(missing, colors.figure, style = stroke)
                    }

                    EmptyLand.Searched -> glass(colors)

                    EmptyLand.Untouched -> Unit

                    EmptyLand.Framed -> {
                        val dashes = PathEffect.dashPathEffect(floatArrayOf(13 * unit, 12 * unit))
                        drawRoundRect(
                            colors.figure, at(78f, 62f), Size(144 * unit, 90 * unit), CornerRadius(16 * unit),
                            Stroke(4.6f * unit, cap = StrokeCap.Round, pathEffect = dashes),
                        )
                    }

                    EmptyLand.Together -> {
                        person(122f, 104f, colors.figure)
                        person(154f, 98f, colors.figure)
                        person(186f, 107f, colors.figure)
                    }
                }
            }
        },
    )
}

private fun DrawScope.glass(colors: RidgeColors) {
    val middle = at(188f, 106f)
    drawCircle(colors.sun, 32 * unit, middle, alpha = 0.3f)
    drawCircle(colors.figure, 32 * unit, middle, style = Stroke(6 * unit))
    val from = middle + Offset(25 * unit, 25 * unit)
    drawLine(colors.figure, from, from + Offset(20 * unit, 20 * unit), 10 * unit, StrokeCap.Round)
}

/** The feet are behind the ridge in front. */
private fun DrawScope.person(x: Float, top: Float, color: Color) {
    val head = at(x, top)
    drawRoundRect(color, head - Offset(8 * unit, 0f), Size(16 * unit, 16 * unit), CornerRadius(7 * unit))
    drawRoundRect(
        color, head + Offset(-11 * unit, 19 * unit), Size(22 * unit, size.height), CornerRadius(9 * unit),
    )
}

/** With large text or on a low screen, the words need the room more. */
@Composable
fun hasRoomForRidges(): Boolean =
    LocalDensity.current.fontScale < 1.5f && LocalWindowInfo.current.containerDpSize.height >= 480.dp

/** What stands on the green card at the top of a page, and faint ridges below it. The card has no padding itself. */
@Composable
fun RidgedHead(padding: Dp = 18.dp, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth()) {
    val hasRidges = hasRoomForRidges()
    Box(Modifier.padding(start = padding, end = padding, top = padding, bottom = if (hasRidges) 0.dp else padding)) {
        content()
    }
    if (!hasRidges) return@Column
    val ground = LocalPageColors.current.head
    val mark = LocalBarColors.current.mark
    Spacer(
        Modifier.fillMaxWidth().height(76.dp).drawWithCache {
            val line = skyline(Shape, base = 176f, high = 130f)
            val back = filled(line)
            val middle = filled(skyline(Shape.drop(5) + Shape.take(5), base = 196f, high = 90f))
            val front = filled(skyline(Shape.drop(11) + Shape.take(11), base = 220f, high = 70f))
            onDrawBehind {
                drawPath(back, lerp(ground, mark, 0.16f))
                drawPath(line, mark, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                drawPath(middle, lerp(ground, mark, 0.1f))
                drawPath(front, lerp(ground, mark, 0.05f))
            }
        },
    )
}
