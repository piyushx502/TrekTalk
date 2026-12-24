package com.trektalk.shared.domain.trek

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** There was no app before this year. */
const val FIRST_YEAR = 2026

/** The metres of one year. [dayMeters] has a list for each month, January first, with a value for each of its days. */
data class TrekYear(val year: Int, val dayMeters: List<List<Double>>) {
    val monthMeters: List<Double> = dayMeters.map { it.sum() }
    val meters: Double get() = monthMeters.sum()
}

/** All years since the first one. The last is the present one. [month] is 0 in January, and [day] is 1 on its first. */
data class TrekCalendar(val years: List<TrekYear>, val month: Int, val day: Int)

/** A calendar without treks, for as long as they are not known. */
fun emptyCalendar(year: Int, month: Int, day: Int): TrekCalendar =
    trekCalendar(emptyList(), LocalDate(year, month + 1, day), TimeZone.UTC)

/** Everything a trek has belongs to the day on which it began. */
internal fun trekCalendar(treks: List<Pair<Trek, TrekSummary>>, today: LocalDate, zone: TimeZone): TrekCalendar {
    val meters = mutableMapOf<LocalDate, Double>()
    for ((trek, summary) in treks) {
        val day = dayOf(trek.startedAt, zone)
        meters[day] = (meters[day] ?: 0.0) + summary.distanceMeters
    }
    val years = (FIRST_YEAR..maxOf(FIRST_YEAR, today.year)).map { year ->
        TrekYear(
            year,
            (1..12).map { month ->
                val first = LocalDate(year, month, 1)
                val next = first.plus(1, DateTimeUnit.MONTH)
                List(first.daysUntil(next)) { meters[LocalDate(year, month, it + 1)] ?: 0.0 }
            },
        )
    }
    val shownMonth = today.month.number - 1
    val shownDay = today.day.coerceIn(1, years.last().dayMeters[shownMonth].size)
    return TrekCalendar(years, shownMonth, shownDay)
}

internal fun dayOf(millis: Long, zone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date
