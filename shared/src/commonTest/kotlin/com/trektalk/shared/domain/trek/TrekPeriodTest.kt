package com.trektalk.shared.domain.trek

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class TrekPeriodTest {
    private val zone = TimeZone.of("Asia/Kolkata")

    private fun millis(text: String) = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()

    private fun trek(id: Long, start: String) =
        FinishedTrek(Trek(id, millis(start), millis(start) + 1_000, TrackingMode.Endurance))

    private fun day(text: String) = LocalDate.parse(text).toEpochDays().toInt()

    private fun ids(period: TrekPeriod, vararg starts: String, now: String = "2026-09-16T12:00") =
        treksIn(period, starts.mapIndexed { i, start -> trek(i + 1L, start) }, millis(now), zone).map { it.trek.id }

    @Test
    fun `both end days are included, from the first minute to the last`() {
        val period = TrekPeriod.Days(day("2026-09-10"), day("2026-09-12"))
        val found = ids(period, "2026-09-09T23:59", "2026-09-10T00:00", "2026-09-12T23:59", "2026-09-13T00:00")
        assertEquals(listOf(2L, 3L), found)
    }

    @Test
    fun `the day is the one of the phone's time zone`() {
        // In UTC this trek still began on 9 September.
        val period = TrekPeriod.Days(day("2026-09-10"), day("2026-09-10"))
        assertEquals(listOf(1L), ids(period, "2026-09-10T02:00"))
    }

    @Test
    fun `this week begins on the day the phone says`() {
        // 16 September 2026 is a Wednesday.
        val starts = arrayOf("2026-09-13T10:00", "2026-09-14T00:00", "2026-09-20T23:59", "2026-09-21T00:00")
        assertEquals(listOf(2L, 3L), ids(TrekPeriod.ThisWeek(1), *starts))
        assertEquals(listOf(1L, 2L), ids(TrekPeriod.ThisWeek(7), *starts))
    }

    @Test
    fun `this month and this year end at their last day`() {
        val starts = arrayOf("2025-09-16T10:00", "2026-01-01T00:00", "2026-09-30T23:59", "2026-10-01T00:00")
        assertEquals(listOf(3L), ids(TrekPeriod.ThisMonth, *starts))
        assertEquals(listOf(2L, 3L, 4L), ids(TrekPeriod.ThisYear, *starts))
    }
}
