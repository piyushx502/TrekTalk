package com.trektalk.app.tutorial

import android.hardware.*
import android.hardware.display.DisplayManager
import android.view.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.*

/** This much tilt, 20 degrees, counts as all the way. */
private const val FULL_TILT = 0.349f

/**
 * How far the phone is tilted from the way it is held, from -1 to 1 in each direction. Needs no permission, and stays
 * at zero without a sensor or while the screen is not in front.
 */
@Composable
fun rememberPhoneTilt(isOn: Boolean): State<Offset> {
    val tilt = remember { mutableStateOf(Offset.Zero) }
    val context = LocalContext.current
    LifecycleResumeEffect(isOn, context) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val tracker = TiltTracker()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                tilt.value = tracker.update(x, y, z, display.rotation, event.timestamp)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (isOn && sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onPauseOrDispose {
            sensors.unregisterListener(listener)
            tilt.value = Offset.Zero
        }
    }
    return tilt
}

/** Follows the pull of the earth: quickly for the tilt, and slowly for the way the phone is held. */
internal class TiltTracker {
    private var rest = Offset.Zero
    private var tilt = Offset.Zero
    private var lastRotation = -1
    private var lastTime = 0L

    fun update(x: Float, y: Float, z: Float, rotation: Int, time: Long): Offset {
        val length = sqrt(x * x + y * y + z * z)
        if (length < 0.001f) return tilt
        val (right, top) = when (rotation) {
            Surface.ROTATION_90 -> Offset(-y, x)
            Surface.ROTATION_180 -> Offset(-x, -y)
            Surface.ROTATION_270 -> Offset(y, -x)
            else -> Offset(x, y)
        }
        val held = Offset(-asin((right / length).coerceIn(-1f, 1f)), atan2(top, z))
        if (rotation != lastRotation) {
            rest = held
            tilt = Offset.Zero
        }
        val seconds = ((time - lastTime) / 1e9f).coerceIn(0f, 0.2f)
        val away = (held - rest) / FULL_TILT
        val wanted = Offset(away.x.coerceIn(-1f, 1f), away.y.coerceIn(-1f, 1f))
        tilt += (wanted - tilt) * (1f - exp(-seconds / 0.09f))
        rest += (held - rest) * (1f - exp(-seconds / 5f))
        lastRotation = rotation
        lastTime = time
        return tilt
    }
}
