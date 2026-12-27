package com.trektalk.shared.domain.trek

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StillnessTest {
    private val stillness = Stillness()
    private var now = 0L

    private fun feel(seconds: Int, force: (Int) -> Float) = repeat(seconds * 5) {
        now += 200
        stillness.add(force(it), now)
    }

    @Test
    fun `without a sensor nothing is still`() = assertFalse(stillness.isStill(1_000_000))

    @Test
    fun `sitting counts as still after five seconds`() {
        feel(4) { 9.8f + it % 2 * 0.3f }
        assertFalse(stillness.isStill(now))
        feel(2) { 9.8f + it % 2 * 0.3f }
        assertTrue(stillness.isStill(now))
    }

    @Test
    fun `one step ends it at once`() {
        feel(20) { 9.8f }
        feel(1) { if (it == 0) 11.5f else 9.8f }
        assertFalse(stillness.isStill(now))
    }

    @Test
    fun `a slow climb with a step every four seconds is never still`() {
        repeat(20) {
            feel(4) { if (it == 0) 11.3f else 9.8f }
            assertFalse(stillness.isStill(now))
        }
    }

    @Test
    fun `a sensor that falls silent says nothing`() {
        feel(20) { 9.8f }
        assertFalse(stillness.isStill(now + 2_001))
        now += 5_000
        feel(1) { 9.8f }
        assertFalse(stillness.isStill(now))
    }

    // 0.0001 degrees of latitude are about 11 m.
    private fun point(i: Int, latitude: Double, accuracy: Float = 5f, speed: Float? = AT_REST) = TrackPoint(
        trekId = 1, time = i * 12_000L, latitude = latitude, longitude = 77.0,
        accuracy = accuracy, altitude = null, speed = speed, bearing = null,
    )

    @Test
    fun `wobble while still is not shown and adds no distance`() {
        val points = List(100) { point(it, 30.0 + it % 3 * 0.0001) }
        assertEquals(setOf(30.0), usablePoints(points).map { it.latitude }.toSet())
        assertEquals(0.0, trackStats(points).distanceMeters)
        assertEquals(usablePoints(points), usablePoints(usablePoints(points)))
    }

    @Test
    fun `the same wobble without the sensor stays as it was`() {
        val points = List(10) { point(it, 30.0 + it % 3 * 0.0001, speed = 0f) }
        assertEquals(points, usablePoints(points))
    }

    @Test
    fun `a far place is believed and a more exact one adds no distance`() {
        val far = listOf(point(0, 30.0), point(1, 30.001))
        assertEquals(far, usablePoints(far))
        assertEquals(111.0, trackStats(far).distanceMeters, 1.0)

        val better = listOf(point(0, 30.0, accuracy = 40f), point(1, 30.0002), point(2, 30.0003))
        assertEquals(listOf(30.0, 30.0002, 30.0002), usablePoints(better).map { it.latitude })
        assertEquals(0.0, trackStats(better).distanceMeters)
    }

    @Test
    fun `walking on counts from the held place`() {
        val points = List(10) { point(it, 30.0 + it % 2 * 0.0001) } +
            List(10) { point(10 + it, 30.0001 + it * 0.0001, speed = 1f) }
        assertEquals(points.drop(10), usablePoints(points).drop(10))
        assertEquals(111.0, trackStats(points).distanceMeters, 1.0)
    }
}
