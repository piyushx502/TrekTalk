package com.trektalk.trek.view.components

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import com.trektalk.design.components.hasPreciseLocation
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.GpsSignal
import com.trektalk.shared.domain.trek.Steady
import com.trektalk.shared.domain.trek.gpsSignal
import com.trektalk.trek.R
import kotlinx.coroutines.delay

private const val LOOK_MILLIS = 500L
private const val POSITION_MILLIS = 1_000L

/**
 * How exact the position is before the start, and whether the compass is off. It only says so, and never holds up a
 * trek. Positions and compass are read only while this is on screen. Screen readers read it when they come to it, and
 * are not told of every change.
 */
@Composable
internal fun GpsLine(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val phone = remember(context) { Signals(context) }
    // Null while there is nothing to say, because location is off.
    var signal by remember { mutableStateOf<GpsSignal?>(GpsSignal.Looking) }
    var isCompassPoor by remember { mutableStateOf(false) }
    LifecycleStartEffect(phone) {
        phone.listen()
        onStopOrDispose { phone.stop() }
    }
    LaunchedEffect(phone) {
        val gps = Steady<GpsSignal>(GpsSignal.Looking) { it::class }
        val compass = Steady(false)
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val reading = gps.next(phone.signal(now), now)
            signal = reading.takeIf { phone.isLocationOn() }
            isCompassPoor = compass.next(phone.isCompassPoor, now)
            delay(LOOK_MILLIS)
        }
    }
    val shown = signal
    if (shown == null && !isCompassPoor) return
    val page = LocalPageColors.current
    val style = MaterialTheme.typography.bodySmall
    Column(modifier.fillMaxWidth().padding(horizontal = Space.xs)) {
        // New words make way for the old ones. Only the meters change at once. The sheet glides to the new height.
        if (shown != null) {
            GuardedSwap(shown, snap(), key = { it::class }) { each ->
                val words = when (each) {
                    GpsSignal.Looking -> stringResource(R.string.gps_looking)
                    is GpsSignal.Inexact -> stringResource(R.string.gps_inexact, each.meters)
                    is GpsSignal.Ready -> stringResource(R.string.gps_ready, each.meters)
                }
                Text(words, color = if (each is GpsSignal.Ready) page.content else page.quiet, style = style)
            }
        }
        GuardedSwap(isCompassPoor, snap()) { isPoor ->
            if (isPoor) {
                Text(
                    stringResource(R.string.compass_inexact), Modifier.padding(top = Space.xs), page.quiet,
                    style = style,
                )
            }
        }
    }
}

/** The phone's GPS and compass, between [listen] and [stop]. */
private class Signals(private val context: Context) : LocationListener, SensorEventListener {
    private val locations = context.getSystemService(LocationManager::class.java)
    private val sensors = context.getSystemService(SensorManager::class.java)
    private var position: Location? = null
    var isCompassPoor = false
        private set

    fun isLocationOn() = locations.isLocationEnabled

    fun signal(now: Long): GpsSignal {
        val last = position?.takeIf { it.hasAccuracy() }
        return gpsSignal(last?.accuracy, last?.let { now - it.elapsedRealtimeNanos / 1_000_000 })
    }

    @SuppressLint("MissingPermission") // Asked right before.
    fun listen() {
        sensors?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
            sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
        if (!context.hasPreciseLocation() || LocationManager.GPS_PROVIDER !in locations.allProviders) return
        // What the map has just read counts, if it is still fresh.
        position = locations.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        locations.requestLocationUpdates(
            LocationManager.GPS_PROVIDER, POSITION_MILLIS, 0f, this, Looper.getMainLooper(),
        )
    }

    fun stop() {
        locations.removeUpdates(this)
        sensors?.unregisterListener(this)
    }

    override fun onLocationChanged(location: Location) {
        position = location
    }

    // Android 10 crashes if these three are missing.
    override fun onProviderEnabled(provider: String) = Unit

    override fun onProviderDisabled(provider: String) {
        position = null
    }

    @Deprecated("Never called on Android 10 and newer")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onSensorChanged(event: SensorEvent) = judge(event.accuracy)

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = judge(accuracy)

    private fun judge(accuracy: Int) {
        isCompassPoor = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
    }
}
