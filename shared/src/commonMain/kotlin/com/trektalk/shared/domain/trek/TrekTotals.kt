package com.trektalk.shared.domain.trek

import kotlinx.datetime.TimeZone

/** The best trek in one way: its [value] in metres, and when it began. */
data class TrekRecord(val value: Double, val startedAt: Long, val trekId: Long)

/** What needs the way of every trek. Without a single height, nobody knows the climb and the highest place. */
data class TrekSums(
    val distanceMeters: Double,
    val climbMeters: Double?,
    val longest: TrekRecord?,
    val mostClimb: TrekRecord?,
    val highest: TrekRecord?,
    val calendar: TrekCalendar,
)

/** All finished treks. [sums] is null until every trek is worked out, because a sum that grows looks like a mistake. */
data class TrekTotals(val count: Int, val durationMillis: Long, val sums: TrekSums?)

fun trekTotals(treks: List<FinishedTrek>, nowMillis: Long, zone: TimeZone): TrekTotals {
    val duration = treks.sumOf { it.trek.durationMillis }
    val known = treks.map { trek -> trek.summary?.let { trek.trek to it } }
    if (null in known) return TrekTotals(treks.size, duration, sums = null)
    val all = known.filterNotNull()
    fun best(value: (TrekSummary) -> Double?): TrekRecord? =
        all.mapNotNull { (trek, summary) -> value(summary)?.let { TrekRecord(it, trek.startedAt, trek.id) } }
            .maxByOrNull { it.value }

    val climbs = all.mapNotNull { (_, summary) -> summary.elevationGainMeters }
    return TrekTotals(
        treks.size, duration,
        TrekSums(
            distanceMeters = all.sumOf { (_, summary) -> summary.distanceMeters },
            climbMeters = if (climbs.isEmpty()) null else climbs.sum(),
            longest = best { it.distanceMeters },
            mostClimb = best { it.elevationGainMeters },
            highest = best { it.highestMeters },
            calendar = trekCalendar(all, dayOf(nowMillis, zone), zone),
        ),
    )
}
