package com.trektalk.history

import com.trektalk.history.view.components.byMonth
import com.trektalk.history.view.components.hourRuler
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrekLogTest {
    private val india = ZoneId.of("Asia/Kolkata")

    private fun trek(id: Long, start: String, minutes: Long = 60): Trek {
        val begin = Instant.parse(start).toEpochMilli()
        return Trek(id, begin, begin + minutes * 60_000, TrackingMode.Endurance)
    }

    private fun lasting(vararg minutes: Long) =
        minutes.mapIndexed { i, length -> trek(i.toLong(), "2026-09-27T01:00:00Z", length) }

    @Test
    fun `the newest month and the newest trek come first`() {
        val months = byMonth(
            listOf(
                trek(1, "2026-08-02T01:00:00Z"), trek(2, "2026-09-26T01:00:00Z"), trek(3, "2026-09-27T01:00:00Z"),
            ),
            india,
        )
        assertEquals(listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 8)), months.map { it.month })
        assertEquals(listOf(listOf(3L, 2L), listOf(1L)), months.map { month -> month.treks.map { it.id } })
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
    fun `the ruler is just long enough for the longest trek`() {
        assertEquals(1, hourRuler(lasting(10)).hours)
        assertEquals(1, hourRuler(lasting(60)).hours)
        assertEquals(2, hourRuler(lasting(61)).hours)
        assertEquals(16, hourRuler(lasting(10, 14 * 60)).hours)
    }

    @Test
    fun `a short and a long trek stand on the same ruler`() {
        val treks = lasting(10, 14 * 60)
        val ruler = hourRuler(treks)
        assertEquals(10 / 960f, ruler.part(treks[0].durationMillis), 0.0001f)
        assertEquals(14 / 16f, ruler.part(treks[1].durationMillis), 0.0001f)
    }

    @Test
    fun `a forgotten recording does not make the others too short to see`() {
        val treks = lasting(4 * 60, 60 * 60)
        val ruler = hourRuler(treks)
        assertEquals(24, ruler.hours)
        assertEquals(1f, ruler.part(treks[1].durationMillis))
        assertTrue(ruler.isPastEnd(treks[1].durationMillis))
        assertFalse(ruler.isPastEnd(treks[0].durationMillis))
    }

    @Test
    fun `every ruler begins and ends with a number on a long mark`() {
        for (hours in 1L..24L) {
            val ruler = hourRuler(lasting(hours * 60))
            assertEquals(0, ruler.labels.first())
            assertEquals(ruler.hours, ruler.labels.last())
            assertEquals(0, ruler.marks % ruler.longMarkEvery)
            assertTrue(ruler.labels.size in 2..5)
        }
    }
}
