package com.trektalk.history

import com.trektalk.history.view.components.byMonth
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekSummary
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrekLogTest {
    private val india = ZoneId.of("Asia/Kolkata")

    private fun trek(id: Long, start: String, meters: Double? = null): FinishedTrek {
        val begin = Instant.parse(start).toEpochMilli()
        val trek = Trek(id, begin, begin + 3_600_000, TrackingMode.Endurance)
        return FinishedTrek(trek, meters?.let { TrekSummary(it, null, emptyList()) })
    }

    @Test
    fun `the newest month and the newest trek come first`() {
        val months = byMonth(
            listOf(
                trek(1, "2026-08-02T01:00:00Z"), trek(2, "2026-09-26T01:00:00Z"), trek(3, "2026-09-27T01:00:00Z"),
            ),
            india,
        )
        assertEquals(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 8)), months.map { it.month })
        assertEquals(listOf(listOf(3L, 2L), listOf(1L)), months.map { month -> month.treks.map { it.trek.id } })
    }

    @Test
    fun `the month changes at midnight of the phone's own clock`() {
        val months = byMonth(listOf(trek(1, "2026-08-31T18:29:00Z"), trek(2, "2026-08-31T18:30:00Z")), india)
        assertEquals(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 8)), months.map { it.month })
    }

    @Test
    fun `the same month of another year is another month`() {
        val months = byMonth(listOf(trek(1, "2025-12-31T01:00:00Z"), trek(2, "2026-12-31T01:00:00Z")), india)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2025, 12)), months.map { it.month })
    }

    @Test
    fun `one trek is one month`() {
        assertEquals(listOf(1), byMonth(listOf(trek(1, "2026-09-27T01:00:00Z")), india).map { it.treks.size })
        assertTrue(byMonth(emptyList(), india).isEmpty())
    }

    @Test
    fun `a month has a total only when all its treks are known`() {
        val day = "2026-09-26T01:00:00Z"
        assertEquals(3_000.0, byMonth(listOf(trek(1, day, 1_000.0), trek(2, day, 2_000.0))).single().distanceMeters)
        assertNull(byMonth(listOf(trek(1, day, 1_000.0), trek(2, day))).single().distanceMeters)
    }
}
