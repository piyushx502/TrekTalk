package com.trektalk.profile.view.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.theme.Flow
import com.trektalk.design.theme.GLIDE_MILLIS
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.TrekCalendar
import com.trektalk.shared.domain.trek.emptyCalendar
import java.time.LocalDate

private const val MONTHS = 12

/** A month opens into its days, slowly enough to be followed. */
private const val OPEN_MILLIS = 620

/** The years without any kilometres, for as long as they are not known. */
internal fun flatCalendar(today: LocalDate = LocalDate.now()): TrekCalendar =
    emptyCalendar(today.year, today.monthValue - 1, today.dayOfMonth)

/** Today, or else the last day with a trek. Each month has a [monthNumber], counted from January of the first year. */
internal fun TrekCalendar.dayToShow(monthNumber: Int): Int {
    if (years.isEmpty()) return 1
    if (monthNumber == years.lastIndex * MONTHS + month) {
        val lastDays = years.last().dayMeters[month].size
        return day.coerceIn(1, lastDays)
    }
    val days = years[monthNumber / MONTHS].dayMeters[monthNumber % MONTHS]
    return days.indexOfLast { it > 0 }.coerceAtLeast(0) + 1
}

/** The head of the card while a month is open. Otherwise it is the page of the year. */
private const val MONTH_HEAD = -1

/**
 * The kilometres of a year. Sliding leads to another year, and a tap on a month opens its days. [calendar] is null
 * until it is known.
 */
@Composable
internal fun YearCard(calendar: TrekCalendar?) {
    val shown = calendar ?: remember { flatCalendar() }
    val years = shown.years
    if (years.isEmpty()) return
    val thisMonth = years.lastIndex * MONTHS + shown.month
    // One month always stands out: at first the present one, and later the one that was opened last.
    var marked by rememberSaveable(thisMonth) { mutableIntStateOf(thisMonth) }
    val safeMarked = marked.coerceIn(0, years.size * MONTHS - 1)
    var day by rememberSaveable(safeMarked) { mutableIntStateOf(shown.dayToShow(safeMarked)) }
    var isOpen by rememberSaveable(thisMonth) { mutableStateOf(false) }
    var wasMarked by remember { mutableStateOf(true) }
    val pager = rememberPagerState(years.lastIndex) { years.size }

    val opened = remember { Animatable(if (isOpen) 1f else 0f) }
    LaunchedEffect(isOpen) {
        opened.animateTo(if (isOpen) 1f else 0f, tween(OPEN_MILLIS, easing = LinearEasing))
        wasMarked = true
    }
    val areDaysShown by remember { derivedStateOf { isOpen || opened.value > 0f } }
    val isYearShown by remember { derivedStateOf { !isOpen || opened.value < 1f } }
    BackHandler(isOpen) { isOpen = false }

    @Composable
    fun total(name: String, meters: Double, unknown: String) = stringResource(
        R.string.profile_month_total, name, if (calendar == null) unknown else kilometersText(meters),
    )
    val unknown = stringResource(R.string.profile_not_known)
    val year = years[safeMarked / MONTHS]
    val month = safeMarked % MONTHS
    val safeDay = day.coerceIn(1, year.dayMeters[month].size)
    Column {
        val head = if (isOpen) MONTH_HEAD else pager.currentPage.coerceIn(years.indices)
        FlowSwap(head, Modifier.fillMaxWidth()) { shownHead ->
            if (shownHead == MONTH_HEAD) {
                CardHead(
                    monthAndYear(year.year, month), onBack = { isOpen = false },
                    figure = total(shortDay(year.year, month, safeDay), year.dayMeters[month][safeDay - 1], UNKNOWN),
                )
            } else {
                val seen = years[shownHead.coerceIn(years.indices)]
                CardHead(
                    stringResource(
                        R.string.profile_year_total, seen.year.toString(),
                        if (calendar == null) UNKNOWN else kilometersText(seen.meters),
                    ),
                    figure = if (seen == year) total(monthName(month), year.monthMeters[month], UNKNOWN) else null,
                )
            }
        }
        Box(Modifier.padding(top = 10.dp)) {
            if (isYearShown) {
                HorizontalPager(
                    pager, userScrollEnabled = years.size > 1 && !isOpen,
                    flingBehavior = PagerDefaults.flingBehavior(
                        pager, snapAnimationSpec = Flow.glideFor(GLIDE_MILLIS),
                    ),
                ) { page ->
                    val first = page * MONTHS
                    MonthBars(
                        years[page].monthMeters, marked = safeMarked - first,
                        name = { total(monthName(it), years[page].monthMeters[it], unknown) },
                        opened = { opened.value },
                        onOpen = { chosen: Int ->
                            wasMarked = safeMarked == first + chosen
                            marked = first + chosen
                            isOpen = true
                        }.takeIf { calendar != null && !isOpen },
                    )
                }
            }
            if (areDaysShown) {
                val page = LocalPageColors.current
                key(safeMarked) {
                    DayBars(
                        year.dayMeters[month], safeDay,
                        name = { total(longDay(year.year, month, it), year.dayMeters[month][it - 1], unknown) },
                        from = MonthBar(
                            (month + 0.5f) / MONTHS,
                            barHeight(year.monthMeters[month], year.monthMeters.maxOrNull() ?: 0.0),
                            if (wasMarked) page.key else page.bar,
                        ),
                        opened = { opened.value }, onChoose = { day = it },
                    )
                }
            }
        }
    }
}
