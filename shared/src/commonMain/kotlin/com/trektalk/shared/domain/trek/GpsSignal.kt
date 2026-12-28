package com.trektalk.shared.domain.trek

import kotlin.math.roundToInt

/** A position older than this says nothing about now. */
private const val FRESH_MILLIS = 10_000L

/** Worse than this is called inexact. */
private const val EXACT_METERS = 20

private const val HOLD_MILLIS = 2_000L

/** How exact the phone knows its place before a trek. */
sealed interface GpsSignal {
    data object Looking : GpsSignal
    data class Inexact(val meters: Int) : GpsSignal
    data class Ready(val meters: Int) : GpsSignal
}

/** Both are null without a position. */
fun gpsSignal(accuracyMeters: Float?, ageMillis: Long?): GpsSignal {
    if (accuracyMeters == null || ageMillis == null || ageMillis > FRESH_MILLIS) return GpsSignal.Looking
    val meters = accuracyMeters.roundToInt()
    return if (meters > EXACT_METERS) GpsSignal.Inexact(meters) else GpsSignal.Ready(meters)
}

/**
 * So that words do not flicker. Another [kind] of reading is shown only after it has held for a while. Within one kind,
 * such as another number of metres, what is shown changes no more often than that.
 */
class Steady<T : Any>(initial: T, private val kind: (T) -> Any = { it }) {
    private var shown = initial
    private var shownAt: Long? = null
    private var coming: Any? = null
    private var comingSince = 0L

    fun next(reading: T, nowMillis: Long): T {
        val of = kind(reading)
        if (of == kind(shown)) {
            coming = null
            val isDue = shownAt.let { it == null || nowMillis - it >= HOLD_MILLIS }
            if (reading != shown && isDue) show(reading, nowMillis)
        } else if (of != coming) {
            coming = of
            comingSince = nowMillis
        } else if (nowMillis - comingSince >= HOLD_MILLIS) {
            coming = null
            show(reading, nowMillis)
        }
        return shown
    }

    private fun show(reading: T, nowMillis: Long) {
        shown = reading
        shownAt = nowMillis
    }
}
