package com.trektalk.shared.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.trek.metersBetween
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The chat takes no place older than a minute, so a newer one is looked for a little before that. */
private const val REFRESH_SECONDS = 40L

/** Looks for the place that the user may send. [finder] is null where the phone cannot tell it. */
class PlaceViewModel(
    private val finder: PlaceFinder?,
    private val now: () -> Long = ::secondsNow,
) : ViewModel() {
    private val mutableFound = MutableStateFlow<PlaceFinder.Result?>(null)

    /** Null while the phone is looking. */
    val found: StateFlow<PlaceFinder.Result?> = mutableFound.asStateFlow()
    private var looking: Job? = null

    /** One that is looking already goes on. A place that was found is kept new until [stop]. */
    fun look() {
        if (looking?.isActive == true) return
        mutableFound.value = null
        looking = viewModelScope.launch {
            do {
                val result = finder?.find() ?: PlaceFinder.Result.NotFound
                mutableFound.value = result
                if (result is PlaceFinder.Result.Found) {
                    // The phone may give the same place again for a while.
                    val left = result.place.time + REFRESH_SECONDS - now()
                    delay(left.coerceIn(LEAST_WAIT_SECONDS, REFRESH_SECONDS) * 1000)
                }
            } while (result is PlaceFinder.Result.Found)
        }
    }

    /** The place on the screen is too old by now, so nothing of it is shown until there is a new one. */
    fun lookAgain() {
        stop()
        look()
    }

    fun stop() {
        looking?.cancel()
        looking = null
        mutableFound.value = null
    }
}

private const val LEAST_WAIT_SECONDS = 5L

/** Nearer than this, GPS alone moves a position around, and a direction would be a guess. */
private const val LEAST_METERS = 25.0
private const val DIRECTIONS = 8

/**
 * Where a place lies as seen from this phone: 0 is north, 2 is east, and so on up to 7, north-west. Null if it is so
 * close that nobody can tell.
 */
fun FoundPlace.directionTo(latitude: Double, longitude: Double): Int? {
    val meters = metersBetween(this.latitude, this.longitude, latitude, longitude)
    val inexact = accuracy?.takeIf { it.isFinite() }?.toDouble() ?: 0.0
    if (!meters.isFinite() || meters <= maxOf(LEAST_METERS, inexact)) return null
    val start = this.latitude * PI / 180
    val end = latitude * PI / 180
    // Going through sine and cosine, both sides of the 180th meridian are neighbours.
    val turn = (longitude - this.longitude) * PI / 180
    val degrees = atan2(sin(turn) * cos(end), cos(start) * sin(end) - sin(start) * cos(end) * cos(turn)) * 180 / PI
    return (degrees / (360 / DIRECTIONS)).roundToInt().mod(DIRECTIONS)
}
