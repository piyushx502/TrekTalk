package com.trektalk.design.theme

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STEPS = 100
private const val MILLI = 1_000_000L

class FlowTest {
    private val small = Rect(40f, 600f, 140f, 660f)
    private val whole = Rect(0f, 0f, 400f, 900f)

    @Test
    fun `what flows starts and ends exactly and stays between both places`() {
        assertEquals(small, flowing(small, whole, 0f))
        assertEquals(whole, flowing(small, whole, 1f))
        for (step in 0..STEPS) {
            val box = flowing(small, whole, step / STEPS.toFloat())
            assertTrue(box.left in whole.left..small.left && box.top in whole.top..small.top)
            assertTrue(box.right in small.right..whole.right && box.bottom in small.bottom..whole.bottom)
        }
    }

    @Test
    fun `the side in front is never behind the one that follows`() {
        for (step in 0..STEPS) {
            val part = step / STEPS.toFloat()
            assertTrue(leading(part) >= following(part))
        }
    }

    @Test
    fun `a turn halfway has no jump and hardly passes its end`() {
        val spec = Flow.glideFor<Float>(Flow.OPEN).vectorize(Float.VectorConverter)
        val zero = AnimationVector1D(0f)
        val one = AnimationVector1D(1f)
        val half = Flow.OPEN / 2 * MILLI
        val place = spec.getValueFromNanos(half, zero, one, zero)
        val speed = spec.getVelocityFromNanos(half, zero, one, zero)
        var last = place.value
        for (milli in 0..Flow.OPEN) {
            val now = spec.getValueFromNanos(milli * MILLI, place, zero, speed).value
            assertTrue(abs(now - last) < 0.02f)
            assertTrue(now in 0f..1.02f)
            last = now
        }
        assertEquals(0f, last, 0f)
    }

    @Test
    fun `it begins and ends exactly and only goes forward`() {
        val spec = Flow.glideFor<Float>(GLIDE_MILLIS).vectorize(Float.VectorConverter)
        val zero = AnimationVector1D(0f)
        val way = (0..GLIDE_MILLIS).map { spec.getValueFromNanos(it * MILLI, zero, AnimationVector1D(1f), zero).value }
        assertEquals(0f, way.first(), 0f)
        assertEquals(1f, way.last(), 0f)
        assertTrue(way.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `a hard swipe does not carry it past its end`() {
        val spec = Flow.glideFor<Float>(GLIDE_MILLIS).vectorize(Float.VectorConverter)
        val top = AnimationVector1D(0f)
        val bottom = AnimationVector1D(300f)
        for (milli in 0..GLIDE_MILLIS) {
            val time = milli * MILLI
            assertTrue(spec.getValueFromNanos(time, top, bottom, AnimationVector1D(20_000f)).value <= 300f)
            assertTrue(spec.getValueFromNanos(time, bottom, top, AnimationVector1D(-20_000f)).value >= 0f)
        }
    }

    @Test
    fun `a longer way takes longer, but never too long`() {
        assertTrue(Flow.time(20.dp) < Flow.time(200.dp))
        assertEquals(Flow.time(50.dp), Flow.time((-50).dp))
        assertEquals(Flow.LONGEST, Flow.time(5_000.dp))
    }
}
