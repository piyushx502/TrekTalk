package com.trektalk.shared.domain.trek

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MountainTest {
    private fun way(count: Int = 101, altitude: (Int) -> Double) =
        List(count) { ClimbPoint(it * 100.0, altitude(it), 0) }

    @Test
    fun `without a climb there is no mountain`() {
        assertEquals(emptyList(), mountain(emptyList()))
        assertEquals(emptyList(), mountain(listOf(ClimbPoint(0.0, 3_000.0, 0))))
        assertEquals(emptyList(), mountain(List(5) { ClimbPoint(0.0, 3_000.0 + it, 0) }))
    }

    @Test
    fun `it follows the heights from the start to the end`() {
        val heights = mountain(way { if (it <= 25) 2_000.0 + it * 40 else 3_000.0 - (it - 25) * 10 })
        assertEquals(0f, heights.first())
        assertEquals(0.25f, heights.last(), 0.001f)
        assertEquals(1f, heights.max())
        assertEquals(heights.lastIndex * 0.25f, heights.indexOf(1f).toFloat(), 0.51f)
        assertTrue(heights.all { it in 0f..1f })
    }

    @Test
    fun `a flat walk stays low and a high mountain fills the drawing`() {
        assertEquals(0.1f, mountain(way { 800.0 + it * 0.5 }).max(), 0.001f)
        assertEquals(0f, mountain(way { 800.0 }).max())
        assertEquals(1f, mountain(way { 800.0 + it * 5 }).max())
        assertEquals(1f, mountain(way { 800.0 + it * 30 }).max())
    }

    @Test
    fun `a short peak between two places of the drawing is not lost`() {
        val heights = mountain(way(1_001) { if (it == 507) 1_600.0 else 1_000.0 })
        assertEquals(1f, heights.max())
        assertTrue(abs(heights.indexOf(1f) - 0.507f * heights.lastIndex) < 1)
    }

    @Test
    fun `two treks do not look the same`() {
        assertTrue(mountain(way { it * 10.0 }) != mountain(way { it * it * 0.1 }))
    }
}
