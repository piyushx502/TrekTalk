package com.trektalk.history.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.*
import com.trektalk.design.components.*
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
    val isKnown = fastest.isFinite() && fastest > 0.0 && pace.isFinite() && pace >= 0.0
    if (!isKnown) return LEAST_BAR
    if (pace == 0.0) return 1f
    val part = (fastest / pace).coerceAtMost(1.0)
    return LEAST_BAR + (1 - LEAST_BAR) * part.toFloat()
}

/** The pace is what matters. What follows it is a little smaller. */
private fun smallWords(text: String) = buildAnnotatedString {
    val pace = text.substringBefore(' ')
    append(pace)
    withStyle(SpanStyle(fontSize = 0.84.em)) { append(text.drop(pace.length)) }
}

/** The same kilometre in words, as a screen reader says it. */
@Composable
private fun Kilometer.spoken(): String {
    val name = if (isWhole) {
        stringResource(R.string.kilometer_spoken, number)
    } else {
        stringResource(R.string.last_piece_spoken, formatDistance(meters))
    }
    val hasPace = meters >= 50 && millisPerKilometer.isFinite() && millisPerKilometer >= 0
    val rise = climbMeters?.roundToInt() ?: 0
    return listOfNotNull(
        name,
        if (hasPace) stringResource(R.string.pace_spoken, spokenDuration(millisPerKilometer.toLong())) else null,
        if (isFastest) stringResource(R.string.fastest_spoken) else null,
        when {
            rise > 0 -> stringResource(R.string.higher, formatElevation(rise.toDouble()))
            rise < 0 -> stringResource(R.string.lower, formatElevation(-rise.toDouble()))
            else -> null
        },
    ).joinToString()
}

/** One kilometre: its pace on a bar that is longer the faster it was, and how much higher or lower it ended. */
@Composable
internal fun KilometerRow(
    kilometer: Kilometer, bar: Float, isChosen: Boolean, onTap: () -> Unit, onOpen: () -> Unit, fold: () -> Fold?,
    ground: () -> Color, modifier: Modifier = Modifier,
) {
    val spoken = kilometer.spoken()
    FoldingBox(
        fold, ground, 18.dp,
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
            val figures = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr)
            Text(
                kilometer.number.toString(), Modifier.widthIn(min = 16.dp), textAlign = TextAlign.Center,
                maxLines = 1, style = figures,
            )
            PaceBar(kilometer, bar, figures, Modifier.weight(1f))
            val rise = kilometer.climbMeters?.roundToInt()
            if (rise != null) {
                val sign = if (rise < 0) "−" else "+"
                Text(
                    sign + formatElevation(abs(rise).toDouble()), Modifier.widthIn(min = 58.dp),
                    textAlign = TextAlign.End, maxLines = 1, style = figures,
                )
            }
        }
    }
}

/** The pace of a kilometre on its bar. [length] goes from 0 to 1. */
@Composable
private fun PaceBar(kilometer: Kilometer, length: Float, style: TextStyle, modifier: Modifier) {
    val page = LocalPageColors.current
    val pace = formatPace(kilometer.meters, kilometer.millis)
    val words = when {
        kilometer.isFastest -> stringResource(R.string.fastest, pace)
        !kilometer.isWhole -> stringResource(R.string.last_piece, pace, formatDistance(kilometer.meters))
        else -> pace
    }
    Box(
        modifier.heightIn(min = 32.dp).drawBehind {
            val room = Size(size.width * length, size.height)
            val left = if (layoutDirection == LayoutDirection.Rtl) size.width - room.width else 0f
            val color = if (kilometer.isFastest) page.key else page.bar
            drawRoundRect(color, Offset(left, 0f), room, CornerRadius(12.dp.toPx()))
        },
        Alignment.CenterStart,
    ) {
        Text(
            smallWords(words), Modifier.fillMaxWidth(length).padding(horizontal = Space.m),
            if (kilometer.isFastest) page.onKey else page.content, maxLines = 1, style = style,
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = style.fontSize),
        )
    }
}

/** A row of colours with their names. */
@Composable
internal fun ColorKey(names: List<String>, colors: List<Color>, modifier: Modifier = Modifier) =
    FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        for ((name, color) in names.zip(colors)) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.background(color, CircleShape).padding(horizontal = 7.dp, vertical = 3.dp))
                QuietText(name, maxLines = 1)
            }
        }
    }
