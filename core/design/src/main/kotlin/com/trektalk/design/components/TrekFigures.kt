package com.trektalk.design.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.trektalk.design.R
import com.trektalk.design.theme.Space

/**
 * What a trek adds up to. The distance is by far the largest, because it is what somebody looks for while walking.
 * [millis] is a function, so that a running clock draws only the numbers again.
 */
@Composable
fun TrekFigures(
    distanceMeters: Double, elevationGainMeters: Double, millis: () -> Long, modifier: Modifier = Modifier,
) {
    val type = MaterialTheme.typography
    val window = LocalWindowInfo.current.containerDpSize
    // Smaller, so that the time stays in sight beside the distance.
    val isLow = isLow(window.width, window.height)
    val distanceStyle = if (isLow) type.displayMedium else type.displayLarge
    val timeStyle = if (isLow) type.headlineLarge else type.displaySmall
    TwoColumns(if (isLow) Space.s else Space.m, modifier.fillMaxWidth()) {
        Figure(R.string.distance, distanceStyle) { formatDistance(distanceMeters) }
        Figure(R.string.time, timeStyle) { formatDuration(millis()) }
        Figure(R.string.pace, type.headlineSmall) { formatPace(distanceMeters, millis()) }
        Figure(R.string.elevation_gain, type.headlineSmall) { formatElevation(elevationGainMeters) }
    }
}

/**
 * Two in a row, standing on the same line. The second ones begin below each other. If large text leaves no room for
 * that, all stand below each other.
 */
@Composable
private fun TwoColumns(space: Dp, modifier: Modifier, content: @Composable () -> Unit) =
    Layout(content, modifier) { figures, limits ->
        val placed = figures.map { it.measure(limits.copy(minWidth = 0, minHeight = 0)) }
        val gap = space.roundToPx()
        val first = placed.filterIndexed { i, _ -> i % 2 == 0 }
        val second = placed.filterIndexed { i, _ -> i % 2 == 1 }
        val secondWidth = second.maxOf { it.width }
        if (first.maxOf { it.width } + Space.l.roundToPx() + secondWidth <= limits.maxWidth) {
            val heights = first.zip(second) { a, b -> maxOf(a.height, b.height) }
            layout(limits.maxWidth, heights.sum() + gap * (heights.size - 1)) {
                var bottom = 0
                heights.forEachIndexed { row, height ->
                    bottom += height
                    first[row].placeRelative(0, bottom - first[row].height)
                    second[row].placeRelative(limits.maxWidth - secondWidth, bottom - second[row].height)
                    bottom += gap
                }
            }
        } else {
            layout(limits.maxWidth, placed.sumOf { it.height } + gap * (placed.size - 1)) {
                var top = 0
                placed.forEach {
                    it.placeRelative(0, top)
                    top += it.height + gap
                }
            }
        }
    }

/** A number is never cut off. It gets smaller if it does not fit. */
@Composable
private fun Figure(@StringRes label: Int, style: TextStyle, value: () -> String) {
    Column(Modifier.semantics(mergeDescendants = true) { }) {
        Text(
            // The number stays before its unit in languages that are written from right to left.
            smallUnit(value()), style = style.copy(textDirection = TextDirection.Ltr), maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = style.fontSize),
        )
        Text(
            stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The unit after a number is smaller, so that the number itself is found at once. */
fun smallUnit(text: String): AnnotatedString = buildAnnotatedString {
    val number = text.substringBeforeLast(' ', missingDelimiterValue = text)
    append(number)
    withStyle(SpanStyle(fontSize = UNIT_SIZE.em)) { append(text.substring(number.length)) }
}

private const val UNIT_SIZE = 0.5
