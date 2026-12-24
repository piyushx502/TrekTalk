package com.trektalk.history.view.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.trektalk.design.components.Fold
import com.trektalk.design.components.formatDistance
import com.trektalk.design.components.formatElevation
import com.trektalk.design.components.formatPace
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.Kilometer
import kotlin.math.abs
import kotlin.math.roundToInt

/** The slowest kilometre still has a bar that its pace fits on. */
private const val LEAST_BAR = 0.42f

/** How long the bar of a kilometre is, from 0 to 1. Twice as fast is not twice as long, but clearly longer. */
internal fun barLength(kilometer: Kilometer, fastest: Double): Float {
    val pace = kilometer.millisPerKilometer
    if (!fastest.isFinite() || fastest <= 0.0) return LEAST_BAR
    if (!pace.isFinite() || pace < 0.0) return LEAST_BAR
    if (pace == 0.0) return 1f
    val part = fastest / pace
    return LEAST_BAR + (1 - LEAST_BAR) * (if (part.isFinite()) part.coerceIn(0.0, 1.0) else 0.0).toFloat()
}

/** The pace is what matters. What follows it is a little smaller. */
private fun smallWords(text: String) = buildAnnotatedString {
    if (' ' !in text) {
        append(text)
    } else {
        append(text.substringBefore(' '))
        withStyle(SpanStyle(fontSize = 0.84.em)) { append(' ' + text.substringAfter(' ')) }
    }
}

/** The same kilometre in words, as a screen reader says it. */
@Composable
private fun Kilometer.spoken(): String {
    val rise = climbMeters?.roundToInt()
    val paceSpoken = if (meters >= 50 && millisPerKilometer.isFinite() && millisPerKilometer >= 0) {
        stringResource(R.string.pace_spoken, spokenDuration(millisPerKilometer.toLong()))
    } else {
        null
    }
    return listOfNotNull(
        if (isWhole) {
            stringResource(R.string.kilometer_spoken, number)
        } else {
            stringResource(R.string.last_piece_spoken, formatDistance(meters))
        },
        paceSpoken,
        if (isFastest) stringResource(R.string.fastest_spoken) else null,
        rise?.takeIf { it != 0 }?.let {
            stringResource(if (it < 0) R.string.lower else R.string.higher, formatElevation(abs(it).toDouble()))
        },
    ).joinToString()
}

private const val CHOICE_MILLIS = 260

/** One kilometre: its pace on a bar that is longer the faster it was, and how much higher or lower it ended. */
@Composable
internal fun KilometerRow(
    kilometer: Kilometer, bar: Float, isChosen: Boolean, onTap: () -> Unit, onOpen: () -> Unit, fold: () -> Fold?,
    modifier: Modifier = Modifier,
) {
    val page = LocalPageColors.current
    val spoken = kilometer.spoken()
    val pace = formatPace(kilometer.meters, kilometer.millis)
    val words = when {
        kilometer.isFastest -> stringResource(R.string.fastest, pace)
        !kilometer.isWhole -> stringResource(R.string.last_piece, pace, formatDistance(kilometer.meters))
        else -> pace
    }
    val figures = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr)
    val ground by animateColorAsState(if (isChosen) page.tile else page.tile.copy(alpha = 0f), tween(CHOICE_MILLIS))
    FoldingBox(
        fold, { ground }, 18.dp,
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(interactionSource = null, indication = null, onClick = onTap)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                selected = isChosen
                onClick {
                    onOpen()
                    true
                }
            },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = Space.s),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Text(
                kilometer.number.toString(), Modifier.widthIn(min = 16.dp), textAlign = TextAlign.Center,
                maxLines = 1, style = figures,
            )
            Box(
                Modifier.weight(1f).heightIn(min = 32.dp).drawBehind {
                    val room = Size(size.width * bar, size.height)
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - room.width else 0f
                    val color = if (kilometer.isFastest) page.key else page.bar
                    drawRoundRect(color, Offset(left, 0f), room, CornerRadius(12.dp.toPx()))
                },
                Alignment.CenterStart,
            ) {
                Text(
                    smallWords(words), Modifier.fillMaxWidth(bar).padding(horizontal = Space.m),
                    if (kilometer.isFastest) page.onKey else page.content, maxLines = 1, style = figures,
                    autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = figures.fontSize),
                )
            }
            val rise = kilometer.climbMeters?.roundToInt()
            if (rise != null) {
                val sign = if (rise < 0) "−" else "+"
                Text(
                    sign + formatElevation(abs(rise).toDouble()),
                    Modifier.widthIn(min = 58.dp), textAlign = TextAlign.End,
                    maxLines = 1, style = figures,
                )
            }
        }
    }
}

/** A row of colours with their names. */
@Composable
internal fun ColorKey(names: List<String>, colors: List<Color>, modifier: Modifier = Modifier) =
    FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        val count = minOf(names.size, colors.size)
        for (i in 0 until count) {
            val name = names[i]
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.background(colors[i], CircleShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
                Text(
                    name, color = LocalPageColors.current.quiet, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
        }
    }
