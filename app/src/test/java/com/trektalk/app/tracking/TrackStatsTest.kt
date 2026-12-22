package com.trektalk.app.tracking

import com.trektalk.app.data.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackStatsTest {
    // One degree of latitude is about 111,195 m, so 0.0001 degrees is about 11 m.
    private fun point(latitude: Double, accuracy: Float = 5f, altitude: Double? = null) = TrackPoint(
        trekId = 1, time = 0, latitude = latitude, longitude = 77.0,
        accuracy = accuracy, altitude = altitude, speed = null, bearing = null,
    )

    @Test
    fun `no points gives zero`() {
        assertEquals(TrackStats(0.0, 0.0), trackStats(emptyList()))
    }

    @Test
    fun `walking in a straight line adds up`() {
        val points = (0..100).map { point(30.0 + it * 0.0001) }
        assertEquals(1112.0, trackStats(points).distanceMeters, 1.0)
    }

    @Test
    fun `slow walking with points close together still adds up`() {
        val points = (0..1000).map { point(30.0 + it * 0.00001) }
        assertEquals(1112.0, trackStats(points).distanceMeters, 10.0)
    }

    @Test
    fun `standing still adds no distance`() {
        val points = (0..500).map { point(30.0 + (it % 3) * 0.00002) }
        assertEquals(0.0, trackStats(points).distanceMeters, 0.0)
    }

    @Test
    fun `an inexact jump is ignored`() {
        val points = listOf(point(30.0), point(30.01, accuracy = 400f), point(30.0))
        assertEquals(0.0, trackStats(points).distanceMeters, 0.0)
    }

    @Test
    fun `only climbing counts as elevation gain`() {
        val up = (0..100).map { point(30.0, altitude = 1000.0 + it) }
        val down = (100 downTo 0).map { point(30.0, altitude = 1000.0 + it) }
        assertEquals(100.0, trackStats(up + down).elevationGainMeters, 10.0)
    }

    @Test
    fun `height wobble on flat ground adds no elevation gain`() {
        val points = (0..500).map { point(30.0, altitude = 1000.0 + if (it % 2 == 0) 6 else -6) }
        assertEquals(0.0, trackStats(points).elevationGainMeters, 0.0)
    }

    @Test
    fun `pace and time are readable`() {
        assertEquals("1:01:05", formatDuration(3_665_000))
        assertEquals("12:30 /km", formatPace(1000.0, 750_000))
        assertEquals("–", formatPace(10.0, 60_000))
    }
}
