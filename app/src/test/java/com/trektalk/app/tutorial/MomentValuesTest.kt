package com.trektalk.app.tutorial

import android.app.Application
import android.graphics.*
import androidx.core.graphics.PathParser
import kotlin.math.*
import org.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

internal fun Moment.values(): SceneValues = MomentValues { "$it s left" }.also { it.update(this) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class MomentValuesTest {
    @Test
    fun allSamplesMatchReferenceJson() {
        val text = javaClass.getResourceAsStream("/tutorial_values.json")!!.bufferedReader().readText()
        val fixture = JSONObject(text)
        val samples = fixture.getJSONArray("samples")
        val kinds = fixture.getJSONObject("kinds")
        for (i in 0 until samples.length()) {
            val sample = samples.getJSONObject(i)
            val moment = Moment(
                sample.float("t"),
                sample.float("d"),
                sample.getInt("page"),
                sample.getBoolean("dark"),
                sample.float("tiltX"),
                sample.float("tiltY"),
            )
            val values = moment.values()
            val expected = sample.getJSONObject("values")
            for (name in kinds.keys()) {
                when (kinds.getString(name)) {
                    "number" -> {
                        val wanted = expected.float(name)
                        assertTrue("$i $name", close(values.number(name), wanted, max(0.06f, abs(wanted) * 0.005f)))
                    }
                    "color" -> checkColor("$i $name", Color.parseColor(expected.getString(name)), values.color(name))
                    "text" -> assertEquals("$i $name", expected.getString(name), values.text(name))
                    "matrix" -> checkMatrix("$i $name", expected.getJSONArray(name), values.matrix(name), FloatArray(9))
                    "path" -> checkPath("$i $name", expected.getString(name), values.path(name), RectF(), RectF())
                }
            }
        }
    }

    private fun JSONObject.float(key: String) = getDouble(key).toFloat()

    private fun close(a: Float, b: Float, tolerance: Float) = abs(a - b) <= tolerance

    private fun checkColor(message: String, expected: Int, actual: Int) {
        val matches = Color.alpha(actual) == 255 &&
            close(Color.red(actual).toFloat(), Color.red(expected).toFloat(), 2f) &&
            close(Color.green(actual).toFloat(), Color.green(expected).toFloat(), 2f) &&
            close(Color.blue(actual).toFloat(), Color.blue(expected).toFloat(), 2f)
        assertTrue(message, matches)
    }

    private fun checkMatrix(message: String, expected: JSONArray, matrix: Matrix, raw: FloatArray) {
        matrix.getValues(raw)
        val entries = floatArrayOf(raw[0], raw[3], raw[1], raw[4], raw[2], raw[5])
        entries.forEachIndexed { index, value ->
            val tolerance = if (index > 3) 0.2f else 0.06f
            assertTrue("$message[$index]", close(value, expected.getDouble(index).toFloat(), tolerance))
        }
    }

    private fun checkPath(message: String, expectedData: String, path: Path, actualBox: RectF, expectedBox: RectF) {
        path.computeBounds(actualBox, true)
        PathParser.createPathFromPathData(expectedData).computeBounds(expectedBox, true)
        val matches = close(actualBox.left, expectedBox.left, 1f) &&
            close(actualBox.top, expectedBox.top, 1f) &&
            close(actualBox.right, expectedBox.right, 1f) &&
            close(actualBox.bottom, expectedBox.bottom, 1f)
        assertTrue(message, matches)
    }
}
