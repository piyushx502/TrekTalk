package com.trektalk.shared.domain.trek

/** A place on the way: how far from the start, how high, and where. */
data class ClimbPoint(val meters: Double, val altitude: Double, val latitude: Double, val longitude: Double)

/** A phone is not wide enough to show more. */
private const val MAX_CLIMB_POINTS = 240

/** Fewer heights than this make no line that means something. */
private const val MIN_CLIMB_POINTS = 8

/** GPS height jumps by several metres, so each height is the average of so many points before and after it. */
private const val NEIGHBOURS = 4

/**
 * The climb of a trek from its start to its end, or nothing if there are too few heights. It is made to be looked at.
 * The distances are those of [trackStats], but the height gained is not the sum of what this line goes up.
 */
fun climb(points: List<TrackPoint>): List<ClimbPoint> {
    val usable = usablePoints(points)
    val walked = walkedAt(usable)
    val known = usable.indices.filter { usable[it].altitude != null }
    if (known.size < MIN_CLIMB_POINTS || walked.last() <= 0.0) return emptyList()

    // Sums from the start, so that an average costs the same however many points there are.
    val sums = DoubleArray(known.size + 1)
    known.forEachIndexed { i, index -> sums[i + 1] = sums[i] + (usable[index].altitude ?: 0.0) }

    val kept = mutableListOf<ClimbPoint>()
    val step = walked.last() / MAX_CLIMB_POINTS
    known.forEachIndexed { i, index ->
        // Evenly along the way, so that a long rest does not use up the points.
        val isFarEnough = kept.isEmpty() || walked[index] - kept.last().meters >= step
        if (!isFarEnough && i != known.lastIndex) return@forEachIndexed
        // The end takes the place of the one just before it. Two heights at one place would look like a wall.
        if (!isFarEnough && kept.size > 1) kept.removeAt(kept.lastIndex)
        val from = maxOf(0, i - NEIGHBOURS)
        val to = minOf(known.size, i + NEIGHBOURS + 1)
        val place = usable[index]
        kept += ClimbPoint(walked[index], (sums[to] - sums[from]) / (to - from), place.latitude, place.longitude)
    }
    return kept
}
