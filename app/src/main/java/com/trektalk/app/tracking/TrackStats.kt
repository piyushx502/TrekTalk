package com.trektalk.app.tracking

import com.trektalk.app.data.TrackPoint
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class TrackStats(val distanceMeters: Double, val elevationGainMeters: Double)

/** Every point is saved, but points less exact than this do not count towards distance. */
private const val MAX_ACCURACY_METERS = 50f

/** Smaller movements are normal GPS wobble while standing still. */
private const val MIN_MOVE_METERS = 8.0

/** GPS height is much less exact than position, so it is averaged and small changes are ignored. */
private const val ALTITUDE_WINDOW = 5
private const val MIN_CLIMB_METERS = 8.0

fun usablePoints(points: List<TrackPoint>): List<TrackPoint> =
    points.filter { (it.accuracy ?: 0f) <= MAX_ACCURACY_METERS }

fun trackStats(points: List<TrackPoint>): TrackStats {
    val usable = usablePoints(points)
    return TrackStats(distance(usable), elevationGain(usable.mapNotNull { it.altitude }))
}

private fun distance(points: List<TrackPoint>): Double {
    var total = 0.0
    var anchor = points.firstOrNull() ?: return 0.0
    for (point in points) {
        val moved = metersBetween(anchor, point)
        if (moved >= maxOf(MIN_MOVE_METERS, (point.accuracy ?: 0f).toDouble())) {
            total += moved
            anchor = point
        }
    }
    return total
}

private fun elevationGain(altitudes: List<Double>): Double {
    if (altitudes.size < ALTITUDE_WINDOW) return 0.0
    val smoothed = altitudes.windowed(ALTITUDE_WINDOW) { it.average() }
    var gain = 0.0
    var reference = smoothed.first()
    for (altitude in smoothed) {
        val change = altitude - reference
        if (abs(change) >= MIN_CLIMB_METERS) {
            if (change > 0) gain += change
            reference = altitude
        }
    }
    return gain
}

private fun metersBetween(a: TrackPoint, b: TrackPoint) =
    metersBetween(a.latitude, a.longitude, b.latitude, b.longitude)

fun metersBetween(latitude1: Double, longitude1: Double, latitude2: Double, longitude2: Double): Double {
    val lat1 = Math.toRadians(latitude1)
    val lat2 = Math.toRadians(latitude2)
    val sinLat = sin((lat2 - lat1) / 2)
    val sinLon = sin(Math.toRadians(longitude2 - longitude1) / 2)
    val h = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
    return 2 * 6_371_000.0 * asin(min(1.0, sqrt(h)))
}
