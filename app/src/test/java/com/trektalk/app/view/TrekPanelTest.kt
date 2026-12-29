package com.trektalk.app.view

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.screens.TrekScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class TrekPanelTest {
    @get:Rule
    val rule = createComposeRule()

    private val before = TrekState(whereabouts = Whereabouts(0))
    private val recording = before.copy(
        current = TrekView(Trek(1, 0, null, TrackingMode.Endurance), emptyList(), TrackStats(0.0, 0.0)),
        isRecording = true,
    )
    private var state by mutableStateOf(before)
    private val started = mutableListOf<TrackingMode>()
    private var finished = 0
    private var sosButtons = 0

    private fun show() = rule.setContent {
        // As in a preview, a plain area stands in for the map.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            TrekTalkTheme {
                TrekScreen(
                    state, isAllowed = true, isDenied = false,
                    sosButton = {
                        remember { sosButtons++ }
                        Text("SOS", it)
                    },
                    checkButton = {}, onAllow = {}, onSettings = {}, onFollowPhone = {},
                    onStart = { mode, _, _ -> started += mode }, onFinish = { finished++ },
                    onFinishInterrupted = { finished++ }, onCompany = { _, _ -> }, hasContact = true, onContact = {},
                )
            }
        }
    }

    private fun tap(text: String) = rule.onNodeWithText(text).performClick()

    @Test
    fun `the chosen mode is the one that starts`() {
        show()
        tap("Performance")
        rule.onNodeWithText("Performance").assertIsSelected()
        tap("Start trek")
        // Whether there is a squad to ask about is known one frame later.
        rule.waitForIdle()
        assertEquals(listOf(TrackingMode.Performance), started)
    }

    @Test
    fun `the start button does nothing while it fades out`() {
        show()
        tap("Start trek")
        rule.waitForIdle()
        assertEquals(1, started.size)
        rule.mainClock.autoAdvance = false
        state = recording
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        tap("Start trek")
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("Start trek").assertDoesNotExist()
        assertEquals(1, started.size)
    }

    @Test
    fun `finishing asks first`() {
        state = recording
        show()
        tap("Finish trek")
        assertEquals(0, finished)
        val answer = rule.onAllNodes(hasText("Finish trek") and hasClickAction()).onLast()
        // A second tap that follows at once is too early to count.
        answer.performClick()
        rule.waitForIdle()
        assertEquals(0, finished)
        rule.mainClock.advanceTimeBy(1_000)
        answer.performClick()
        rule.waitForIdle()
        assertEquals(1, finished)
        rule.onNodeWithText("Finish this trek?").assertDoesNotExist()
    }

    @Test
    fun `a trek cannot be finished during an SOS`() {
        state = recording.copy(isSosActive = true)
        show()
        rule.onNodeWithText("Finish trek").assertIsNotEnabled()
        rule.onNodeWithText("You can finish the trek when your SOS is over.").assertExists()
    }

    /** Otherwise a finger that holds it would lose it. */
    @Test
    fun `the SOS button stays the same one in every state`() {
        show()
        for (next in listOf(recording, recording.copy(isGpsOn = false), recording.copy(isRecording = false), before)) {
            state = next
            rule.waitForIdle()
        }
        assertEquals(1, sosButtons)
    }
}
