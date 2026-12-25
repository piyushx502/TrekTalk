package com.trektalk.design.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPartsTest {
    private val route = listOf(30.0, 30.01, 30.01, 30.04).map { MapPoint(it, 79.0) }

    @Test
    fun `a route is drawn evenly along its way`() {
        val part = RoutePart(route)
        assertEquals(emptyList<MapPoint>(), part.between(0f, 0f))
        assertEquals(30.02, part.between(0f, 0.5f).last().latitude, 0.0001)
        assertEquals(route.last(), part.between(0f, 1f).last())
    }

    @Test
    fun `a route of one place or none can be drawn`() {
        assertEquals(emptyList<MapPoint>(), RoutePart(emptyList()).between(0f, 0.5f))
        assertEquals(route.take(1), RoutePart(route.take(1)).between(0f, 0.5f))
    }

    @Test
    fun `a long route is drawn with few points and keeps its end`() {
        val long = List(9_000) { MapPoint(30 + it * 0.0001, 79.0) }
        val all = RoutePart(long).between(0f, 1f)
        assertTrue("${all.size} points", all.size <= 1_002)
        assertEquals(long.last(), all.last())
    }

    @Test
    fun `a part of a route begins and ends exactly where it should`() {
        val part = RoutePart(route).between(0.25f, 0.75f)
        assertEquals(listOf(30.01, 30.01, 30.01, 30.03), part.map { Math.round(it.latitude * 1000) / 1000.0 })
    }

    @Test
    fun `places are found by how far somebody had walked, not by the length on the map`() {
        // The last point is far away on the map, but nobody walked there.
        val part = RoutePart(route, walked = listOf(0.0, 100.0, 100.0, 200.0))
        assertEquals(30.01, part.at(0.5f).latitude, 0.0001)
        assertEquals(30.025, part.at(0.75f).latitude, 0.0001)
    }

    private val shown = RouteOnMap(route, listOf(RoutePiece(0f, 1f, Color.Black)))
    private val aim = RouteAim(shown, width = 1000, height = 2000, density = 2f)

    /** Where a place is drawn, in pixels from the middle of what is free. */
    private fun MapSight.pixels(place: MapPoint): Pair<Double, Double> {
        val at = place.sight(zoom)
        return (at.x - x) * earth(zoom, 2f) to (at.y - y) * earth(zoom, 2f)
    }

    @Test
    fun `the whole route fits into what is free of the map`() {
        val sight = aim.sight(RouteLook(top = 100f, covered = 900f))
        val free = (2000 - 1000) / 2 - ROUTE_EDGE + 1.0
        for (place in route) {
            val (x, y) = sight.pixels(place)
            assertTrue("$x, $y", abs(x) <= 500 - ROUTE_EDGE && abs(y) <= free)
        }
        assertEquals("it uses the room", free, abs(sight.pixels(route.last()).second), 3.0)
    }

    @Test
    fun `the map comes closer to follow a place and keeps it in the middle`() {
        val whole = aim.sight(RouteLook(covered = 900f))
        val near = aim.sight(RouteLook(mark = 0.5f, isFollowed = true, covered = 900f))
        assertTrue(near.zoom > whole.zoom + 1)
        val (x, y) = near.pixels(MapPoint(30.02, 79.0))
        assertEquals(0.0, x, 0.5)
        assertEquals(0.0, y, 0.5)
        assertEquals(whole, aim.sight(RouteLook(mark = 0.5f, covered = 900f)))
    }

    @Test
    fun `one kilometre is shown closer than the whole route`() {
        val part = aim.sight(RouteLook(part = 0f..0.25f))
        assertTrue(part.zoom > aim.sight(RouteLook()).zoom + 1)
    }

    @Test
    fun `a route of one place is shown without coming too close`() {
        val one = RouteOnMap(route.take(1), listOf(RoutePiece(0f, 1f, Color.Black)))
        assertEquals(15.0, RouteAim(one, 1000, 2000, 2f).sight(RouteLook()).zoom, 0.0)
    }

    @Test
    fun `the map moves steadily to its goal and never past it`() {
        val goal = MapSight(0.7, 0.4, 15.0)
        var sight = MapSight(0.6, 0.5, 12.0)
        repeat(600) {
            val next = sight.towards(goal, 16.0, 420.0)
            assertTrue(next.x in sight.x..goal.x && next.y in goal.y..sight.y && next.zoom in sight.zoom..goal.zoom)
            sight = next
        }
        assertTrue(sight.isAt(goal.copy(x = sight.x), 2f))
    }

    @Test
    fun `the map begins to move slowly, arrives, and never goes past its goal`() {
        val goal = MapSight(0.6001, 0.5, 13.0)
        val glide = SightGlide(MapSight(0.6, 0.5, 12.0), calm = 420.0)
        val steps = List(400) { glide.step(goal, 8.0, 420.0).zoom }
        val ways = (listOf(12.0) + steps).zipWithNext { a, b -> b - a }
        assertTrue("no jolt at the start", ways.first() < ways.max() / 4)
        assertTrue("never back or past", ways.all { it >= 0 } && steps.last() <= 13.0)
        assertTrue(glide.isAt(goal, 2f))
    }

    @Test
    fun `the pale part begins at the mark and comes and goes softly`() {
        val shade = RouteShade()
        shade.step(RouteLook(mark = 0.4f), 16.0)
        assertEquals(listOf(0.4f..1f), shade.pale)
        assertTrue(shade.strength in 0.01f..0.2f)
        repeat(20) { shade.step(RouteLook(mark = 0.6f), 16.0) }
        assertEquals("the mark itself follows at once", 0.6f, shade.mark)
        assertTrue(shade.isAt(RouteLook(mark = 0.6f)))
        shade.step(RouteLook(), 16.0)
        assertEquals("it stays while it fades", listOf(0.6f..1f), shade.pale)
        repeat(20) { shade.step(RouteLook(), 16.0) }
        assertTrue(shade.isAt(RouteLook()) && shade.pale.isEmpty())
    }

    @Test
    fun `one kilometre fades before the next one comes`() {
        val shade = RouteShade()
        shade.jump(RouteLook(part = 0.2f..0.4f))
        assertEquals(listOf(0f..0.2f, 0.4f..1f), shade.pale)
        val next = RouteLook(part = 0f..0.2f)
        shade.step(next, 90.0)
        assertEquals(listOf(0f..0.2f, 0.4f..1f), shade.pale)
        assertEquals(0.5f, shade.strength, 0.01f)
        repeat(30) { shade.step(next, 16.0) }
        assertEquals(listOf(0.2f..1f), shade.pale)
        assertTrue(shade.isAt(next))
    }

    @Test
    fun `while the route draws itself, nothing is pale`() {
        val shade = RouteShade()
        repeat(20) { shade.step(RouteLook(drawn = it / 20f, mark = it / 20f), 16.0) }
        assertEquals(emptyList<Any>(), shade.pale)
        assertEquals(1f, shade.markStrength)
    }

    @Test
    fun `a long route keeps its bends where a straight line needs no points`() {
        // Straight to the east, and then straight to the north.
        val long = List(4_000) { MapPoint(30.0 + maxOf(0, it - 2_000) * 0.0001, 79.0 + minOf(it, 2_000) * 0.0001) }
        val line = RoutePart(long).between(0f, 1f)
        assertEquals(listOf(long.first(), long[2_000], long.last()), line)
    }

    @Test
    fun `the nearest place on the climb is found`() {
        val heights = listOf(0.0, 10.0, 30.0, 31.0).map { HeightPoint(it, 0.0) }
        assertEquals(listOf(0, 0, 1, 1, 2, 3, 3), listOf(-5.0, 4.0, 6.0, 19.0, 22.0, 30.9, 99.0).map(heights::nearest))
    }

    @Test
    fun `when the sheet changes, the map goes with the phone or to the place it shows`() {
        assertEquals(RoomMove.WithPhone, roomMove(isFollowing = true, hasPlace = false, isMovedByHand = false))
        assertEquals(RoomMove.ToPlace, roomMove(isFollowing = false, hasPlace = true, isMovedByHand = false))
        // Two fingers came closer, but the map still follows.
        assertEquals(RoomMove.WithPhone, roomMove(isFollowing = true, hasPlace = false, isMovedByHand = true))
    }

    @Test
    fun `a map that a finger moved stays where it is`() {
        for (hasPlace in listOf(false, true)) {
            assertEquals(RoomMove.Stay, roomMove(isFollowing = false, hasPlace, isMovedByHand = true))
        }
        assertEquals("no position yet", RoomMove.Stay, roomMove(isFollowing = false, hasPlace = false, false))
    }

    @Test
    fun `only the bottom of the map is kept free`() {
        assertEquals(listOf(0.0, 0.0, 0.0, 900.0), roomAround(CoveredPixels(bottom = 900)).toList())
        assertEquals(listOf(114.0, 0.0, 32.0, 0.0), roomAround(CoveredPixels(left = 114, right = 32)).toList())
    }

    private val window = Size(2000f, 1000f)

    /** The hole of the camera takes 100 at the left, a bar 60 at the right and 40 at the bottom. */
    private fun signs(map: Rect, covered: Int = 0, isRtl: Boolean = false, start: Int = 0) =
        signRoom(map, window, left = 100, right = 60, bottom = 40, covered, edge = 24, isRtl, start)

    @Test
    fun `the source of the map stays above the sheet and beside the phone's own bars`() {
        val whole = Rect(0f, 0f, 2000f, 1000f)
        assertEquals(SignRoom(start = 124, bottom = 64), signs(whole))
        assertEquals("above the sheet, which covers the bar", SignRoom(124, 524), signs(whole, covered = 500))
        assertEquals("beside the tabs", SignRoom(338, 64), signs(whole, start = 314))
        assertEquals("a sheet that is lower than the bar", SignRoom(124, 64), signs(whole, covered = 10))
        assertEquals(SignRoom(84, 64), signs(whole, isRtl = true))
    }

    @Test
    fun `beside the tabs the source of the map does not keep room for a bar twice`() {
        assertEquals(SignRoom(24, 24), signs(Rect(300f, 0f, 1200f, 960f)))
        assertEquals("partly under the bar", SignRoom(54, 24), signs(Rect(70f, 0f, 1200f, 900f)))
    }

    @Test
    fun `a square of half the size is one step closer`() {
        val far = MapSquare(32.0, 77.0, metersPerDp = 40.0, side = 88)
        assertEquals(far.zoom() + 1, far.copy(metersPerDp = 20.0).zoom(), 0.0001)
    }
}
