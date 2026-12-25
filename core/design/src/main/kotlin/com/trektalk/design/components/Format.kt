package com.trektalk.design.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import com.trektalk.design.R
import java.util.Locale

fun formatDistance(meters: Double): String = String.format(Locale.getDefault(), "%.2f km", meters / 1000)

fun formatElevation(meters: Double): String = String.format(Locale.getDefault(), "%.0f m", meters)

fun formatDuration(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

/** Average minutes per kilometre. Too little distance gives a meaningless number, so it shows a dash. */
fun formatPace(meters: Double, millis: Long): String {
    if (!meters.isFinite() || meters < 50 || millis < 0) return "–"
    val secondsPerKm = (millis / meters).toLong()
    return String.format(Locale.getDefault(), "%d:%02d /km", secondsPerKm / 60, secondsPerKm % 60)
}

/** How far away someone is. Metres are only useful when they are near. */
fun formatAway(meters: Double): String = if (meters < 999.5) {
    String.format(Locale.getDefault(), "%.0f m", meters)
} else {
    String.format(Locale.getDefault(), "%.1f km", meters / 1000)
}

/** Size in decimal megabytes, matching Android's storage display. */
fun formatMegabytes(bytes: Long): String = when {
    bytes <= 0 -> "0 MB"
    bytes < 1_000_000 -> "< 1 MB"
    else -> String.format(Locale.getDefault(), "%,.0f MB", bytes / 1e6)
}

/** How long ago something was. */
@Composable
fun agoText(seconds: Long): String = when {
    seconds < 60 -> stringResource(R.string.just_now)
    seconds < 3600 -> stringResource(R.string.minutes_ago, seconds / 60)
    seconds < 48 * 3600 -> stringResource(R.string.hours_ago, seconds / 3600)
    else -> stringResource(R.string.days_ago, seconds / 86_400)
}

/** The unit after a number is smaller, so that the number itself is found at once. */
fun smallUnit(text: String): AnnotatedString = buildAnnotatedString {
    val number = text.substringBeforeLast(' ', missingDelimiterValue = text)
    append(number)
    withStyle(SpanStyle(fontSize = UNIT_SIZE.em)) { append(text.substring(number.length)) }
}

private const val UNIT_SIZE = 0.5
