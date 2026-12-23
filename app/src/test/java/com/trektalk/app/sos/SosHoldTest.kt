package com.trektalk.app.sos

import android.os.Looper
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import com.trektalk.app.StartedByTest
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.presentation.sos.SosViewModel
import com.trektalk.sos.view.components.SosButton
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The phone's animation speed must not change how long the SOS button is held. At 0, a tap once sent an SOS. Here the
 * phone is in no squad. SosButtonTest in the SOS module checks the 5 seconds for all squads.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = StartedByTest::class)
class SosHoldTest {
    @After
    fun stop() = stopKoin()

    @Test
    fun `holding for 3 seconds is needed with ordinary animations`() = checkHold(animationSpeed = 1f)

    @Test
    fun `holding for 3 seconds is needed with animations off`() = checkHold(animationSpeed = 0f)

    @Test
    fun `holding for 3 seconds is needed with fast animations`() = checkHold(animationSpeed = 0.5f)

    @Test
    fun `holding for 3 seconds is enough with slow animations`() = checkHold(animationSpeed = 10f)

    private fun checkHold(animationSpeed: Float) {
        val speed = object : MotionDurationScale {
            override val scaleFactor = animationSpeed
        }
        runComposeUiTest(effectContext = speed) {
            val viewModel = GlobalContext.get().get<SosViewModel>()
            val messages = mutableListOf<String>()
            mainClock.autoAdvance = false
            setContent { SosButton(viewModel, onMessage = { messages += it }) }
            mainClock.advanceTimeByFrame()

            hold(100)
            assertEquals("a tap", false, isSosOn())
            hold(2_900) { assertEquals("only for all squads", 0, countCards()) }
            assertEquals("just too short", false, isSosOn())
            assertEquals("each time it says to hold longer", 2, messages.size)
            hold(3_100)
            assertEquals("long enough", true, isSosOn())
            assertEquals(2, messages.size)
        }
    }

    private fun ComposeUiTest.countCards() =
        onAllNodes(hasText("You are not on a trek")).fetchSemanticsNodes().size

    private fun ComposeUiTest.hold(millis: Long, beforeEnd: () -> Unit = {}) {
        val button = onNodeWithContentDescription("SOS", substring = true)
        button.performTouchInput { down(center) }
        mainClock.advanceTimeBy(millis)
        beforeEnd()
        button.performTouchInput { up() }
        mainClock.advanceTimeBy(100)
    }

    /** The SOS is saved in the background first. */
    private fun isSosOn(): Boolean {
        val sos = GlobalContext.get().get<SosCenter>()
        repeat(30) {
            shadowOf(Looper.getMainLooper()).idle()
            if (sos.own.value != null) return true
            Thread.sleep(10)
        }
        return false
    }
}
