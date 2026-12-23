package com.trektalk.history

import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.summary
import com.trektalk.shared.domain.trek.trackStats
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.sin

/** A trek that began at this time on this phone's clock. */
internal fun trek(
    id: Long, start: String, hours: Int = 0, minutes: Int = 0, seconds: Int = 0,
    mode: TrackingMode = TrackingMode.Endurance,
): Trek {
    val begin = LocalDateTime.parse(start).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return Trek(id, begin, begin + ((hours * 60L + minutes) * 60 + seconds) * 1000, mode)
}

/** The same as the list shows it, once it is worked out. */
internal fun Trek.finished(points: Int = 300): FinishedTrek = FinishedTrek(this, walk(this, points).summary())

/** Up to a pass, with a dip on the way. [altitude] gives null where the phone did not know the height. */
internal fun walk(trek: Trek, points: Int = 1_100, altitude: (Int) -> Double? = ::passHeight): TrekView {
    val way = List(points) {
        TrackPoint(
            it + 1L, trek.id, trek.startedAt + it * trek.durationMillis / points, 32.2 + it * 0.0001,
            77.2 + it * 0.00003, 6f, altitude(it), 1f, 20f,
        )
    }
    return TrekView(trek, way, trackStats(way))
}

private fun passHeight(index: Int): Double =
    3_020 + index * 1.05 + 70 * sin(index / 90.0) + 18 * sin(index / 23.0) + 6 * sin(index / 7.0)
