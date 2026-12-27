package com.trektalk.app.phone

import android.location.Location
import android.location.LocationManager
import com.trektalk.app.tracking.toPoint
import com.trektalk.design.components.SteadyPlace
import com.trektalk.shared.data.phone.Motion
import com.trektalk.shared.domain.trek.Hold
import com.trektalk.shared.domain.trek.isStillAt

/** While GPS is this fresh, a place guessed from Wi-Fi and phone masts would only make the dot jump. */
private const val GPS_FRESH_NANOS = 30_000_000_000L

/** Holds the dot on the map while the motion sensor says that the phone is still. For showing only. */
class PhoneSteadyPlace(private val motion: Motion) : SteadyPlace {
    private val hold = Hold()
    private var gps: Location? = null

    override fun listen(who: Any) = motion.listen(who)
    override fun stop(who: Any) = motion.stop(who)

    override fun shown(measured: Location): Location {
        val last = gps
        if (measured.provider == LocationManager.GPS_PROVIDER) {
            gps = measured
        } else if (last != null && measured.elapsedRealtimeNanos - last.elapsedRealtimeNanos < GPS_FRESH_NANOS) {
            return held(last)
        }
        return held(measured)
    }

    private fun held(measured: Location): Location {
        val point = measured.toPoint(0)
        val place = hold.next(point, point.isStillAt(motion.isStill()))
        return Location(measured).apply {
            latitude = place.latitude
            longitude = place.longitude
        }
    }
}
