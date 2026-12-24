package com.trektalk.sos

import com.trektalk.shared.domain.maps.Place
import com.trektalk.sos.view.util.bearing
import com.trektalk.sos.view.util.directionText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DirectionTest {
    private val camp = Place(30.0, 79.0)

    private fun degrees(from: Place, to: Place) = checkNotNull(bearing(from, to))

    @Test
    fun `the four main directions`() {
        assertEquals(0.0, degrees(camp, Place(30.1, 79.0)), 0.1)
        assertEquals(90.0, degrees(camp, Place(30.0, 79.1)), 0.1)
        assertEquals(180.0, degrees(camp, Place(29.9, 79.0)), 0.1)
        assertEquals(270.0, degrees(camp, Place(30.0, 78.9)), 0.1)
    }

    @Test
    fun `both sides of the 180th meridian are neighbours`() {
        assertEquals(90.0, degrees(Place(0.0, 179.99), Place(0.0, -179.99)), 0.1)
        assertEquals(270.0, degrees(Place(0.0, -179.99), Place(0.0, 179.99)), 0.1)
    }

    @Test
    fun `the southern half of the earth`() {
        assertEquals(0.0, degrees(Place(-44.0, 170.0), Place(-43.9, 170.0)), 0.1)
        assertEquals(180.0, degrees(Place(0.05, 20.0), Place(-0.05, 20.0)), 0.1)
    }

    @Test
    fun `there is no direction to the same place`() {
        assertNull(bearing(camp, camp))
        assertNull("11 m", bearing(camp, Place(30.0001, 79.0)))
    }

    @Test
    fun `there is no direction to somebody nearer than the position may be wrong`() {
        val near = Place(30.001, 79.0) // 111 m
        assertNotNull(bearing(camp, near, accuracy = 8f))
        assertNull(bearing(camp, near, accuracy = 150f))
    }

    @Test
    fun `the words change half way between two directions`() {
        assertEquals(R.string.north_of_you, directionText(0.0))
        assertEquals(R.string.north_of_you, directionText(22.0))
        assertEquals(R.string.north_east_of_you, directionText(23.0))
        assertEquals(R.string.east_of_you, directionText(90.0))
        assertEquals(R.string.south_east_of_you, directionText(135.0))
        assertEquals(R.string.south_of_you, directionText(180.0))
        assertEquals(R.string.south_west_of_you, directionText(225.0))
        assertEquals(R.string.west_of_you, directionText(270.0))
        assertEquals(R.string.north_west_of_you, directionText(337.0))
        assertEquals("the ring closes at north", R.string.north_of_you, directionText(338.0))
        assertEquals(R.string.north_of_you, directionText(359.9))
        assertEquals(R.string.west_of_you, directionText(-90.0))
        assertEquals(R.string.north_of_you, directionText(-360.0))
        assertEquals(R.string.north_of_you, directionText(Double.NaN))
    }

    @Test
    fun `non-finite accuracy does not hide a clear direction`() {
        assertNotNull(bearing(camp, Place(30.01, 79.0), accuracy = Float.NaN))
    }
}
