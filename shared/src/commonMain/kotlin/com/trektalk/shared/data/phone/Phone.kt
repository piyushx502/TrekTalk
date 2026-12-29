package com.trektalk.shared.data.phone

import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import kotlinx.coroutines.flow.Flow

/** The last places Android remembers. */
class KnownPlaces(val gps: TrackPoint?, val other: TrackPoint?)

/** What only the phone itself can tell. */
interface PhoneStatus {
    fun batteryPercent(): Int?

    /** Both are null without the location permission. Blocks. */
    fun knownPlaces(): KnownPlaces
}

/** Whether the phone is still, as far as its motion sensor can tell. */
interface Motion {
    /** The sensor is read until everyone who listens has stopped. */
    fun listen(who: Any)
    fun stop(who: Any)

    /** False when in doubt. */
    fun isStill(): Boolean
}

/** Whether the app is on screen. */
interface AppVisibility {
    val isVisible: Flow<Boolean>
}

/** Starts and ends recording, which must also go on while the screen is off. */
interface TrackingControl {
    /** Starts a trek, or continues the unfinished one. Call only while the app is on screen. */
    fun start(mode: TrackingMode)

    /**
     * Measures the position for an SOS without a trek, until the SOS ends. No trek starts and no track is saved. Call
     * only while the app is on screen. Changes nothing while a trek is being recorded.
     */
    fun followSos()

    /** For the trek that is being recorded. It counts from the next position. */
    fun changeMode(mode: TrackingMode)
    fun finish()
}
