package com.trektalk.design.components

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

data class MapPoint(val latitude: Double, val longitude: Double)

/** Pixels that stay free on every side when the map shows a whole route. */
const val ROUTE_EDGE = 80

/** What lies over the map: something at the [top], and at the lower edge a strip as high as [covered]. */
data class MapRoom(val top: Dp = 0.dp, val covered: Dp = 0.dp)

/** So many points are enough while a route is being drawn. A long trek has thousands. */
private const val DRAWN_POINTS = 400

/** The beginning of a route, measured along the way, so that a rest does not slow the drawing down. */
internal class RoutePart(points: List<MapPoint>) {
    private val step = points.size / DRAWN_POINTS + 1
    private val route = points.filterIndexed { i, _ -> i % step == 0 || i == points.lastIndex }
    private val walked = DoubleArray(route.size).also {
        for (i in 1..route.lastIndex) it[i] = it[i - 1] + length(route[i - 1], route[i])
    }

    fun until(part: Float): List<MapPoint> {
        if (part <= 0f) return emptyList()
        val goal = (walked.lastOrNull() ?: return emptyList()) * part.coerceAtMost(1f)
        val next = walked.indexOfFirst { it > goal }
        if (next < 1) return route
        val from = route[next - 1]
        val to = route[next]
        val along = (goal - walked[next - 1]) / (walked[next] - walked[next - 1])
        return route.take(next) + MapPoint(
            from.latitude + (to.latitude - from.latitude) * along,
            from.longitude + (to.longitude - from.longitude) * along,
        )
    }

    /** Only to compare lengths, so degrees are enough. */
    private fun length(a: MapPoint, b: MapPoint): Double =
        hypot(a.latitude - b.latitude, (a.longitude - b.longitude) * cos(a.latitude * PI / 180))
}

enum class MapMarkerLook { Fresh, Fading, Grey, Sos }

/** Somebody on the map. Without a [bearing] the direction is not known. */
data class MapMarker(
    val id: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val bearing: Float?,
    val look: MapMarkerLook,
)

/** The address of the map style. Whoever provides it must first set up the map library. */
val LocalMapStyle: ProvidableCompositionLocal<String> = staticCompositionLocalOf {
    error("No map style is provided")
}
