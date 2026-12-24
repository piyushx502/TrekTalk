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
    fun `a trek belongs to the month in which it began here, and only this year is shown`() {
        val sums = sums(
            trek("2025-12-31T18:00:00Z", 1.0), // Still 2025 in India.
            trek("2025-12-31T19:00:00Z", 10.0), // Already 2026.
            trek("2026-12-01T03:00:00Z", 100.0),
            trek("2026-12-20T03:00:00Z", 1_000.0),
        )
        assertEquals(2026, sums.year.year)
        assertEquals(11, sums.year.thisMonth)
        assertEquals(listOf(10.0) + List(10) { 0.0 } + 1_100.0, sums.year.monthMeters)
        assertEquals(1_110.0, sums.year.meters)
        assertEquals(1_111.0, sums.distanceMeters)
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
