package com.trektalk.app.tutorial

import android.app.Application
import android.graphics.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class FlatLayerTest {
    private val camera = TutorialCamera().apply { update(Moment(0.4f, 1f, 0, false, tiltX = 0.5f)) }

    @Test
    fun `flat, a layer stays at the same place around the point`() {
        val tilted = floatArrayOf(140f, 630f, 141f, 631f)
        val flat = tilted.copyOf()
        camera.layer(85f).mapPoints(tilted)
        camera.layer(85f).flatNear(140f, 630f).mapPoints(flat)
        assertArrayEquals(tilted, flat, 0.01f)
    }

    @Test
    fun `the seen part of a layer covers the whole screen`() {
        val far = camera.layer(-620f)
        val part = far.seenPart(RectF(0f, 0f, 390f, 844f), -5000f, 5000f)
        val onScreen = RectF()
        far.mapRect(onScreen, part)
        assertTrue("$onScreen", onScreen.apply { inset(-1f, -1f) }.contains(0f, 0f, 390f, 844f))
    }

    @Test
    fun `new colors need a new filter, the same colors do not`() {
        val swap = ColorSwap("r0", "q0", "sn", "sd")
        val first = swap.filter(Moment(0f, 0f, 0, false).values())
        assertSame(first, swap.filter(Moment(0f, 0f, 0, false).values()))
        assertNotSame(first, swap.filter(Moment(2f, 0f, 2, false).values()))
        assertEquals(Color.BLUE, swap.color("sn"))
    }
}
