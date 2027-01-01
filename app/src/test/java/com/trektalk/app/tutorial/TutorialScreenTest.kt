package com.trektalk.app.tutorial

import android.app.Application
import android.graphics.RectF
import android.view.Surface
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp")
class TutorialScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private var done = 0
    private var behind = 0
    private lateinit var back: OnBackPressedDispatcher

    @Before
    fun open() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            back = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            TrekTalkTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().clickable { behind++ })
                    TutorialScreen({ done++ })
                }
            }
        }
    }

    private fun assertPage(page: Int) {
        rule.mainClock.advanceTimeBy(1_500)
        rule.onNodeWithContentDescription("$page of 5").assertExists()
    }

    @Test
    fun `a swipe, Next and the way back change the page, and nothing below is touched`() {
        assertPage(1)
        rule.onRoot().performTouchInput { swipeLeft() }
        assertPage(2)
        rule.onNodeWithText("Next").performClick()
        assertPage(3)
        rule.onRoot().performTouchInput { swipeRight() }
        assertPage(2)
        rule.runOnUiThread { back.onBackPressed() }
        assertPage(1)
        rule.onRoot().performTouchInput { click(center) }
        rule.onRoot().performTouchInput { swipeUp() }
        assertPage(1)
        assertEquals(0, behind)
    }

    @Test
    fun `while a finger holds SOS nothing else happens`() {
        SosTouch.began()
        try {
            rule.onNodeWithText("Skip").performClick()
            rule.onNodeWithText("Next").performClick()
            rule.onRoot().performTouchInput { swipeLeft() }
            assertPage(1)
            assertEquals(0, done)
        } finally {
            SosTouch.ended()
        }
    }

    @Test
    fun `Skip ends at once, and Let's go after the ending`() {
        rule.onNodeWithText("Skip").performClick()
        assertEquals(1, done)
        repeat(4) {
            rule.onNodeWithText("Next").performClick()
            assertPage(it + 2)
        }
        rule.onNodeWithText("Let's go").performClick()
        rule.mainClock.advanceTimeBy(600)
        assertEquals(1, done)
        rule.mainClock.advanceTimeBy(700)
        assertEquals(2, done)
    }

    @Test
    fun `the ending reaches the edges of the screen`() {
        val hole = RectF()
        val from = lastGlassCorners(SceneView.Tall, 390f, 844f, Moment(4f, 1f, 4, false))
        endingHole(1f, 390f, 844f, from).computeBounds(hole, true)
        assertTrue("$hole", hole.apply { inset(-0.5f, -0.5f) }.contains(0f, 0f, 390f, 844f))
    }

    @Test
    fun `tilting by 20 degrees is all the way, also with the phone on its side`() {
        val upright = TiltTracker()
        val onItsSide = TiltTracker()
        upright.update(0f, 9.4f, 2.8f, Surface.ROTATION_0, 0L)
        onItsSide.update(9.4f, 0f, 2.8f, Surface.ROTATION_90, 0L)
        var time = 0L
        repeat(20) {
            time += 20_000_000L
            upright.update(-3.35f, 8.8f, 2.6f, Surface.ROTATION_0, time)
            onItsSide.update(8.8f, 3.35f, 2.6f, Surface.ROTATION_90, time)
        }
        val tilt = upright.update(-3.35f, 8.8f, 2.6f, Surface.ROTATION_0, time)
        val sideTilt = onItsSide.update(8.8f, 3.35f, 2.6f, Surface.ROTATION_90, time)
        assertTrue("$tilt $sideTilt", tilt.x in 0.85f..1f && sideTilt.x in 0.85f..1f)
    }
}
