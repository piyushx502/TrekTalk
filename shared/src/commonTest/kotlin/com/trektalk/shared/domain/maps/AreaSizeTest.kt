package com.trektalk.shared.domain.maps

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AreaSizeTest {
    private val manali = Bounds(32.20, 77.15, 32.28, 77.25)

    @Test
    fun `tiles are counted like the map does`() {
        // One tile per level and source for a single point: levels 0 to 14, and relief 0 to 6.
        assertEquals(15L + 7, Bounds(32.24, 77.19, 32.24, 77.19).tileCount())
        // The whole world has 4 to the power of z tiles.
        val world = (0..14).sumOf { 1L shl (2 * it) } + (0..6).sumOf { 1L shl (2 * it) }
        assertEquals(world, Bounds(-90.0, -180.0, 90.0, 180.0).tileCount())
        assertTrue(manali.tileCount() in 40..80)
        assertTrue(Bounds(32.0, 77.0, 32.8, 77.9).tileCount() < MAX_AREA_TILES)
        assertTrue(Bounds(31.5, 76.5, 32.8, 78.0).tileCount() > MAX_AREA_TILES)
    }

    @Test
    fun `the size is estimated from samples inside the area`() {
        val area = Bounds(32.0, 77.0, 32.8, 77.9)
        val sample = area.sample(Random(1))
        assertEquals(32, sample.size)
        assertEquals(sample.size, sample.distinct().size)
        assertEquals(sample.toSet().size, sample.count { it.z in 11..14 })
        val bytes = area.expectedBytes(sample.associateWith { 10_000 })
        assertTrue(bytes in area.tileCount() * 9_000..area.tileCount() * 11_500, "$bytes")
        // A tiny area has fewer tiles than the sample would take.
        assertEquals(4, Bounds(32.24, 77.19, 32.24, 77.19).sample().size)
    }
}
