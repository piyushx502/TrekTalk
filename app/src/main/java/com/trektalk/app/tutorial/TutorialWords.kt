package com.trektalk.app.tutorial

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.trektalk.app.R
import com.trektalk.design.theme.*

internal val TutorialInkLight = Color(0xFF122A20)
internal val TutorialInkDark = Color(0xFFFBF3DC)
internal val TutorialYellow = Color(0xFFFFC93C)
internal val TutorialDoneGreen = Color(0xFF1E6456)
internal val TutorialOnDoneGreen = Color(0xFFFBF6E7)
internal val TutorialSkipGround = Color(0xFFFFFEFA)
internal val TutorialNextGround = Color(0xFFF7EED3)
internal val TutorialButtonInk = Color(0xFF18382A)
internal val TutorialSideCardLight = Color(0xFFF5EFDD)
internal val TutorialSideCardDark = Color(0xFF16271F)
internal val TutorialOnDarkKey = Color(0xFF8CC4A0)
internal val TutorialOnDarkKeyInk = Color(0xFF14271D)

private const val STEPS = 3
private val ClimbX = listOf(6f, 88f, 171f, 253f, 336f)
private val ClimbY = listOf(24f, 18f, 20f, 11f, 4f)
private val Tick = PathParser().parsePathString("M16 54L41 78L84 24").toPath()
private val Arrow = PathParser().parsePathString("M6 50Q38 50 37 12M26 22L37 9L49 21").toPath()

/** The SOS page lies at night also in light mode. */
internal fun tutorialInk(page: Int, isDark: Boolean, isOnCard: Boolean = false): Color =
    if (isDark || (page == TUTORIAL_SOS_PAGE && !isOnCard)) TutorialInkDark else TutorialInkLight

/** Sizes in sp: the title, a step and the note below, each with its line height, then the number and the gap. */
internal enum class TutorialTextSize(
    val title: Int,
    val titleLine: Int,
    val step: Int,
    val stepLine: Int,
    val note: Int,
    val noteLine: Int,
    val number: Int,
    val gap: Int,
) {
    Tall(38, 40, 17, 21, 15, 19, 15, 5),
    Small(26, 28, 15, 18, 14, 17, 14, 4),
    Sideways(32, 34, 16, 20, 14, 18, 14, 5),
    BigText(27, 29, 16, 20, 14, 18, 14, 6),
}

/** Title, three steps and the note of one page. Only the page that is open [isRead] by a screen reader. */
@Composable
internal fun TutorialPageWords(
    page: Int,
    activeStep: Int,
    size: TutorialTextSize,
    modifier: Modifier = Modifier,
    isRead: Boolean = true,
) {
    val ink = tutorialInk(page, LocalPageColors.current.isDark, isOnCard = size == TutorialTextSize.Sideways)
    val title = stringArrayResource(R.array.tutorial_titles)[page]
    Column(
        (if (isRead) modifier else modifier.clearAndSetSemantics { }).fillMaxWidth(),
        Arrangement.spacedBy(size.gap.dp),
    ) {
        Text(
            title,
            Modifier.padding(bottom = 3.dp).semantics { heading() },
            ink,
            style = wordStyle(size.title, size.titleLine, FontWeight.Bold).copy(letterSpacing = (-0.01).em),
        )
        repeat(STEPS) { Step(page, it, activeStep, ink, size) }
        Text(
            stringArrayResource(R.array.tutorial_notes)[page],
            Modifier.padding(top = 3.dp),
            ink,
            style = wordStyle(size.note, size.noteLine, FontWeight.Medium),
        )
    }
}

@Composable
private fun Step(page: Int, step: Int, activeStep: Int, ink: Color, size: TutorialTextSize) {
    val text = stepText(page, step)
    val isActive = step == activeStep
    val isDone = step < activeStep
    val description = stringResource(R.string.tutorial_step_of, step + 1, STEPS, text.text)
    val state = when {
        isActive -> stringResource(R.string.tutorial_step_current)
        isDone -> stringResource(R.string.tutorial_step_finished)
        else -> ""
    }
    Row(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            if (state.isNotEmpty()) stateDescription = state
        },
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        val edge = when {
            isDone -> TutorialDoneGreen
            isActive && ink == TutorialInkDark -> TutorialYellow
            else -> ink
        }
        val ground = when {
            isActive -> TutorialYellow
            isDone -> TutorialDoneGreen
            else -> Color.Transparent
        }
        val side = with(LocalDensity.current) { (size.step * 1.5f).sp.toDp() }.coerceAtLeast(24.dp)
        Box(Modifier.size(side).background(ground, CircleShape).border(2.dp, edge, CircleShape), Alignment.Center) {
            if (isDone) {
                Canvas(Modifier.size(side * 0.56f)) { drawLine(Tick, TutorialOnDoneGreen, 18f, this.size.width / 100f) }
            } else {
                Text(
                    "${step + 1}",
                    color = if (isActive) TutorialInkLight else ink,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = size.number.sp,
                        lineHeight = size.number.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            }
        }
        val weight = if (isActive) FontWeight.Bold else FontWeight.Medium
        Text(text, color = ink, style = wordStyle(size.step, size.stepLine, weight))
    }
}

@Composable
private fun wordStyle(size: Int, line: Int, weight: FontWeight): TextStyle =
    MaterialTheme.typography.bodyLarge.copy(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

/** The words of a step, with the names of buttons in bold as in the text file. */
@Composable
private fun stepText(page: Int, step: Int): AnnotatedString {
    val raw = LocalResources.current.getTextArray(R.array.tutorial_steps)[page * STEPS + step]
    return buildAnnotatedString {
        append(raw.toString())
        if (raw !is Spanned) return@buildAnnotatedString
        for (mark in raw.getSpans(0, raw.length, StyleSpan::class.java).filter { it.style == Typeface.BOLD }) {
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), raw.getSpanStart(mark), raw.getSpanEnd(mark))
        }
    }
}

/** The small climb that shows how far one is. A screen reader says for example "2 of 5". */
@Composable
internal fun TutorialClimb(place: () -> Float, page: Int, track: Color) {
    val description = stringResource(R.string.tutorial_page_of, page + 1, TUTORIAL_PAGE_COUNT)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.fillMaxWidth().height(32.dp).semantics { contentDescription = description }) {
        val stops = ClimbX.zip(ClimbY) { x, y ->
            Offset((if (isRtl) 342f - x else x) * size.width / 342f, y * size.height / 32f)
        }
        val last = place().toInt().coerceAtMost(TUTORIAL_LAST_PAGE - 1)
        val here = stops[last] + (stops[last + 1] - stops[last]) * (place() - last)
        val climbed = stops.take(last + 1) + here
        drawPoints(stops, PointMode.Polygon, track.copy(0.4f), 3.dp.toPx(), StrokeCap.Butt)
        drawPoints(climbed, PointMode.Polygon, TutorialYellow, 4.dp.toPx(), StrokeCap.Round)
        stops.forEach { drawCircle(track, 4.dp.toPx(), it) }
        drawCircle(TutorialYellow, 6.dp.toPx(), here)
        drawCircle(TutorialButtonInk, 6.dp.toPx(), here, style = Stroke(2.dp.toPx()))
    }
}

/** Points up to the real SOS button. */
@Composable
internal fun TutorialSosArrow(opacity: () -> Float, size: DpSize, modifier: Modifier = Modifier) {
    val turned = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    Canvas(modifier.size(size).graphicsLayer { scaleX = turned }) {
        drawLine(Arrow, TutorialYellow.copy(alpha = opacity()), 5f, this.size.width / 60f)
    }
}

private fun DrawScope.drawLine(path: Path, color: Color, width: Float, scale: Float) = scale(scale, Offset.Zero) {
    drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
