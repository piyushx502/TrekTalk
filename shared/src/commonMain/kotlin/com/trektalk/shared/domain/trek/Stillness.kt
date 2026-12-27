package com.trektalk.shared.domain.trek

import kotlin.math.abs

/** So long without a movement, and the phone counts as still. Every step of a slow climb is one. */
private const val STILL_MILLIS = 5_000L

/** Without news from the sensor for this long, nothing is known. */
private const val SILENT_MILLIS = 2_000L

/** In m/s². A phone in the hand of somebody who sits stays below, and a step is above. */
private const val MOVEMENT = 0.8f

/** How fast the usual force follows, because sensors are not exact. */
private const val FOLLOW = 0.1f

/** Tells from the force on the phone whether it is still. When in doubt, it is not. */
class Stillness {
    private var usual = 0f
    private var heardAt: Long? = null
    private var stillSince = 0L

    /** [force] in m/s² whatever its direction, with gravity. */
    fun add(force: Float, nowMillis: Long) {
        val last = heardAt
        if (last == null || nowMillis - last > SILENT_MILLIS) {
            usual = force
            stillSince = nowMillis
        } else if (abs(force - usual) > MOVEMENT) {
            stillSince = nowMillis
        }
        usual += (force - usual) * FOLLOW
        heardAt = nowMillis
    }

    fun isStill(nowMillis: Long): Boolean =
        heardAt.let { it != null && nowMillis - it <= SILENT_MILLIS } && nowMillis - stillSince >= STILL_MILLIS
}

/** Saved as the speed of a point that was measured while the phone was still. GPS never gives it. */
const val AT_REST = -1f

val TrackPoint.isAtRest: Boolean get() = speed == AT_REST

/** For others, who only know real speeds. */
fun TrackPoint.measured(): TrackPoint = if (isAtRest) copy(speed = 0f) else this

/** In m/s. Whoever GPS measures at this speed is not still. */
private const val LEAST_SPEED = 1f

/** In a cable car the phone can seem still ([isStill]), but GPS notices the speed. */
fun TrackPoint.isStillAt(isStill: Boolean): Boolean = isStill && (speed ?: 0f) < LEAST_SPEED

/** Farther away than this is believed, even if the phone seems still. */
private const val HOLD_METERS = 75.0

/** Whether [point] is only another measurement of the same [place]. */
internal fun isWobble(place: TrackPoint, point: TrackPoint): Boolean =
    metersBetween(place.latitude, place.longitude, point.latitude, point.longitude) <=
        maxOf(HOLD_METERS, 2.0 * (point.accuracy ?: 0f))

/** Keeps the place of a phone that is still, until a much more exact one is measured. */
class Hold {
    private var place: TrackPoint? = null

    fun next(point: TrackPoint, isStill: Boolean): TrackPoint {
        val held = place.takeIf { isStill }
        if (held != null && isWobble(held, point) && !isMuchMoreExact(point, held)) {
            return point.copy(latitude = held.latitude, longitude = held.longitude)
        }
        place = point.takeIf { isStill }
        return point
    }

    private fun isMuchMoreExact(point: TrackPoint, held: TrackPoint): Boolean {
        val accuracy = point.accuracy ?: return false
        return accuracy * 2 <= (held.accuracy ?: return true)
    }
}
