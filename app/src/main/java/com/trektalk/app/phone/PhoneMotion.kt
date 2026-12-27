package com.trektalk.app.phone

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import com.trektalk.shared.data.phone.Motion
import com.trektalk.shared.domain.trek.Stillness
import kotlin.math.sqrt

/** Five times a second is enough to notice a step. */
private const val SAMPLE_MICROS = 200_000

/** The phone's motion sensor. It is read only while somebody needs it. */
class PhoneMotion(context: Context) : Motion, SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val listeners = mutableSetOf<Any>()
    private var stillness = Stillness()

    @Synchronized
    override fun listen(who: Any) {
        if (!listeners.add(who) || listeners.size > 1) return
        stillness = Stillness()
        val sensor = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors.registerListener(this, sensor, SAMPLE_MICROS)
    }

    @Synchronized
    override fun stop(who: Any) {
        if (listeners.remove(who) && listeners.isEmpty()) sensors?.unregisterListener(this)
    }

    @Synchronized
    override fun isStill() = listeners.isNotEmpty() && stillness.isStill(SystemClock.elapsedRealtime())

    @Synchronized
    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        stillness.add(sqrt(x * x + y * y + z * z), SystemClock.elapsedRealtime())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
