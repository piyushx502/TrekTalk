package com.trektalk.trek.view.components

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.*
import android.location.*
import android.os.*
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleStartEffect
import com.trektalk.design.components.*
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.trek.*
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
internal fun GpsLine() {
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
            signal = reading.takeIf { context.isLocationOn() }
            isCompassPoor = compass.next(phone.isCompassPoor, now)
            delay(LOOK_MILLIS)
        }
    }
    GpsWords(signal, isCompassPoor)
}

/** The [signal] is null if there is nothing to say about it. */
@Composable
private fun GpsWords(signal: GpsSignal?, isCompassPoor: Boolean) {
    if (signal == null && !isCompassPoor) return
    val style = MaterialTheme.typography.bodySmall
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.xs)) {
        // New words make way for the old ones. Only the meters change at once. The sheet glides to the new height.
        if (signal != null) {
            GuardedSwap(signal, snap(), key = { it::class }) { shown ->
                when (shown) {
                    GpsSignal.Looking -> QuietText(stringResource(R.string.gps_looking), style = style)
                    is GpsSignal.Inexact -> QuietText(stringResource(R.string.gps_inexact, shown.meters), style = style)
                    is GpsSignal.Ready -> MainText(stringResource(R.string.gps_ready, shown.meters), style = style)
                }
            }
        }
        GuardedSwap(isCompassPoor, snap()) { isPoor ->
            if (isPoor) QuietText(stringResource(R.string.compass_inexact), Modifier.padding(top = Space.xs), style)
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
