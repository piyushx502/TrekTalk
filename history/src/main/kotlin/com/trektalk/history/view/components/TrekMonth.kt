package com.trektalk.history.view.components

import com.trektalk.shared.domain.trek.FinishedTrek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

internal data class TrekMonth(val month: YearMonth, val treks: List<FinishedTrek>) {
    /** Null until every trek of the month is worked out. A sum that grows would look like a mistake. */
    val distanceMeters: Double?
        get() = treks.map { it.summary ?: return null }.sumOf { it.distanceMeters }
}

/** The newest month first, and in it the newest trek. A trek belongs to the month in which it began. */
internal fun byMonth(treks: List<FinishedTrek>, zone: ZoneId = ZoneId.systemDefault()): List<TrekMonth> =
    treks.sortedByDescending { it.trek.startedAt }
        .groupBy { YearMonth.from(Instant.ofEpochMilli(it.trek.startedAt).atZone(zone)) }
        .map { (month, inMonth) -> TrekMonth(month, inMonth) }
