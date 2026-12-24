package com.trektalk.shared.domain.trek

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class TrekTotalsTest {
    private val india = TimeZone.of("Asia/Kolkata")
    private val now = millis("2026-12-24T06:00:00Z")

    private fun millis(text: String) = Instant.parse(text).toEpochMilliseconds()

    private fun trek(
        start: String, meters: Double, climb: Double? = null, highest: Double? = null, id: Long = 1,
    ) = FinishedTrek(
        Trek(id, millis(start), millis(start) + 3_600_000, TrackingMode.Endurance),
        TrekSummary(meters, climb, emptyList(), highestMeters = highest),
    )

    private fun sums(vararg treks: FinishedTrek) = assertNotNull(trekTotals(treks.toList(), now, india).sums)

    @Test
    fun `treks are added up and the best of each kind is found`() {
        val may = trek("2026-05-23T03:00:00Z", 9_000.0, 1_140.0, 2_875.0, id = 4)
        val october = trek("2026-10-11T03:00:00Z", 18_400.0, 400.0, 1_900.0, id = 7)
        val totals = trekTotals(listOf(may, october), now, india)
        assertEquals(2, totals.count)
        assertEquals(7_200_000, totals.durationMillis)
        val sums = assertNotNull(totals.sums)
        assertEquals(27_400.0, sums.distanceMeters)
        assertEquals(1_540.0, sums.climbMeters)
        assertEquals(TrekRecord(18_400.0, october.trek.startedAt, 7), sums.longest)
        assertEquals(TrekRecord(1_140.0, may.trek.startedAt, 4), sums.mostClimb)
        assertEquals(TrekRecord(2_875.0, may.trek.startedAt, 4), sums.highest)
    }

    @Test
    fun `nothing is added up until every trek is worked out`() {
        val open = trek("2026-05-23T03:00:00Z", 9_000.0).copy(summary = null)
        val totals = trekTotals(listOf(open, trek("2026-06-01T03:00:00Z", 500.0)), now, india)
        assertEquals(2, totals.count)
        assertNull(totals.sums)
    }

    @Test
    fun `a trek without heights counts only for the distance`() {
        val sums = sums(trek("2026-05-23T03:00:00Z", 9_000.0), trek("2026-06-01T03:00:00Z", 500.0, 30.0, 900.0))
        assertEquals(30.0, sums.climbMeters)
        assertEquals(500.0 + 9_000.0, sums.distanceMeters)
        val flat = sums(trek("2026-05-23T03:00:00Z", 9_000.0))
        assertNull(flat.climbMeters)
        assertNull(flat.mostClimb)
        assertNull(flat.highest)
    }

    @Test
    fun `a trek belongs to the day on which it began here, and the first year is 2026`() {
        val sums = sums(
            trek("2025-12-31T18:00:00Z", 1.0), // Still 2025 in India.
            trek("2025-12-31T19:00:00Z", 10.0), // Already 2026.
            trek("2026-12-01T03:00:00Z", 100.0),
            trek("2026-12-20T03:00:00Z", 1_000.0),
            trek("2026-12-20T09:00:00Z", 500.0),
        )
        val calendar = sums.calendar
        assertEquals(11 to 24, calendar.month to calendar.day)
        val year = calendar.years.single()
        assertEquals(2026, year.year)
        assertEquals(listOf(10.0) + List(10) { 0.0 } + 1_600.0, year.monthMeters)
        assertEquals(1_500.0, year.dayMeters[11][19])
        assertEquals(1_610.0, year.meters)
        assertEquals(1_611.0, sums.distanceMeters)
    }

    @Test
    fun `every year since the first has all its days`() {
        val calendar = emptyCalendar(2028, month = 1, day = 29)
        assertEquals(listOf(2026, 2027, 2028), calendar.years.map { it.year })
        assertEquals(listOf(365, 365, 366), calendar.years.map { year -> year.dayMeters.sumOf { it.size } })
        assertEquals(listOf(2026), emptyCalendar(2019, 0, 1).years.map { it.year }, "a phone with a wrong date")
        val leapFallback = emptyCalendar(2024, month = 1, day = 29)
        assertEquals(1 to 28, leapFallback.month to leapFallback.day)
        assertEquals(0L, Trek(1, startedAt = 10_000, endedAt = 5_000, mode = TrackingMode.Endurance).durationMillis)
    }

    @Test
    fun `without treks there is no record`() {
        val totals = trekTotals(emptyList(), now, india)
        assertEquals(0, totals.count)
        assertNull(assertNotNull(totals.sums).longest)
    }

    @Test
    fun `the highest place is the same as on the page of the trek`() {
        val points = List(200) {
            val height = 1_000.0 + if (it < 100) it else 200 - it
            TrackPoint(it + 1L, 1, it * 12_000L, 30 + it * 0.0002, 79.0, 5f, height, null, null)
        }
        val view = TrekView(Trek(1, 0, 2_400_000, TrackingMode.Endurance), usablePoints(points), trackStats(points))
        assertEquals(assertNotNull(view.way().highest).altitude, trekSummary(points).highestMeters)
    }
}
