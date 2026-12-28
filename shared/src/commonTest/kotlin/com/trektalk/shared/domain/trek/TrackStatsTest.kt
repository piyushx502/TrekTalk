package com.trektalk.shared.domain.trek

import kotlin.test.Test
import kotlin.test.assertEquals

class TrackStatsTest {
    // One degree of latitude is about 111,195 m, so 0.0001 degrees is about 11 m.
    private var clock = 0L

    private fun point(latitude: Double, accuracy: Float = 5f, altitude: Double? = null) = TrackPoint(
        trekId = 1, time = 12_000 * clock++, latitude = latitude, longitude = 77.0,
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

    /** One point every 12 seconds, each 11 m further. */
    private fun walk(from: Int, to: Int) = (from..to).map {
        point(30.0 + it * 0.0001).copy(time = it * 12_000L)
    }

    @Test
    fun `a wrong point that claims to be exact is ignored`() {
        val wrong = point(39.2).copy(time = 50 * 12_000L + 5_000)
        val points = walk(0, 50) + wrong + walk(51, 100)
        assertEquals(1112.0, trackStats(points).distanceMeters, 1.0)
        assertEquals(points - wrong, usablePoints(points))
    }

    @Test
    fun `a poor point between good ones is left out`() {
        val poor = point(30.0054, accuracy = 40f).copy(time = 50 * 12_000L + 5_000)
        val points = walk(0, 50) + poor + walk(51, 100)
        assertEquals(points - poor, usablePoints(points))
        assertEquals(1112.0, trackStats(points).distanceMeters, 1.0)
    }

    @Test
    fun `where GPS stays poor, the way still counts`() {
        val points = walk(0, 10) + walk(11, 100).map { it.copy(accuracy = 40f) }
        assertEquals(points.take(11) + points.drop(13), usablePoints(points))
        assertEquals(1112.0, trackStats(points).distanceMeters, 45.0)
    }

    @Test
    fun `a wrong start does not spoil the trek`() {
        val points = listOf(point(39.2).copy(time = 0)) + walk(1, 100)
        assertEquals(1101.0, trackStats(points).distanceMeters, 1.0)
        assertEquals(points.drop(1), usablePoints(points))
    }

    @Test
    fun `several wrong points in different places are ignored`() {
        val wrong = listOf(39.2, 10.0, 39.2, 10.0, 39.2, 10.0).mapIndexed { i, latitude ->
            point(latitude).copy(time = 600_000L + i * 1_000)
        }
        assertEquals(1112.0, trackStats(walk(0, 50) + wrong + walk(51, 100)).distanceMeters, 1.0)
    }

    @Test
    fun `way covered without GPS still counts`() {
        // Half an hour without a point, and then 2.2 km further on.
        val later = (0..10).map {
            point(30.03 + it * 0.0001).copy(time = 50 * 12_000L + 1_800_000 + it * 12_000L)
        }
        assertEquals(3336.0 + 111.0, trackStats(walk(0, 50) + later).distanceMeters, 2.0)
    }

    @Test
    fun `only climbing counts as elevation gain`() {
        val up = (0..100).map { point(30.0, altitude = 1000.0 + it) }
        val down = (100 downTo 0).map { point(30.0, altitude = 1000.0 + it) }
        assertEquals(100.0, trackStats(up + down).elevationGainMeters, 10.0)
    }

    @Test
    fun `going down is counted like going up`() {
        val points = (0..100).map { point(30.0, altitude = 1000.0 + if (it < 60) it else 120 - it) }
        val stats = trackStats(points)
        assertEquals(60.0, stats.elevationGainMeters, 10.0)
        assertEquals(40.0, stats.elevationLossMeters, 10.0)
    }

    @Test
    fun `height wobble on flat ground adds no elevation gain`() {
        val points = (0..500).map { point(30.0, altitude = 1000.0 + if (it % 2 == 0) 6 else -6) }
        assertEquals(0.0, trackStats(points).elevationGainMeters, 0.0)
    }
}
