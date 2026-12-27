package com.trektalk.design.components

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.location.Location
import android.os.Looper
import androidx.compose.runtime.staticCompositionLocalOf
import org.maplibre.android.location.engine.LocationEngine
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineRequest
import org.maplibre.android.location.engine.LocationEngineResult

/** Holds the own place on the map while the phone is still. */
interface SteadyPlace {
    /** From now on positions come for [who], until [stop]. */
    fun listen(who: Any)
    fun stop(who: Any)

    /** Where to show the phone that was measured at [measured]. */
    fun shown(measured: Location): Location
}

/** Without one, the map shows every position as it was measured. */
val LocalSteadyPlace = staticCompositionLocalOf<SteadyPlace?> { null }

/** The positions of [source], as [place] wants them to be shown. The dot and the middle of the map come from here. */
@SuppressLint("MissingPermission") // The map asks before it is used.
internal class SteadyEngine(private val source: LocationEngine, private val place: SteadyPlace) : LocationEngine {
    private val known = mutableMapOf<LocationEngineCallback<LocationEngineResult>, Steady>()

    private inner class Steady(private val to: LocationEngineCallback<LocationEngineResult>) :
        LocationEngineCallback<LocationEngineResult> {
        override fun onSuccess(result: LocationEngineResult) {
            val measured = result.lastLocation
            to.onSuccess(if (measured == null) result else LocationEngineResult.create(place.shown(measured)))
        }

        override fun onFailure(exception: Exception) = to.onFailure(exception)
    }

    override fun getLastLocation(callback: LocationEngineCallback<LocationEngineResult>) =
        source.getLastLocation(Steady(callback))

    override fun requestLocationUpdates(
        request: LocationEngineRequest, callback: LocationEngineCallback<LocationEngineResult>, looper: Looper?,
    ) {
        place.listen(callback)
        source.requestLocationUpdates(request, known.getOrPut(callback) { Steady(callback) }, looper)
    }

    override fun removeLocationUpdates(callback: LocationEngineCallback<LocationEngineResult>) {
        place.stop(callback)
        known.remove(callback)?.let(source::removeLocationUpdates)
    }

    override fun requestLocationUpdates(request: LocationEngineRequest, pendingIntent: PendingIntent?) =
        source.requestLocationUpdates(request, pendingIntent)

    override fun removeLocationUpdates(pendingIntent: PendingIntent?) = source.removeLocationUpdates(pendingIntent)
}
