package com.trektalk.shared.domain.trek

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class TrackStats(
    val distanceMeters: Double, val elevationGainMeters: Double, val elevationLossMeters: Double = 0.0,
)

/** Every point is saved, but points less exact than this do not count towards distance. */
private const val MAX_ACCURACY_METERS = 50f

/** A point worse than this is left out if a much better one is not older than [BETTER_MILLIS]. */
private const val POOR_METERS = 20f
private const val BETTER_MILLIS = 30_000L

/** Smaller movements are normal GPS wobble while standing still. */
private const val MIN_MOVE_METERS = 8.0

/** GPS height is much less exact than position, so it is averaged and small changes are ignored. */
private const val ALTITUDE_WINDOW = 5
private const val MIN_CLIMB_METERS = 8.0

/** 250 km/h. Whoever seems to move faster was put in a wrong place by GPS. */
private const val MAX_METERS_PER_SECOND = 70.0

/** So many points in a row that fit together are believed, even if they are far from the ones before. */
private const val CONVINCING_POINTS = 5

private const val RADIANS_PER_DEGREE = PI / 180

/**
 * Leaves out inexact points, and wrong ones that claim to be exact. While the phone was still, its place is held. What
 * was measured stays saved.
 */
fun usablePoints(points: List<TrackPoint>): List<TrackPoint> {
    val usable = mutableListOf<TrackPoint>()
    val doubtful = mutableListOf<TrackPoint>()
    for (point in points) {
        if ((point.accuracy ?: 0f) > MAX_ACCURACY_METERS) continue
        if (usable.isNotEmpty() && isMuchWorse(point, usable.last())) continue
        if (usable.isEmpty() || isReachable(usable.last(), point)) {
            usable += point
            doubtful.clear()
            continue
        }
        if (doubtful.isNotEmpty() && !isReachable(doubtful.last(), point)) doubtful.clear()
        doubtful += point
        if (doubtful.size == CONVINCING_POINTS) {
            // Nothing speaks for a single first point, so it is the wrong one.
            if (usable.size == 1) usable.clear()
            usable += doubtful
            doubtful.clear()
        }
    }
    val hold = Hold()
    return usable.map { hold.next(it, it.isAtRest) }
}

/** Near rocks and trees GPS is poor for a moment. If it stays poor, its points count, so that no way is missing. */
private fun isMuchWorse(point: TrackPoint, last: TrackPoint): Boolean {
    val accuracy = point.accuracy ?: return false
    val better = last.accuracy ?: return false
    return accuracy > POOR_METERS && accuracy >= 2 * better && point.time - last.time in 0..BETTER_MILLIS
}

/** Also true if the phone's clock was set back in between, because then the speed is not known. */
private fun isReachable(from: TrackPoint, to: TrackPoint): Boolean {
    val seconds = (to.time - from.time) / 1000.0
    val inexact = (from.accuracy ?: 0f) + (to.accuracy ?: 0f)
    return seconds < 0 || metersBetween(from, to) <= seconds * MAX_METERS_PER_SECOND + inexact
}

fun trackStats(points: List<TrackPoint>): TrackStats = statsOf(usablePoints(points))

/** The same, if the [usable] points are already known. */
internal fun statsOf(usable: List<TrackPoint>): TrackStats {
    val altitudes = usable.mapNotNull { it.altitude }
    // Going down is going up on the way back.
    return TrackStats(distance(usable), elevationGain(altitudes), elevationGain(altitudes.map { -it }))
}

private fun distance(points: List<TrackPoint>): Double = walkedAt(points).lastOrNull() ?: 0.0

/** How far somebody had walked at each of the [points], in metres. */
internal fun walkedAt(points: List<TrackPoint>): DoubleArray {
    val walked = DoubleArray(points.size)
    var total = 0.0
    var anchor = points.firstOrNull() ?: return walked
    var previous = anchor
    points.forEachIndexed { i, point ->
        // Nobody walked this jump.
        if (!isReachable(previous, point)) anchor = point
        // Nor this one: a more exact place was found while the phone was still.
        if (previous.isAtRest && point.isAtRest && isWobble(previous, point)) anchor = point
        previous = point
        val moved = metersBetween(anchor, point)
        if (moved >= maxOf(MIN_MOVE_METERS, (point.accuracy ?: 0f).toDouble())) {
            total += moved
            anchor = point
        }
        walked[i] = total
    }
    return walked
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
    val lat1 = latitude1 * RADIANS_PER_DEGREE
    val lat2 = latitude2 * RADIANS_PER_DEGREE
    val sinLat = sin((lat2 - lat1) / 2)
    val sinLon = sin((longitude2 - longitude1) * RADIANS_PER_DEGREE / 2)
    val h = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
    return 2 * 6_371_000.0 * asin(min(1.0, sqrt(h)))
}
