package com.trektalk.shared.domain.trek

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClimbTest {
    /** 11 metres north and [climb] metres up every 12 seconds. */
    private fun walk(count: Int, climb: Double = 1.0, altitude: (Int) -> Double? = { 1000 + it * climb }) =
        List(count) {
            TrackPoint(it + 1L, 1, it * 12_000L, 30.0 + it * 0.0001, 79.0, 5f, altitude(it), 1f, 0f)
        }

    @Test
    fun `a trek without heights has no climb`() {
        assertEquals(emptyList(), climb(emptyList()))
        assertEquals(emptyList(), climb(walk(50) { null }))
        assertEquals(emptyList(), climb(walk(50) { i -> 1000.0.takeIf { i < 5 } }))
    }

    @Test
    fun `somebody who did not move has no climb`() {
        assertEquals(emptyList(), climb(List(50) { walk(1).single().copy(id = it + 1L, time = it * 12_000L) }))
    }

    @Test
    fun `the way is as long as the distance of the trek`() {
        val points = walk(2_000)
        assertEquals(trackStats(points).distanceMeters, climb(points).last().meters, 0.001)
        assertEquals(0.0, climb(points).first().meters)
    }

    @Test
    fun `a long trek is drawn with few points that go on along the way`() {
        val climb = climb(walk(5_000))
        assertTrue(climb.size in 100..260, "${climb.size} points")
        assertTrue(climb.zipWithNext().all { (a, b) -> b.meters >= a.meters && b.altitude >= a.altitude })
    }

    @Test
    fun `one wrong height makes no peak`() {
        val climb = climb(walk(200) { if (it == 100) 1090.0 else 1000.0 })
        assertTrue(climb.all { abs(it.altitude - 1000) <= 10.001 })
    }

    @Test
    fun `points without a height still count towards the distance`() {
        val points = walk(400) { i -> (1000.0 + i).takeIf { i % 3 == 0 } }
        assertEquals(trackStats(points).distanceMeters, climb(points).last().meters, 20.0)
    }

    @Test
    fun `a rest at the end makes no step`() {
        val walk = walk(100)
        // GPS height wanders although nobody moves.
        val rest = List(40) { walk.last().copy(id = 101L + it, time = (100L + it) * 12_000, altitude = 1099.0 + it) }
        val climb = climb(walk + rest)
        assertTrue(climb.zipWithNext().all { (a, b) -> b.meters - a.meters > 1 }, "${climb.takeLast(3)}")
        assertEquals(trackStats(walk).distanceMeters, climb.last().meters, 0.001)
    }
}
