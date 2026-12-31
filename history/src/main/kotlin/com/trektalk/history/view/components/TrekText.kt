package com.trektalk.history.view.components

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.trektalk.design.components.dateText
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import java.text.DateFormat
import java.time.*
import java.util.Date
import java.util.Locale

/** Such as Sunday 20. The month stands above. */
@Composable
internal fun Trek.dayText(): String =
    stringResource(R.string.day_in_month, dateText(startedAt, "EEEE"), dateText(startedAt, "d"))

/** The time of day, such as 8:01 AM. */
internal fun clockText(time: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(time))

/** For screen readers, which would read "Sun" as a word. */
internal fun Trek.spokenDate(): String = DateFormat.getDateInstance(DateFormat.FULL).format(Date(startedAt))

internal fun YearMonth.text(): String =
    dateText(atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), "yMMMM")

/** When it began and how it was recorded. */
@Composable
internal fun Trek.aboutText(): String {
    val name = when (mode) {
        TrackingMode.Endurance -> R.string.endurance
        TrackingMode.Performance -> R.string.performance
    }
    return stringResource(R.string.start_and_mode, clockText(startedAt), stringResource(name))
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
