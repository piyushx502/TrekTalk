package com.trektalk.shared.domain.trek

/** So many heights are enough for a drawing, and the way between them is still smooth. */
private const val MOUNTAIN_POINTS = 48

/** A flat walk must not look like a mountain. Only from this difference in height is the drawing used in full. */
private const val FULL_RANGE_METERS = 500.0

/**
 * The heights of a trek as a skyline, evenly along the way: 0 is its lowest place, and 1 the top of a high mountain.
 * Empty if the [climb] is, because nothing is made up.
 */
fun mountain(climb: List<ClimbPoint>): List<Float> {
    val way = climb.lastOrNull()?.meters ?: 0.0
    if (climb.size < 2 || way <= 0.0) return emptyList()
    val lowest = climb.minOf { it.altitude }
    val top = climb.maxBy { it.altitude }
    val range = maxOf(top.altitude - lowest, FULL_RANGE_METERS)
    val step = way / (MOUNTAIN_POINTS - 1)
    // The top can lie between two places that are drawn. It must not get lost.
    val atTop = (top.meters / step + 0.5).toInt().coerceIn(0, MOUNTAIN_POINTS - 1)
    var next = 1
    return List(MOUNTAIN_POINTS) { i ->
        val meters = step * i
        while (next < climb.lastIndex && climb[next].meters < meters) next++
        val from = climb[next - 1]
        val to = climb[next]
        val length = to.meters - from.meters
        val part = if (length > 0) ((meters - from.meters) / length).coerceIn(0.0, 1.0) else 1.0
        val altitude = if (i == atTop) top.altitude else from.altitude + (to.altitude - from.altitude) * part
        ((altitude - lowest) / range).toFloat()
    }
}
