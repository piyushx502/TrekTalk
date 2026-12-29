package com.trektalk.history.view.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.PageSheet
import com.trektalk.design.components.PillButton
import com.trektalk.design.components.growsFrom
import com.trektalk.design.components.pressedGently
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.history.R
import com.trektalk.shared.domain.trek.FIRST_YEAR
import com.trektalk.shared.domain.trek.TrekPeriod
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar
import kotlinx.coroutines.launch

private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

/** The choices of a time, and the calendar for one's own days. */
@Composable
internal fun PeriodSheet(onChoose: (TrekPeriod) -> Unit, onDates: () -> Unit, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.filter_title), onClose) { close ->
        Column(Modifier.fillMaxWidth().padding(top = Space.l), Arrangement.spacedBy(Space.s)) {
            val startsOn = weekStart()
            val periods = listOf(
                R.string.this_week to TrekPeriod.ThisWeek(startsOn), R.string.this_month to TrekPeriod.ThisMonth,
                R.string.this_year to TrekPeriod.ThisYear,
            )
            for ((name, period) in periods) {
                Choice(name) { close { onChoose(period) } }
            }
            Choice(R.string.choose_dates) { close(onDates) }
        }
    }

@Composable
private fun Choice(@StringRes name: Int, onClick: () -> Unit) =
    PillButton(stringResource(name), onClick, Modifier.fillMaxWidth(), isQuiet = true)

/** The first day of the week where the phone is, 1 for Monday to 7 for Sunday. */
private fun weekStart(): Int = (Calendar.getInstance().firstDayOfWeek + 5) % 7 + 1

/** The picker gives the midnight of a day in UTC, which stands for the date and not for a moment. */
internal fun pickedDays(start: Long, end: Long?): TrekPeriod.Days {
    val first = start.floorDiv(DAY_MILLIS).toInt()
    return TrekPeriod.Days(first, end?.floorDiv(DAY_MILLIS)?.toInt() ?: first)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatesDialog(onChoose: (TrekPeriod) -> Unit, onClose: () -> Unit) {
    // It grows out of the lowest row of the sheet, where it was asked for, and flows back there.
    val part = remember { Animatable(0f) }
    var isLeaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { part.animateTo(1f, tween(GLIDE_MILLIS, easing = LinearEasing)) }
    fun leave(choose: () -> Unit) {
        // A window on its way out does nothing.
        if (isLeaving) return
        isLeaving = true
        choose()
        scope.launch {
            part.animateTo(0f, tween(Flow.GATHER, easing = LinearEasing))
            onClose()
        }
    }
    Dialog({ leave { } }, DialogProperties(usePlatformDefaultWidth = false)) {
        val page = LocalPageColors.current
        val state = rememberDateRangePickerState(yearRange = FIRST_YEAR..maxOf(FIRST_YEAR, LocalDate.now().year))
        val grown = Modifier.growsFrom(
            Alignment.BottomCenter, DpSize(280.dp, TouchSize.button), TouchSize.button / 2,
        ) { part.value }
        Surface(grown.fillMaxSize(), color = page.ground, contentColor = page.content) {
            Column(Modifier.safeDrawingPadding()) {
                DateRangePicker(
                    state, Modifier.weight(1f),
                    title = null,
                    colors = DatePickerDefaults.colors(
                        containerColor = page.ground, headlineContentColor = page.content,
                        weekdayContentColor = page.quiet, subheadContentColor = page.content,
                        dayContentColor = page.content, selectedDayContainerColor = page.key,
                        selectedDayContentColor = page.onKey, todayContentColor = page.content,
                        todayDateBorderColor = page.key, dayInSelectionRangeContainerColor = page.tile,
                        dayInSelectionRangeContentColor = page.content,
                    ),
                )
                Row(Modifier.fillMaxWidth().padding(Space.l), Arrangement.spacedBy(Space.m)) {
                    val cancel = stringResource(DesignR.string.cancel)
                    PillButton(cancel, { leave { } }, Modifier.weight(1f), isQuiet = true)
                    val start = state.selectedStartDateMillis
                    PillButton(
                        stringResource(R.string.show_treks),
                        {
                            leave {
                                if (start != null) onChoose(pickedDays(start, state.selectedEndDateMillis))
                            }
                        },
                        Modifier.weight(1f), enabled = start != null,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrekPeriod.words(): String = when (this) {
    is TrekPeriod.ThisWeek -> stringResource(R.string.this_week)

    TrekPeriod.ThisMonth -> stringResource(R.string.this_month)

    TrekPeriod.ThisYear -> stringResource(R.string.this_year)

    is TrekPeriod.Days -> {
        val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
        fun text(day: Int) = LocalDate.ofEpochDay(day.toLong()).format(format)
        if (first == last) text(first) else stringResource(R.string.from_to, text(first), text(last))
    }
}

/** The chosen time, always in sight. A tap on it ends the filter. */
@Composable
internal fun ChosenPeriod(period: TrekPeriod, onEnd: () -> Unit, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val words = period.words()
    val spoken = stringResource(R.string.end_filter, words)
    Row(
        modifier.semantics(true) { contentDescription = spoken }.pressedGently(page.tile, CircleShape, onClick = onEnd)
            .heightIn(min = TouchSize.button).padding(horizontal = Space.l, vertical = Space.s),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        Text(words, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge)
        Icon(painterResource(DesignR.drawable.ic_close), null, Modifier.size(20.dp), tint = page.content)
    }
}
