package com.trektalk.shared.domain.trek

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrekWayTest {
    /** Straight north, 10 metres between two points. [seconds] is how long it takes to the next one. */
    private fun view(
        count: Int, seconds: (Int) -> Int = { 10 }, altitude: (Int) -> Double? = { 1000.0 },
    ): TrekView {
        var clock = 0L
        val points = List(count) {
            if (it > 0) clock += seconds(it - 1) * 1000
            TrackPoint(it + 1L, 1, clock, 30 + it * 10 / METERS_PER_DEGREE, 79.0, 5f, altitude(it), 1f, 0f)
        }
        return TrekView(Trek(1, 0, clock, TrackingMode.Endurance), points, trackStats(points))
    }

    @Test
    fun `every kilometre has its own time and the fastest is marked`() {
        // The second kilometre is twice as fast.
        val way = view(301, seconds = { if (it in 100..199) 5 else 10 }).way()
        assertEquals(listOf(1, 2, 3), way.kilometers.map { it.number })
        assertEquals(1000.0, way.kilometers[0].millis / 1000.0, 15.0)
        assertEquals(500.0, way.kilometers[1].millis / 1000.0, 15.0)
        assertEquals(listOf(false, true, false), way.kilometers.map { it.isFastest })
    }

    @Test
    fun `together the kilometres take as long as the trek with its rests`() {
        val view = view(360, seconds = { if (it == 150) 1_800 else 10 })
        val kilometers = view.way().kilometers
        assertEquals(view.trek.durationMillis, kilometers.sumOf { it.millis })
        assertTrue(kilometers[1].millis > 1_800_000)
    }

    @Test
    fun `a last piece keeps its length and is never the fastest`() {
        val last = view(341, seconds = { if (it >= 300) 2 else 10 }).way().kilometers.last()
        assertEquals(400.0, last.meters, 12.0)
        assertFalse(last.isWhole || last.isFastest)
        assertEquals(200.0, last.millisPerKilometer / 1000, 10.0)
    }

    @Test
    fun `a very short last piece is left out`() {
        assertEquals(3, view(307).way().kilometers.size)
        assertEquals(emptyList(), view(8).way().kilometers)
        assertEquals(emptyList(), view(0).way().kilometers)
    }

    @Test
    fun `the only kilometre is not the fastest`() {
        assertTrue(view(150).way().kilometers.none { it.isFastest })
    }

    @Test
    fun `a kilometre says how much higher it ended`() {
        val way = view(301) { 1000.0 + if (it < 200) it else 400 - it }.way()
        assertEquals(100.0, assertNotNull(way.kilometers[0].climbMeters), 5.0)
        assertEquals(-100.0, assertNotNull(way.kilometers[2].climbMeters), 5.0)
        assertNull(view(301) { null }.way().kilometers[0].climbMeters)
    }

    @Test
    fun `a clock that was set back does not make a negative time`() {
        val view = view(301)
        val points = view.points.mapIndexed { i, at -> if (i < 150) at else at.copy(time = at.time - 3_600_000) }
        assertTrue(view.copy(points = points).way().kilometers.all { it.millis >= 0 })
    }

    @Test
    fun `flat sloping and steep parts are told apart both up and down`() {
        // A kilometre flat, one that rises 15 in 100, one that rises 30, and one that falls 30.
        fun height(at: Int) = 1000.0 + when {
            at < 100 -> 0.0
            at < 200 -> (at - 100) * 1.5
            at < 300 -> 150 + (at - 200) * 3.0
            else -> 450 - (at - 300) * 3.0
        }
        val slopes = view(401) { height(it) }.way().slopes
        val expected = listOf(Steepness.Flat, Steepness.Sloping, Steepness.Steep)
        // The top itself is flat for a moment, which may or may not be long enough to be seen.
        assertEquals(expected, slopes.map { it.steepness }.take(3))
        assertEquals(Steepness.Steep, slopes.last().steepness)
        assertEquals(1000.0, slopes[0].to, 120.0)
        assertEquals(2000.0, slopes[1].to, 120.0)
    }

    @Test
    fun `the pieces cover the whole way without a gap and none is too short to see`() {
        val way = view(900) { 2000 + 80 * sin(it * PI / 40) + 25 * sin(it / 5.0) }.way()
        assertEquals(0.0, way.slopes.first().from)
        assertEquals(way.meters, way.slopes.last().to, 0.001)
        way.slopes.zipWithNext { a, b ->
            assertEquals(a.to, b.from)
            assertTrue(a.steepness != b.steepness)
        }
        assertTrue(way.slopes.all { it.to - it.from >= way.meters * 0.05 })
    }

    @Test
    fun `height that wobbles on flat ground is flat`() {
        val slopes = view(500) { 1000.0 + if (it % 2 == 0) 6 else -6 }.way().slopes
        assertEquals(listOf(Steepness.Flat), slopes.map { it.steepness })
    }

    @Test
    fun `the highest place is not a single wrong height`() {
        val way = view(400) { if (it == 50) 1500.0 else 1000.0 + if (it < 300) it else 600 - it }.way()
        assertEquals(1300.0, assertNotNull(way.highest).altitude, 10.0)
        assertNull(view(400) { null }.way().highest)
    }

    private companion object {
        const val METERS_PER_DEGREE = 111_195.0
    }
}
