package com.trektalk.shared.domain.trek

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus

private const val DAYS_IN_WEEK = 7

/** A time to see the treks of. */
sealed interface TrekPeriod {
    /** The week begins on the day [startsOn], 1 for Monday to 7 for Sunday. */
    data class ThisWeek(val startsOn: Int) : TrekPeriod

    data object ThisMonth : TrekPeriod

    data object ThisYear : TrekPeriod

    /** Both days are part of it. Days are counted from 1 January 1970. */
    data class Days(val first: Int, val last: Int) : TrekPeriod
}

/** The treks that began in this [period]. Each trek belongs to the day on which it began in [zone]. */
fun treksIn(period: TrekPeriod, treks: List<FinishedTrek>, nowMillis: Long, zone: TimeZone): List<FinishedTrek> {
    val days = period.days(dayOf(nowMillis, zone))
    return treks.filter { dayOf(it.trek.startedAt, zone) in days }
}

private fun TrekPeriod.days(today: LocalDate): ClosedRange<LocalDate> = when (this) {
    is TrekPeriod.ThisWeek -> {
        val since = (today.dayOfWeek.isoDayNumber - startsOn + DAYS_IN_WEEK) % DAYS_IN_WEEK
        val first = today.minus(since, DateTimeUnit.DAY)
        first..first.plus(DAYS_IN_WEEK - 1, DateTimeUnit.DAY)
    }

    TrekPeriod.ThisMonth -> {
        val first = LocalDate(today.year, today.month, 1)
        first..first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
    }

    TrekPeriod.ThisYear -> LocalDate(today.year, 1, 1)..LocalDate(today.year, 12, 31)

    is TrekPeriod.Days -> LocalDate.fromEpochDays(first)..LocalDate.fromEpochDays(last)
}
