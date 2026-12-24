package com.trektalk.sos.view.util

import androidx.annotation.StringRes
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.sos.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Nearer than this, GPS alone moves a position around, and a direction would be a guess. */
private const val LEAST_METERS = 25.0

/**
 * Where [to] lies as seen from [from], in degrees from true north, clockwise. Null if they are so close that nobody can
 * tell. [accuracy] is how many meters the own position may be wrong, if the phone knows.
 */
internal fun bearing(from: Place, to: Place, accuracy: Float? = null): Double? {
    val meters = metersBetween(from.latitude, from.longitude, to.latitude, to.longitude)
    val safeAccuracy = accuracy?.takeIf { it.isFinite() }?.toDouble() ?: 0.0
    if (!meters.isFinite() || meters <= maxOf(LEAST_METERS, safeAccuracy)) return null
    val start = Math.toRadians(from.latitude)
    val end = Math.toRadians(to.latitude)
    // Going through sine and cosine, both sides of the 180th meridian are neighbours.
    val turn = Math.toRadians(to.longitude - from.longitude)
    val east = sin(turn) * cos(end)
    val north = cos(start) * sin(end) - sin(start) * cos(end) * cos(turn)
    return (Math.toDegrees(atan2(east, north)) + 360) % 360
}

private val Directions = listOf(
    R.string.north_of_you, R.string.north_east_of_you, R.string.east_of_you, R.string.south_east_of_you,
    R.string.south_of_you, R.string.south_west_of_you, R.string.west_of_you, R.string.north_west_of_you,
)

/** The nearest of eight directions, in words. */
@StringRes
internal fun directionText(bearing: Double): Int {
    if (!bearing.isFinite()) return Directions[0]
    val normalized = ((bearing % 360.0) + 360.0) % 360.0
    return Directions[(normalized / 45).roundToInt() % Directions.size]
}
