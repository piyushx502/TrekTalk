package com.trektalk.app.view.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trektalk.app.R
import com.trektalk.app.view.navigation.BottomNavOptions
import com.trektalk.design.theme.BarColors
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.squad.view.components.TalkLook

/** Free between a name and the round end of the container: as in the drawing, and the least. */
private const val NAME_END = 7.3f
internal const val LEAST_NAME_END = 6f

/** Standing, the name is below the icon and near the round end, so it needs more. */
private const val UPRIGHT_NAME_END = 12f
private const val UPRIGHT_NAME_WIDTH = 47f

/** Smaller than this, a name cannot be read, and only the icon is shown. */
private val LeastName = 12.dp

private const val ICON_TOP = 25f
private const val TALK_ICON = 42f
private const val DOT = 9f

/** The names of the tabs in the size that fits. [rooms] is what each needs along the bar, or 0 without names. */
internal class TabNames(val texts: List<TextLayoutResult>, val rooms: List<Float>, val end: Float) {
    fun mostRoom() = rooms.max()
    fun hidden() = TabNames(texts, rooms.map { 0f }, 0f)
}

/** Large text makes the names grow only as far as they fit into [mostRoom] along the bar, or across a standing one. */
@Composable
internal fun rememberTabNames(unit: Dp, isUpright: Boolean, mostRoom: Float): TabNames {
    val words = BottomNavOptions.entries.map { stringResource(it.label) }
    val style = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(words, style, measurer, density, unit, isUpright, mostRoom) {
        with(density) {
            val px = unit.toPx()
            val most = (if (isUpright) UPRIGHT_NAME_WIDTH else mostRoom - NAME_GAP) * px
            val wide = words.maxOf { measurer.measure(it, style, softWrap = false).size.width }
            val fit = (most / wide).coerceIn(0.01f, 1f)
            val texts = words.map { measurer.line(it, style, fit) }
            val rooms = texts.map { NAME_GAP + (if (isUpright) it.size.height else it.size.width) / px }
            val names = TabNames(texts, rooms, if (isUpright) UPRIGHT_NAME_END else NAME_END)
            if ((style.fontSize * fit).toDp() < LeastName) names.hidden() else names
        }
    }
}

private fun TextMeasurer.line(text: String, style: TextStyle, fit: Float) =
    measure(text, style.copy(fontSize = style.fontSize * fit, lineHeight = style.lineHeight * fit), softWrap = false)

@Composable
internal fun rememberBarLook(
    space: BarSpace, names: TabNames, isSomeoneWaiting: Boolean,
    dot: () -> Float = { if (isSomeoneWaiting) 1f else 0f },
): BarLook {
    val colors = LocalBarColors.current
    val measurer = rememberTextMeasurer()
    val closedIcons = BottomNavOptions.entries.map { painterResource(it.icon) }
    val openIcons = BottomNavOptions.entries.map { painterResource(it.openIcon) }
    val microphone = painterResource(R.drawable.ic_nav_mic_solid)
    val join = painterResource(R.drawable.ic_nav_person_add_solid)
    val talking = stringResource(R.string.talking)
    val timeLeft = stringResource(R.string.time_left)
    val timeStyle = MaterialTheme.typography.labelLarge
    val outline = remember(space.length) { barOutline(space.length) }
    return remember(
        space, names, colors, isSomeoneWaiting, measurer, closedIcons, openIcons, microphone, join,
        talking, timeLeft, timeStyle, outline, dot,
    ) {
        BarLook(
            space, names, colors, dot, measurer, closedIcons, openIcons, microphone, join,
            talking, timeLeft, timeStyle, outline,
        )
    }
}

/** The bar and the bump around Talk are one shape. Its edge would otherwise have two colours. */
private fun barOutline(length: Float): Path {
    val end = length / 2 - 38
    return PathParser().parsePathString(
        "M${-end} .5H-36.6A8 8 0 0 0 -30.3 -2.6A27 27 0 0 1 -9 -13H9A27 27 0 0 1 30.3 -2.6A8 8 0 0 0 36.6 .5" +
            "H${end}A37.5 37.5 0 0 1 $end 75.5H${-end}A37.5 37.5 0 0 1 ${-end} .5Z",
    ).toPath()
}

/** Draws the bar. Everything that moves is given to it, so that nothing else is worked out again in every picture. */
internal class BarLook(
    private val space: BarSpace,
    private val names: TabNames,
    private val colors: BarColors,
    private val dot: () -> Float,
    private val measurer: TextMeasurer,
    private val closedIcons: List<Painter>,
    private val openIcons: List<Painter>,
    private val microphone: Painter,
    private val join: Painter,
    private val talking: String,
    private val timeLeft: String,
    private val timeStyle: TextStyle,
    private val outline: Path,
) {
    private val container = Path()

    fun DrawScope.drawBar() = space.run {
        lying {
            drawPath(outline, colors.ground)
            drawPath(outline, colors.edge, style = Stroke(1f))
        }
    }

    fun DrawScope.drawTabs(frame: TabFrame, alpha: Float) {
        container.rewind()
        // Asking the path itself whether it is empty makes Android 17 copy all of it for each point.
        var isFirst = true
        frame.shape.outline { x, y ->
            if (isFirst) container.moveTo(x, y) else container.lineTo(x, y)
            isFirst = false
        }
        container.close()
        space.run { lying { drawPath(container, colors.mark, alpha) } }
        for (tab in closedIcons.indices) drawTab(tab, frame, alpha)
    }

    private fun DrawScope.drawTab(tab: Int, frame: TabFrame, alpha: Float) {
        val px = space.unit.toPx()
        val color = lerp(colors.quiet, colors.onMark, frame.onContainer[tab])
        val open = frame.open[tab]
        val hasName = names.rooms[tab] > 0
        // Standing, an icon is in the middle across the bar, like the container.
        val middle = space.point(frame.icons[tab], ICON_TOP + TAB_ICON / 2) * px
        val size = TAB_ICON * px
        translate(middle.x - size / 2, middle.y - size / 2) {
            // The solid icon comes before the outline goes, so that it never looks thinner on the way.
            icon(closedIcons[tab], size, color, alpha * (1 - soft((open - 0.35f) / 0.4f)))
            icon(openIcons[tab], size, color, alpha * soft(open * 2))
            val grown = if (tab == BottomNavOptions.Squad.ordinal) dot() else 0f
            if (grown > 0) {
                val fill = lerp(colors.mark, colors.onMark, frame.onContainer[tab])
                drawCircle(fill, DOT / 2 * px * grown, Offset(21 + DOT / 2, -2 + DOT / 2) * px, alpha)
            }
        }
        if (hasName && open > 0) drawName(tab, frame, middle, color, alpha * soft((open - 0.1f) / 0.8f))
    }

    /** The name appears as far as the container has already stretched. */
    private fun DrawScope.drawName(tab: Int, frame: TabFrame, middle: Offset, color: Color, alpha: Float) {
        val px = space.unit.toPx()
        val text = names.texts[tab]
        val from = TAB_ICON / 2 + NAME_GAP
        val shown = (frame.shape.right - 3 - frame.icons[tab] - from).coerceAtLeast(0f) * px
        if (space.isUpright) {
            val place = Offset(middle.x - text.size.width / 2, middle.y + from * px)
            clipRect(top = place.y, bottom = place.y + shown) { drawText(text, color, place, alpha) }
        } else {
            val y = middle.y - text.size.height / 2
            if (space.isRtl) {
                val x = middle.x - from * px - text.size.width
                clipRect(left = middle.x - from * px - shown) { drawText(text, color, Offset(x, y), alpha) }
            } else {
                val x = middle.x + from * px
                clipRect(right = x + shown) { drawText(text, color, Offset(x, y), alpha) }
            }
        }
    }

    fun DrawScope.drawTime(secondsLeft: Int, filled: Float, alpha: Float) {
        val end = space.length / 2
        space.run {
            lying {
                val line = Size(2 * end - 2 * TIME_END, TIME_THICK)
                val round = CornerRadius(TIME_THICK / 2)
                drawRoundRect(colors.track, Offset(-line.width / 2, TIME_TOP), line, round, alpha = alpha)
                val part = Size((line.width * filled.coerceIn(0f, 1f)).coerceAtLeast(TIME_THICK), TIME_THICK)
                drawRoundRect(colors.mark, Offset(-line.width / 2, TIME_TOP), part, round, alpha = alpha)
            }
        }
        drawWords(talking, isBefore = true, alpha)
        drawWords(timeLeft.format(secondsLeft), isBefore = false, alpha)
    }

    /** Centred in the free part on one side of Talk. */
    private fun DrawScope.drawWords(text: String, isBefore: Boolean, alpha: Float) {
        val px = space.unit.toPx()
        val from = HALF_TALK
        val to = space.length / 2 - 16
        val room = (if (space.isUpright) UPRIGHT_WORDS else to - from - 8).coerceAtLeast(1f) * px
        val natural = measurer.measure(text, timeStyle, softWrap = false).size.width
        val fit = if (natural > 0) (room / natural).coerceIn(0.01f, 1f) else 1f
        val layout = measurer.line(text, timeStyle, fit)
        val middle = (from + to) / 2
        val place = space.point(if (isBefore) -middle else middle, WORDS_DOWN) * px
        drawText(
            layout, colors.content, place - Offset(layout.size.width / 2f, layout.size.height / 2f), alpha,
        )
    }

    /** Draws into the area of the button itself. */
    fun DrawScope.drawTalk(look: TalkLook, isHeld: Boolean) {
        val px = space.unit.toPx()
        val isBusy = look == TalkLook.Busy
        val ground = if (isBusy) colors.busy else colors.talk
        val sign = if (isBusy) colors.onBusy else colors.onTalk
        drawRoundRect(if (isHeld) lerp(ground, sign, HELD) else ground, cornerRadius = CornerRadius(24 * px))
        val icon = TALK_ICON * px
        translate((size.width - icon) / 2, (size.height - icon) / 2) {
            icon(if (look == TalkLook.Join) join else microphone, icon, sign, 1f)
        }
    }

    private fun DrawScope.icon(icon: Painter, size: Float, color: Color, alpha: Float) {
        if (alpha > 0) icon.run { draw(Size(size, size), alpha, ColorFilter.tint(color)) }
    }

    private companion object {
        const val TIME_END = 32f
        const val TIME_THICK = 6f
        const val TIME_TOP = 64f
        const val WORDS_DOWN = 32f
        const val UPRIGHT_WORDS = 56f

        /** A finger covers most of the button, so it gets only a little darker. */
        const val HELD = 0.12f
    }
}
