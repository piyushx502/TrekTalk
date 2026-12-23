package com.trektalk.history.view.components

import com.trektalk.shared.domain.trek.Trek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal data class TrekMonth(val month: YearMonth, val treks: List<Trek>)

/** The newest month first, and in it the newest trek. A trek belongs to the month in which it began. */
internal fun byMonth(treks: List<Trek>, zone: ZoneId = ZoneId.systemDefault()): List<TrekMonth> =
    treks.sortedByDescending { it.startedAt }
        .groupBy { YearMonth.from(Instant.ofEpochMilli(it.startedAt).atZone(zone)) }
        .map { (month, inMonth) -> TrekMonth(month, inMonth) }

private const val HOUR_MILLIS = 3_600_000f

/** A ruler of so many [hours], with a number at every [labelEvery]th hour. */
internal data class HourRuler(val hours: Int, val marksPerHour: Int, val labelEvery: Int) {
    val marks: Int get() = hours * marksPerHour
    val longMarkEvery: Int get() = labelEvery * marksPerHour
    val labels: List<Int> get() = (0..hours step labelEvery).toList()

    /** Which part of the ruler a trek takes. */
    fun part(millis: Long): Float = (millis / HOUR_MILLIS / hours).coerceIn(0f, 1f)

    fun isPastEnd(millis: Long): Boolean = millis > hours * HOUR_MILLIS
}

/** Each has two to five numbers, which also fit on a small phone. */
private val HourRulers = listOf(
    HourRuler(hours = 1, marksPerHour = 4, labelEvery = 1),
    HourRuler(hours = 2, marksPerHour = 4, labelEvery = 1),
    HourRuler(hours = 4, marksPerHour = 2, labelEvery = 1),
    HourRuler(hours = 6, marksPerHour = 2, labelEvery = 2),
    HourRuler(hours = 8, marksPerHour = 1, labelEvery = 2),
    HourRuler(hours = 12, marksPerHour = 1, labelEvery = 3),
    HourRuler(hours = 16, marksPerHour = 1, labelEvery = 4),
    HourRuler(hours = 24, marksPerHour = 1, labelEvery = 6),
)

/**
 * The shortest ruler on which every trek fits. It never gets longer than a day, because one recording that somebody
 * forgot to finish would make every other trek too short to be seen.
 */
internal fun hourRuler(treks: List<Trek>): HourRuler {
    val longest = treks.maxOfOrNull { it.durationMillis } ?: 0L
    return HourRulers.firstOrNull { !it.isPastEnd(longest) } ?: HourRulers.last()
}
