package com.trektalk.history

import com.trektalk.history.view.components.SheetStop
import com.trektalk.history.view.components.SheetStops
import com.trektalk.history.view.components.Tile
import com.trektalk.history.view.components.barLength
import com.trektalk.history.view.components.rows
import com.trektalk.shared.domain.trek.Kilometer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetTest {
    private val stops = SheetStops(high = 80f, middle = 400f, low = 700f)

    @Test
    fun `a place between the stops can be found from its height and back`() {
        for (top in listOf(80f, 200f, 400f, 555f, 700f)) assertEquals(top, stops.top(stops.position(top)), 0.01f)
        assertEquals(1f, stops.position(400f))
    }

    @Test
    fun `the sheet rests at the nearest stop, or at the one it is thrown to`() {
        assertEquals(SheetStop.Middle, stops.rest(500f, velocity = 0f))
        assertEquals(SheetStop.Low, stops.rest(500f, velocity = 1_500f))
        assertEquals(SheetStop.High, stops.rest(380f, velocity = -2_000f))
        assertEquals(SheetStop.Low, stops.rest(690f, velocity = 9_000f))
    }

    @Test
    fun `on a page without room all stops may be the same`() {
        val none = SheetStops(50f, 50f, 50f)
        assertEquals(50f, none.top(none.position(50f)))
        assertEquals(50f, none.top(0.3f))
        assertEquals(50f, none.top(1.7f))
    }

    @Test
    fun `a faster kilometre has a longer bar`() {
        fun bar(minutes: Long) = barLength(Kilometer(1, 0.0, 1000.0, minutes * 60_000, null), 20 * 60_000.0)
        assertEquals(1f, bar(20))
        assertTrue(bar(25) < bar(20) && bar(60) < bar(25) && bar(600) > 0.4f)
        // The last piece may be faster than the fastest whole kilometre.
        assertEquals(1f, bar(10))
        assertEquals(1f, bar(0))
        val invalid = listOf(Double.NaN, Double.POSITIVE_INFINITY, -1000.0)
        for (pace in invalid) {
            assertEquals(0.42f, barLength(Kilometer(1, 0.0, 1000.0, 0, null), pace))
        }
        assertEquals(0.42f, barLength(Kilometer(1, 0.0, 1000.0, -60_000, null), 20 * 60_000.0))
        assertEquals(0.42f, bar(20).let { barLength(Kilometer(1, 0.0, 1000.0, 60_000, null), 0.0) })
    }

    @Test
    fun `with larger text fewer tiles stand beside each other`() {
        val tiles = List(5) { Tile(0, 0, "$it") }
        assertEquals(listOf(2, 3), tiles.rows(1f, isNarrow = false).map { it.size })
        assertEquals(listOf(2, 2, 1), tiles.rows(1f, isNarrow = true).map { it.size })
        assertEquals(listOf(2, 2, 1), tiles.rows(1.3f, isNarrow = false).map { it.size })
        assertEquals(List(5) { 1 }, tiles.rows(2f, isNarrow = false).map { it.size })
    }
}
