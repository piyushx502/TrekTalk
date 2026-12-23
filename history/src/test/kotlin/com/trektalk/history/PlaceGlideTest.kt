package com.trektalk.history

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.trektalk.history.view.components.PlaceGlide
import com.trektalk.history.view.components.labelCorner
import com.trektalk.history.view.components.sideOf
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FRAME = 16.0

class PlaceGlideTest {
    @Test
    fun `a new mark appears softly where the finger is`() {
        val glide = PlaceGlide(null)
        glide.step(0.7f, isHeld = true, FRAME)
        assertEquals(0.7f, glide.at)
        assertEquals(0.7f, glide.mark)
        assertTrue(glide.strength in 0.01f..0.2f)
    }

    @Test
    fun `the mark glides to a far place without a leap and without going past it`() {
        val glide = PlaceGlide(0.1f)
        val way = List(60) {
            glide.step(0.9f, isHeld = true, FRAME)
            glide.at
        }
        val steps = (listOf(0.1f) + way).zipWithNext { a, b -> b - a }
        assertTrue("${steps.max()}", steps.all { it >= 0f } && steps.max() < 0.25f)
        assertEquals(0.9f, way.last())
        assertTrue(glide.isAt(0.9f))
    }

    @Test
    fun `under a steady finger the mark moves evenly and stays close to it`() {
        val glide = PlaceGlide(0f)
        var finger = 0f
        // Across the whole climb in one and a half seconds.
        val steps = List(94) {
            finger += 1 / 94f
            val before = glide.at
            glide.step(finger, isHeld = true, FRAME)
            glide.at - before
        }.drop(40)
        assertTrue("even", steps.max() - steps.min() < 0.001f)
        assertTrue("${finger - glide.at}", finger - glide.at < 0.03f)
    }

    @Test
    fun `it stays where it was while it disappears`() {
        val glide = PlaceGlide(0.4f)
        glide.step(null, isHeld = false, FRAME)
        assertEquals(null, glide.mark)
        assertEquals(0.4f, glide.at)
        assertTrue(glide.strength in 0.8f..0.99f)
        repeat(20) { glide.step(null, isHeld = false, FRAME) }
        assertTrue(glide.isAt(null))
    }

    @Test
    fun `without animations everything is there at once`() {
        val glide = PlaceGlide(null)
        glide.jump(0.3f)
        assertTrue(glide.isAt(0.3f))
        glide.jump(null)
        assertTrue(glide.isAt(null))
    }

    @Test
    fun `the label goes aside little by little and does not cover the mark`() {
        val room = Size(130f, 50f)
        fun corner(y: Float) = labelCorner(Offset(200f, y), room, width = 400f, above = 0f, side = 1f, gap = 16f)
        val corners = List(200) { corner(100f - it / 2f) }
        corners.zipWithNext { a, b -> assertTrue("$a $b", abs(a.x - b.x) < 12 && abs(a.y - b.y) <= 1) }
        assertEquals("over the mark", 135f, corner(100f).x)
        assertEquals("beside it", 216f, corner(40f).x)
        assertEquals(0f, corner(40f).y, 0f)
    }

    @Test
    fun `the label changes sides only when it has no room`() {
        assertEquals(1f, sideOf(0.5f, 400, 170f, now = 1f))
        assertEquals(-1f, sideOf(0.7f, 400, 170f, now = 1f))
        assertEquals("it does not go back at once", -1f, sideOf(0.55f, 400, 170f, now = -1f))
        assertEquals(1f, sideOf(0.3f, 400, 170f, now = -1f))
        assertEquals("no room on either side", 1f, sideOf(0.5f, 300, 170f, now = 1f))
    }
}
