package com.trektalk.profile.view.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.FlowSwap
import com.trektalk.design.theme.*
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.*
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

    val notKnown = stringResource(R.string.profile_not_known)
    // A dash is only for the eye. A screen reader says in words that a number is not known.
    val seen = { meters: Double -> if (calendar == null) UNKNOWN else kilometersText(meters) }
    val heard = { meters: Double -> if (calendar == null) notKnown else kilometersText(meters) }
    val year = years[safeMarked / MONTHS]
    val month = safeMarked % MONTHS
    val safeDay = day.coerceIn(1, year.dayMeters[month].size)
    Column {
        val head = if (isOpen) MONTH_HEAD else pager.currentPage.coerceIn(years.indices)
        FlowSwap(head, Modifier.fillMaxWidth()) {
            if (it == MONTH_HEAD) {
                MonthHead(year, month, safeDay, seen, onBack = { isOpen = false })
            } else {
                val shownYear = years[it.coerceIn(years.indices)]
                YearHead(shownYear, month.takeIf { shownYear == year }, seen)
            }
        }
        Box(Modifier.padding(top = 10.dp)) {
            if (isYearShown) {
                YearPager(
                    years, safeMarked, pager, heard, { opened.value }, canSlide = years.size > 1 && !isOpen,
                    canOpen = calendar != null && !isOpen,
                    onOpen = {
                        wasMarked = safeMarked == it
                        marked = it
                        isOpen = true
                    },
                )
            }
            if (areDaysShown) {
                key(safeMarked) { MonthDays(year, month, safeDay, wasMarked, heard, { opened.value }) { day = it } }
            }
        }
    }
}

/** Such as December: 14.2 km. */
@Composable
private fun named(name: String, kilometers: String) = stringResource(R.string.profile_month_total, name, kilometers)

/** The name of the open month, which leads back to the year, and the kilometres of the chosen [day]. */
@Composable
private fun MonthHead(year: TrekYear, month: Int, day: Int, seen: (Double) -> String, onBack: () -> Unit) = CardHead(
    monthAndYear(year.year, month),
    figure = named(shortDay(year.year, month, day), seen(year.dayMeters[month][day - 1])), onBack = onBack,
)

/** The kilometres of the year and of its marked [month], which is null if that belongs to another year. */
@Composable
private fun YearHead(year: TrekYear, month: Int?, seen: (Double) -> String) = CardHead(
    stringResource(R.string.profile_year_total, year.year.toString(), seen(year.meters)),
    figure = month?.let { named(monthName(it), seen(year.monthMeters[it])) },
)

/** The months of each year. [marked] and the month that [onOpen] gets are counted from January of the first year. */
@Composable
private fun YearPager(
    years: List<TrekYear>, marked: Int, pager: PagerState, heard: (Double) -> String, opened: () -> Float,
    canSlide: Boolean, canOpen: Boolean, onOpen: (Int) -> Unit,
) = HorizontalPager(
    pager, userScrollEnabled = canSlide,
    flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = Flow.glideFor(GLIDE_MILLIS)),
) { page ->
    val first = page * MONTHS
    val meters = years[page].monthMeters
    MonthBars(
        meters, marked - first, name = { named(monthName(it), heard(meters[it])) }, opened, canOpen,
        onOpen = { onOpen(first + it) },
    )
}

/** The days of one month, which come out of its bar. */
@Composable
private fun MonthDays(
    year: TrekYear, month: Int, chosen: Int, wasMarked: Boolean, heard: (Double) -> String, opened: () -> Float,
    onChoose: (Int) -> Unit,
) {
    val page = LocalPageColors.current
    val days = year.dayMeters[month]
    val bar = MonthBar(
        middle = (month + 0.5f) / MONTHS,
        height = barHeight(year.monthMeters[month], year.monthMeters.maxOrNull() ?: 0.0),
        color = if (wasMarked) page.key else page.bar,
    )
    DayBars(
        days, chosen, name = { named(longDay(year.year, month, it), heard(days[it - 1])) }, from = bar, opened,
        onChoose,
    )
}
