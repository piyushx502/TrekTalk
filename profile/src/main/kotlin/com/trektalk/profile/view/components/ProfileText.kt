package com.trektalk.profile.view.components

import android.icu.text.DateFormat as PhoneDateFormat
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
import com.trektalk.design.components.formatMegabytes
import java.text.BreakIterator
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/** Written where a number would be a guess. */
internal const val UNKNOWN = "–"

/** One digit after the point is enough for sums. */
internal fun kilometersText(meters: Double): String = String.format(Locale.getDefault(), "%,.1f km", meters / 1000)

internal fun metersText(meters: Double): String = String.format(Locale.getDefault(), "%,.0f m", meters)

/** Hours and minutes, such as 61:40 h. */
internal fun hoursText(millis: Long): String {
    val minutes = (millis / 60_000).coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%,d:%02d h", minutes / 60, minutes % 60)
}

/** For screen readers, which would read 61:40 as a time of day. */
internal fun spokenHours(millis: Long): String {
    val minutes = (millis / 60_000).coerceAtLeast(0)
    return MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.WIDE)
        .formatMeasures(Measure(minutes / 60, MeasureUnit.HOUR), Measure(minutes % 60, MeasureUnit.MINUTE))
}

internal fun megabytesText(bytes: Long): String = formatMegabytes(bytes)

/** The day of a trek in the order of the phone's language. The year only if it is another one. */
internal fun dayText(time: Long, now: LocalDate = LocalDate.now()): String {
    val year = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).year
    val parts = if (year == now.year) "MMMMEEEEd" else "yMMMMEEEEd"
    return PhoneDateFormat.getInstanceForSkeleton(parts, Locale.getDefault()).format(Date(time))
}

/** A date in the order of the phone's language. [month] is 0 in January, and [parts] are what it says. */
private fun dateText(year: Int, month: Int, day: Int, parts: String): String {
    val start = LocalDate.of(year, month + 1, day).atStartOfDay(ZoneId.systemDefault()).toInstant()
    return PhoneDateFormat.getInstanceForSkeleton(parts, Locale.getDefault()).format(Date.from(start))
}

/** Such as December 2026. */
internal fun monthAndYear(year: Int, month: Int): String = dateText(year, month, day = 1, "yMMMM")

/** Such as 23 Dec. */
internal fun shortDay(year: Int, month: Int, day: Int): String = dateText(year, month, day, "MMMd")

/** Such as 23 December, for screen readers. */
internal fun longDay(year: Int, month: Int, day: Int): String = dateText(year, month, day, "MMMMd")

/** [month] is 0 in January. */
internal fun monthName(month: Int): String =
    Month.of(month + 1).getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())

internal fun monthLetter(month: Int): String =
    Month.of(month + 1).getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault())

/** What a reader sees as the first letter, which can be several characters. Null if there is no name. */
internal fun firstLetter(name: String): String? {
    val text = name.trim { it.isWhitespace() }
    if (text.isEmpty()) return null
    val end = BreakIterator.getCharacterInstance().apply { setText(text) }.next()
    return text.substring(0, end).uppercase()
}

/** The plus of a number stays in front also where people read from right to left. */
internal fun phoneNumberText(number: String): String =
    BidiFormatter.getInstance().unicodeWrap(number, TextDirectionHeuristics.LTR)

/** In the digits of the phone's language. */
internal fun numberText(number: Int): String = String.format(Locale.getDefault(), "%d", number)
