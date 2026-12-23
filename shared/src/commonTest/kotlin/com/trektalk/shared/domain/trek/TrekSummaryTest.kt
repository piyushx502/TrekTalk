package com.trektalk.shared.domain.trek

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrekSummaryTest {
    private fun point(latitude: Double, longitude: Double, second: Int, altitude: Double? = null) =
        TrackPoint(second + 1L, 1, second * 1000L, latitude, longitude, 5f, altitude, null, null)

    @Test
    fun `a way to the north goes up and fills the longer side`() {
        val shape = routeShape(List(100) { point(30 + it * 0.0001, 79.0, it * 12) })
        assertEquals(0.5f, shape.first().y, 0.01f)
        assertEquals(-0.5f, shape.last().y, 0.02f)
        assertTrue(shape.all { it.x == 0f })
    }

    @Test
    fun `east and north are equally long wherever the trek was`() {
        // At 60 degrees north, a degree of longitude is half as long as one of latitude.
        val shape = routeShape(listOf(point(60.0, 10.0, 0), point(60.01, 10.0, 900), point(60.01, 10.02, 1800)))
        val width = shape.maxOf { it.x } - shape.minOf { it.x }
        val height = shape.maxOf { it.y } - shape.minOf { it.y }
        assertEquals(1f, width / height, 0.01f)
    }

    @Test
    fun `somebody who stood still gets a small spot and not the errors of GPS`() {
        val shape = routeShape(List(50) { point(30 + it % 3 * 0.00001, 79.0 + it % 2 * 0.00001, it * 12) })
        assertTrue(shape.all { it.x in -0.05f..0.05f && it.y in -0.05f..0.05f })
        assertEquals(1, routeShape(listOf(point(30.0, 79.0, 0))).size)
        assertEquals(emptyList(), routeShape(emptyList()))
        assertNull(routeArea(emptyList()))
    }

    @Test
    fun `a long trek gets few points`() {
        val shape = routeShape(List(9_000) { point(30 + it * 0.00003, 79.0, it * 3) })
        assertTrue(shape.size < 100, "${shape.size} points")
    }

    @Test
    fun `the area is the middle of the route and its longer side`() {
        val area = checkNotNull(routeArea(listOf(point(30.0, 79.0, 0), point(30.02, 79.01, 900))))
        assertEquals(30.01, area.latitude, 1e-9)
        assertEquals(79.005, area.longitude, 1e-9)
        assertEquals(2_224.0, area.meters, 1.0)
    }

    @Test
    fun `without heights the climb is not known`() {
        val flat = List(20) { point(30 + it * 0.001, 79.0, it * 60) }
        assertNull(trekSummary(flat).elevationGainMeters)
        assertEquals(0.0, trekSummary(flat.map { it.copy(altitude = 500.0) }).elevationGainMeters)
    }
}
