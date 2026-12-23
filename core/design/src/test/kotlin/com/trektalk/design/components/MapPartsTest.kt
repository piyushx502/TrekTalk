package com.trektalk.design.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPartsTest {
    private val route = listOf(30.0, 30.01, 30.01, 30.04).map { MapPoint(it, 79.0) }

    @Test
    fun `a route is drawn evenly along its way`() {
        val part = RoutePart(route)
        assertEquals(emptyList<MapPoint>(), part.until(0f))
        assertEquals(30.02, part.until(0.5f).last().latitude, 0.0001)
        assertEquals(route.last(), part.until(1f).last())
    }

    @Test
    fun `a route of one place or none can be drawn`() {
        assertEquals(emptyList<MapPoint>(), RoutePart(emptyList()).until(0.5f))
        assertEquals(route.take(1), RoutePart(route.take(1)).until(0.5f))
    }

    @Test
    fun `a long route is drawn with few points and keeps its end`() {
        val long = List(9_000) { MapPoint(30 + it * 0.0001, 79.0) }
        val all = RoutePart(long).until(1f)
        assertTrue("${all.size} points", all.size <= 402)
        assertEquals(long.last(), all.last())
    }

    @Test
    fun `a square of half the size is one step closer`() {
        val far = MapSquare(32.0, 77.0, metersPerDp = 40.0, side = 88)
        assertEquals(far.zoom() + 1, far.copy(metersPerDp = 20.0).zoom(), 0.0001)
    }
}
