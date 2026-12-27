package com.trektalk.app.view.components

import android.app.Application
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TREK = 0
private const val SQUAD = 1
private const val PROFILE = 3

/** Every picture is drawn when the test says so. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TabMovementTest {
    private val places = TabPlaces(358f, listOf(31.9f, 42.8f, 37f, 49.4f), 7.3f)

    /** A phone with an animation speed of its own: 0 is off, and 2 takes twice as long. */
    private inner class Phone(private val scope: TestScope, private val speed: Float = 1f) {
        private val pictures = BroadcastFrameClock()
        val movement = Movement(places, TREK)

        fun tap(tab: Int): Job {
            val scale = object : MotionDurationScale {
                override val scaleFactor = speed
            }
            return scope.backgroundScope.launch(pictures + scale) { movement.goTo(tab) }.also { scope.runCurrent() }
        }

        /** Draws a picture at each of these milliseconds, and says where the container is in the last one. */
        fun draw(vararg millis: Int): List<Float> {
            for (time in millis) {
                pictures.sendFrame(time * 1_000_000L)
                scope.runCurrent()
            }
            return edges(movement.frame())
        }
    }

    private fun edges(frame: TabFrame) = listOf(frame.shape.left, frame.shape.right)

    private fun assertSame(expected: List<Float>, actual: List<Float>) =
        expected.zip(actual).forEach { (a, b) -> assertEquals("$expected and $actual", a, b, 0.2f) }

    /** Where the container has to be on a phone that draws every picture in time. */
    private fun onTheWay(tab: Int, millis: Float) =
        edges(TabGlide.at(places, TREK).turnTo(tab, 0f).frame(millis / SLOWNESS))

    @Test
    fun `after a late picture the container goes on from where it stood`() = runTest {
        val phone = Phone(this)
        phone.tap(SQUAD)
        assertSame(onTheWay(SQUAD, 0f), phone.draw(0))
        assertSame(onTheWay(SQUAD, 34f), phone.draw(150))
        assertSame(onTheWay(SQUAD, 50f), phone.draw(166))
    }

    @Test
    fun `a late picture in the middle of the way makes no jump either`() = runTest {
        val phone = Phone(this)
        phone.tap(PROFILE)
        assertSame(onTheWay(PROFILE, 300f), phone.draw(*IntArray(16) { it * 20 }))
        assertSame(onTheWay(PROFILE, 334f), phone.draw(900))
    }

    @Test
    fun `without late pictures the movement goes by the clock and ends in time`() = runTest {
        for (tab in listOf(SQUAD, PROFILE)) {
            val phone = Phone(this)
            val way = phone.tap(tab)
            val millis = (phone.movement.glide.millis * SLOWNESS).toInt()
            // Also a phone that draws only 30 pictures in a second is not held up.
            for (time in 0..millis step 33) assertSame(onTheWay(tab, time.toFloat()), phone.draw(time))
            phone.draw(millis + 2)
            assertTrue(way.isCompleted)
            assertSame(edges(TabGlide.at(places, tab).frame(0f)), edges(phone.movement.frame()))
        }
    }

    @Test
    fun `with animations off, the container is at the new tab in the first picture`() = runTest {
        val phone = Phone(this, speed = 0f)
        val way = phone.tap(PROFILE)
        assertSame(edges(TabGlide.at(places, PROFILE).frame(0f)), phone.draw(0))
        assertTrue(way.isCompleted)
    }

    @Test
    fun `the movement follows the animation speed of the phone`() = runTest {
        for (speed in listOf(0.5f, 2f)) {
            val phone = Phone(this, speed)
            phone.tap(PROFILE)
            assertSame(onTheWay(PROFILE, 200f / speed), phone.draw(*IntArray(11) { it * 20 }))
        }
    }

    @Test
    fun `another tap on the way turns the container round from where it is`() = runTest {
        val phone = Phone(this)
        val first = phone.tap(PROFILE)
        val turning = phone.draw(*IntArray(16) { it * 20 })
        first.cancel()
        val second = phone.tap(TREK)
        assertSame(turning, edges(phone.movement.frame()))
        assertSame(turning, phone.draw(320))
        phone.draw(*IntArray(100) { 340 + it * 20 })
        assertTrue(second.isCompleted)
        assertSame(edges(TabGlide.at(places, TREK).frame(0f)), edges(phone.movement.frame()))
    }
}
