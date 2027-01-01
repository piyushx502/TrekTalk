package com.trektalk.app.tutorial

import android.app.Application
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class TutorialCameraTest {
    @Test
    fun projectedCornersMatchReferenceSamples() {
        val text = javaClass.classLoader!!.getResourceAsStream("tutorial_values.json")!!.reader().readText()
        val samples = JSONObject(text).getJSONArray("samples")
        val raw = FloatArray(9)
        var checked = 0
        for (i in 0 until samples.length()) {
            val sample = samples.getJSONObject(i)
            val camera = TutorialCamera()
            camera.update(
                Moment(
                    sample.getDouble("t").toFloat(),
                    sample.getDouble("d").toFloat(),
                    sample.getInt("page"),
                    sample.getBoolean("dark"),
                    sample.getDouble("tiltX").toFloat(),
                    sample.getDouble("tiltY").toFloat(),
                ),
            )
            val points = sample.getJSONObject("points")
            points.keys().forEach { key ->
                val isPhone = key.startsWith("phone")
                val parts = key.drop(5).split("_")
                val matrix = if (isPhone) {
                    camera.phone(parts[0].toInt(), parts[1].toFloat())
                } else {
                    camera.layer(parts[0].toFloat())
                }
                matrix.getValues(raw)
                val maxX = if (isPhone) 186f else 390f
                val maxY = if (isPhone) 366f else 844f
                val xs = floatArrayOf(0f, maxX)
                val ys = floatArrayOf(0f, maxY)
                for (corner in 0..1) {
                    val x = xs[corner]
                    val y = ys[corner]
                    if (raw[6] * x + raw[7] * y + raw[8] <= 0f) continue
                    val mapped = floatArrayOf(x, y)
                    matrix.mapPoints(mapped)
                    val expected = points.getJSONArray(key).getJSONArray(corner)
                    val ok = abs(mapped[0] - expected.getDouble(0)) <= 1 &&
                        abs(mapped[1] - expected.getDouble(1)) <= 1
                    assertTrue("s=$i $key[$corner]", ok)
                    checked++
                }
            }
        }
        assertTrue(checked > 100)
    }
}
