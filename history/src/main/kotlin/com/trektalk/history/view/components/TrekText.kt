package com.trektalk.history.view.components

import android.icu.text.DateFormat as PhoneDateFormat
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import java.text.DateFormat
import java.time.YearMonth
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/** The parts of a date in the order of the phone's language. [parts] are letters such as yMMM. */
private fun Date.text(parts: String): String =
    PhoneDateFormat.getInstanceForSkeleton(parts, Locale.getDefault()).format(this)

private fun Trek.start(parts: String): String = Date(startedAt).text(parts)

internal fun Trek.dayText(): String = start("d")

internal fun Trek.weekdayText(): String = start("EEE")

internal fun Trek.dateText(): String = start("yMMMEd")

internal fun Trek.timeText(): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(startedAt))

/** For screen readers, which would read "Sun" as a word. */
internal fun Trek.spokenDate(): String = DateFormat.getDateInstance(DateFormat.FULL).format(Date(startedAt))

internal fun YearMonth.text(): String =
    Date.from(atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant()).text("yMMMM")

/** When it began and how it was recorded. */
@Composable
internal fun Trek.aboutText(): String {
    val name = when (mode) {
        TrackingMode.Endurance -> R.string.endurance
        TrackingMode.Performance -> R.string.performance
    }
    return stringResource(R.string.start_and_mode, timeText(), stringResource(name))
}

/** For screen readers, which would read 2:41:01 as a time of day. */
internal fun spokenDuration(millis: Long): String {
    val seconds = (millis / 1000).coerceAtLeast(0)
    val parts = listOf(
        Measure(seconds / 3600, MeasureUnit.HOUR),
        Measure(seconds / 60 % 60, MeasureUnit.MINUTE),
        Measure(seconds % 60, MeasureUnit.SECOND),
    ).filter { it.number.toLong() > 0 }.ifEmpty { listOf(Measure(0, MeasureUnit.SECOND)) }
    return MeasureFormat.getInstance(Locale.getDefault(), MeasureFormat.FormatWidth.WIDE)
        .formatMeasures(*parts.toTypedArray())
}
