package com.trektalk.shared.domain.trek

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/** A place in a small drawing of a route. The middle is 0, and the longer side reaches from -0.5 to 0.5. */
data class ShapePoint(val x: Float, val y: Float)

/** What a list shows of a trek. Without a single height, [elevationGainMeters] is not known. */
data class TrekSummary(
    val distanceMeters: Double,
    val elevationGainMeters: Double?,
    val route: List<ShapePoint>,
    val area: RouteArea? = null,
    /** As on the page of the trek: the top of its climb, not a single measured height. */
    val highestMeters: Double? = null,
)

/** Where the small drawing of a route lies on the map: its middle, and how many metres its longer side stands for. */
data class RouteArea(val latitude: Double, val longitude: Double, val meters: Double)

/** A trek in the list. Its [summary] is null until it is worked out. */
data class FinishedTrek(val trek: Trek, val summary: TrekSummary? = null)

fun trekSummary(points: List<TrackPoint>): TrekSummary {
    val usable = usablePoints(points)
    return summaryOf(usable, trackStats(points))
}

/** The same, if the points worth showing are already known. */
fun TrekView.summary(): TrekSummary = summaryOf(points, stats)

private fun summaryOf(usable: List<TrackPoint>, stats: TrackStats) = TrekSummary(
    stats.distanceMeters,
    stats.elevationGainMeters.takeIf { _ -> usable.any { it.altitude != null } },
    routeShape(usable),
    routeArea(usable),
    climb(usable).maxOfOrNull { it.altitude },
)

private const val METERS_PER_DEGREE = 111_195.0

/** Somebody who stood still must not get a drawing of the errors of GPS. */
private const val LEAST_SHAPE_METERS = 60.0

/** Closer points cannot be told apart in a small drawing. */
private const val LEAST_STEP = 0.012

fun routeArea(points: List<TrackPoint>): RouteArea? {
    if (points.isEmpty()) return null
    val south = points.minOf { it.latitude }
    val north = points.maxOf { it.latitude }
    val west = points.minOf { it.longitude }
    val east = points.maxOf { it.longitude }
    val perLongitude = METERS_PER_DEGREE * cos((south + north) / 2 * PI / 180)
    val meters = maxOf((north - south) * METERS_PER_DEGREE, (east - west) * perLongitude, LEAST_SHAPE_METERS)
    return RouteArea((south + north) / 2, (west + east) / 2, meters)
}

/** The route as it looks from above, with north at the top. */
fun routeShape(points: List<TrackPoint>): List<ShapePoint> {
    val area = routeArea(points) ?: return emptyList()
    val perLongitude = METERS_PER_DEGREE * cos(area.latitude * PI / 180)
    fun place(point: TrackPoint) = ShapePoint(
        ((point.longitude - area.longitude) * perLongitude / area.meters).toFloat(),
        ((area.latitude - point.latitude) * METERS_PER_DEGREE / area.meters).toFloat(),
    )
    val kept = mutableListOf(place(points.first()))
    for (point in points) {
        val next = place(point)
        if (hypot(next.x - kept.last().x, next.y - kept.last().y) >= LEAST_STEP) kept += next
    }
    return kept
}
