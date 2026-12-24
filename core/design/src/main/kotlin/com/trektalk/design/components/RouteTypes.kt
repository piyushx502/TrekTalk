package com.trektalk.design.components

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.tan

/** A part of a route with its own colour. Places on a route are parts of its length, from 0 to 1. */
data class RoutePiece(val from: Float, val to: Float, val color: Color)

/** The highest place of a route, with what its sign says. */
data class RouteTop(val at: Float, val text: String)

/**
 * A finished route. [walked] says how far each of the [points] is from the start, in any unit. Without it, the length
 * is measured on the map. The [pieces] cover all of it.
 */
class RouteOnMap(
    val points: List<MapPoint>, val pieces: List<RoutePiece>, walked: List<Double>? = null, val top: RouteTop? = null,
) {
    /** The same line for everything, so that nothing shifts when a part of it changes. */
    internal val light = RoutePart(points, walked)
}

/**
 * How the map shows a route at a moment. [drawn] is how much of it is there already. A [mark] stands on it, and with
 * [isFollowed] the map comes close and moves along. With a [part], the map shows only that one. Of the map, the upper
 * [top] and the lower [covered] pixels are not free. The [sheet] may cover even more for a while.
 */
data class RouteLook(
    val drawn: Float = 1f, val mark: Float? = null, val isFollowed: Boolean = false,
    val part: ClosedFloatingPointRange<Float>? = null, val top: Float = 0f, val covered: Float = 0f,
    val sheet: Float = covered,
)

/** So many points are enough while a route is moving. A long trek has thousands. */
private const val LIGHT_POINTS = 1_000

/** A route measured along the way, so that a rest does not slow the drawing down. */
internal class RoutePart(points: List<MapPoint>, walked: List<Double>? = null, most: Int = LIGHT_POINTS) {
    private val kept = points.outline(most)
    private val route = kept.map { points[it] }
    private val way = DoubleArray(route.size).also { way ->
        val validWalked = walked?.takeIf { it.size == points.size }
        for (i in 1..route.lastIndex) {
            way[i] = validWalked?.get(kept[i]) ?: (way[i - 1] + length(route[i - 1], route[i]))
        }
    }

    /** Everything between two places. Somebody who never moved has only one place. */
    fun between(from: Float, to: Float): List<MapPoint> {
        if (route.isEmpty() || to <= from) return emptyList()
        if (way.last() <= 0 || (from <= 0f && to >= 1f)) return route
        val begin = way.last() * from
        val end = way.last() * to
        // Those with exactly the same distance as the end are not needed.
        var last = after(end)
        while (last > 0 && way[last - 1] >= end) last--
        val first = after(begin)
        return listOf(at(from)) + route.subList(minOf(first, last), last) + at(to)
    }

    fun at(part: Float): MapPoint {
        if (route.isEmpty()) return MapPoint(0.0, 0.0)
        val goal = way.last() * part.coerceIn(0f, 1f)
        val next = after(goal)
        if (next !in 1..way.lastIndex) return if (part <= 0f) route.first() else route.last()
        val from = route[next - 1]
        val to = route[next]
        val span = way[next] - way[next - 1]
        val along = if (span > 0.0) (goal - way[next - 1]) / span else 0.0
        return MapPoint(
            from.latitude + (to.latitude - from.latitude) * along,
            from.longitude + (to.longitude - from.longitude) * along,
        )
    }

    /** The first point that is further than this. */
    private fun after(goal: Double): Int {
        var low = 0
        var high = way.size
        while (low < high) {
            val middle = (low + high) / 2
            if (way[middle] > goal) high = middle else low = middle + 1
        }
        return low
    }

    /** Only to compare lengths, so degrees are enough. */
    private fun length(a: MapPoint, b: MapPoint): Double =
        hypot(a.latitude - b.latitude, (a.longitude - b.longitude) * cos(a.latitude * PI / 180))
}

/** So many degrees are about one and a half metres. */
private const val LEAST_BEND = 0.0000135

/**
 * The points that are needed to draw the same line, but not more than [most]. A route with fewer points keeps them all.
 * A point goes if the line passes so close to it that nobody could see the difference.
 */
private fun List<MapPoint>.outline(most: Int): List<Int> {
    if (size <= 2 || most < 2) return indices.toList()
    var kept = indices.toList()
    var bend = LEAST_BEND
    while (kept.size > most) {
        kept = bends(bend)
        bend *= 2
    }
    return kept
}

private fun List<MapPoint>.bends(least: Double): List<Int> {
    if (isEmpty()) return emptyList()
    val isKept = BooleanArray(size)
    isKept[0] = true
    isKept[lastIndex] = true
    val open = ArrayDeque(listOf(0 to lastIndex))
    while (open.isNotEmpty()) {
        val (from, to) = open.removeLast()
        var far = -1
        var most = least
        for (i in from + 1 until to) {
            val away = this[i].away(this[from], this[to])
            if (away > most) {
                far = i
                most = away
            }
        }
        if (far < 0) continue
        isKept[far] = true
        open += from to far
        open += far to to
    }
    return indices.filter { isKept[it] }
}

/** How far it is from here to the line between two places, in degrees of latitude. */
private fun MapPoint.away(from: MapPoint, to: MapPoint): Double {
    val flat = cos(from.latitude * PI / 180)
    val x = (longitude - from.longitude) * flat
    val y = latitude - from.latitude
    val wide = (to.longitude - from.longitude) * flat
    val high = to.latitude - from.latitude
    val length = wide * wide + high * high
    val along = if (length > 0) ((x * wide + y * high) / length).coerceIn(0.0, 1.0) else 0.0
    return hypot(x - wide * along, y - high * along)
}

/** Closer than this, a short route fills the map and no streets are visible around it. */
private const val MAX_FIT_ZOOM = 17.0
private const val ONE_PLACE_ZOOM = 15.0

/** The map comes so much closer to follow a place. One step doubles its size. */
private const val CLOSER = 1.25

/** The whole earth is so many dp wide on a map without zoom. */
private const val EARTH_DP = 512.0

/**
 * What the map shows: the place [x], [y] in the middle of what is free, on an earth that is 1 wide and 1 high, and how
 * close it is. All of this is plain numbers, so it can be tested without a map.
 */
internal data class MapSight(val x: Double, val y: Double, val zoom: Double) {
    /** Always the same part of the way that is left. So it begins at once, slows down, and never goes past the end. */
    fun towards(goal: MapSight, millis: Double, calm: Double): MapSight {
        val part = shareOfWay(millis, calm)
        return MapSight(x + (goal.x - x) * part, y + (goal.y - y) * part, zoom + (goal.zoom - zoom) * part)
    }

    /** Nobody could see the difference. */
    fun isAt(goal: MapSight, density: Float): Boolean {
        val pixels = earth(zoom, density)
        return abs(goal.x - x) * pixels < 0.5 && abs(goal.y - y) * pixels < 0.5 && abs(goal.zoom - zoom) < 0.002
    }
}

/** How many pixels wide the earth is. */
internal fun earth(zoom: Double, density: Float): Double = EARTH_DP * density * 2.0.pow(zoom)

internal fun MapPoint.sight(zoom: Double): MapSight {
    val lat = latitude.coerceIn(-85.05112878, 85.05112878)
    return MapSight((longitude + 180) / 360, 0.5 - ln(tan(PI / 4 + lat * PI / 360)) / (2 * PI), zoom)
}

/** Works out what the map should show of a [route] on [width] times [height] pixels. */
internal class RouteAim(
    private val route: RouteOnMap, private val width: Int, private val height: Int, private val density: Float,
) {
    fun sight(look: RouteLook): MapSight {
        val place = look.mark?.takeIf { look.isFollowed }
        val part = look.part
        return when {
            place != null -> {
                val far = fit(whole, look).zoom
                route.light.at(place).sight(maxOf(far, minOf(far + CLOSER, MAX_FIT_ZOOM)))
            }
            part != null -> fit(bounds(part), look)
            else -> fit(whole, look)
        }
    }

    private class Bounds(points: List<MapPoint>) {
        private val places = if (points.isEmpty()) {
            listOf(MapPoint(0.0, 0.0).sight(0.0))
        } else {
            points.map { it.sight(0.0) }
        }
        val left = places.minOf { it.x }
        val right = places.maxOf { it.x }
        val top = places.minOf { it.y }
        val bottom = places.maxOf { it.y }
    }

    // A long trek has thousands of points, and the map asks in every frame.
    private val whole = Bounds(route.points)
    private var last: Pair<ClosedFloatingPointRange<Float>, Bounds>? = null

    private fun bounds(part: ClosedFloatingPointRange<Float>): Bounds {
        last?.let { (asked, answer) -> if (asked == part) return answer }
        val slice = route.light.between(part.start, part.endInclusive)
        val result = if (slice.isEmpty()) whole else Bounds(slice)
        return result.also { last = part to it }
    }

    /** [ROUTE_EDGE] stays free around the points. */
    private fun fit(bounds: Bounds, look: RouteLook): MapSight = with(bounds) {
        val safeDensity = density.coerceAtLeast(0.1f)
        fun zoom(free: Float, size: Double) =
            if (size > 0) log2(free.coerceAtLeast(1f) / (size * EARTH_DP * safeDensity)) else Double.MAX_VALUE
        val closest = minOf(
            zoom(width - 2f * ROUTE_EDGE, right - left),
            zoom(height - 2f * ROUTE_EDGE - look.top - look.covered, bottom - top),
        )
        val zoom = if (closest == Double.MAX_VALUE) ONE_PLACE_ZOOM else closest.coerceIn(0.0, MAX_FIT_ZOOM)
        return MapSight((left + right) / 2, (top + bottom) / 2, zoom)
    }
}
