package com.trektalk.design.components

import android.app.Application
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.TrekTalkTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.annotation.Config

/** Sheets with an SOS button above them follow the same rules as all others. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class PageSheetTest(private val hasSos: Boolean) {
    @get:Rule
    val rule = createComposeRule()

    private val done = mutableListOf<String>()
    private var isOpen by mutableStateOf(true)
    private var isKept = false
    private var touches = 0
    private var back: OnBackPressedDispatcher? = null

    @After
    fun lift() {
        while (SosTouch.isHeld) SosTouch.ended()
    }

    private fun show() {
        rule.setContent {
            TrekTalkTheme {
                if (isOpen) {
                    PageSheet(
                        "Question",
                        onClose = {
                            done += "closed"
                            if (!isKept) isOpen = false
                        },
                        sosButton = if (hasSos) ({ Box(it.size(104.dp, 56.dp)) }) else null,
                    ) { close -> Answers(close) }
                }
            }
        }
        rule.waitForIdle()
    }

    @Composable
    private fun Answers(close: (then: () -> Unit) -> Unit) {
        val message = LocalSheetMessage.current
        back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        PillButton("Yes", { close { done += "yes" } })
        PillButton("No", { close { done += "no" } })
        PillButton("Say", { message?.invoke("Hold longer") })
        Box(
            Modifier.size(100.dp).testTag("SOS").pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    touches++
                }
            },
        )
    }

    private fun tap(text: String) = rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    /** The sheet is on its way down after this. */
    private fun sinkHalf() {
        rule.mainClock.autoAdvance = false
        tap("Yes")
        rule.mainClock.advanceTimeBy(200)
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `the sheet sinks first and then does what was chosen`() {
        show()
        tap("Yes")
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
        rule.onNodeWithText("Question").assertDoesNotExist()
    }

    @Test
    fun `a tap beside the sinking sheet does not take the answer back`() {
        show()
        sinkHalf()
        rule.onNodeWithContentDescription("Close sheet").performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
    }

    @Test
    fun `the way back during the sinking does not take the answer back`() {
        show()
        sinkHalf()
        rule.runOnUiThread { back?.onBackPressed() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
    }

    @Test
    fun `a second answer is ignored`() {
        show()
        sinkHalf()
        tap("No")
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
    }

    @Test
    fun `a finger on the sinking sheet reaches the button and does not stop the sheet`() {
        show()
        sinkHalf()
        rule.onNodeWithTag("SOS").performTouchInput { down(Offset(20f, 5f)) }
        assertEquals(1, touches)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
    }

    @Test
    fun `a sheet that is kept comes back, and never stays invisible`() {
        isKept = true
        show()
        val place = rule.onNodeWithText("Question").getBoundsInRoot()
        tap("Yes")
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals(place, rule.onNodeWithText("Question").getBoundsInRoot())
        tap("No")
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes", "closed", "no"), done)
    }

    @Test
    fun `it can still be dragged down`() {
        show()
        rule.onNodeWithText("Question").performTouchInput { swipeDown(endY = 2_000f) }
        rule.waitForIdle()
        assertEquals(listOf("closed"), done)
    }

    @Test
    fun `nothing closes while the SOS button is held`() {
        show()
        SosTouch.began()
        tap("Yes")
        rule.waitForIdle()
        assertEquals(emptyList<String>(), done)
        rule.onNodeWithText("Question").assertIsDisplayed()
        SosTouch.ended()
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
    }

    @Test
    fun `a sheet whose SOS button is touched while it sinks waits for the finger`() {
        show()
        sinkHalf()
        SosTouch.began()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(emptyList<String>(), done)
        SosTouch.ended()
        rule.waitForIdle()
        assertEquals(listOf("closed", "yes"), done)
    }

    @Test
    fun `a message is shown in the sheet for a while and moves nothing`() {
        show()
        val place = rule.onNodeWithTag("SOS").getBoundsInRoot()
        rule.mainClock.autoAdvance = false
        tap("Say")
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithText("Hold longer").assertIsDisplayed()
        assertEquals(place, rule.onNodeWithTag("SOS").getBoundsInRoot())
        rule.mainClock.advanceTimeBy(6_000)
        rule.onNodeWithText("Hold longer").assertDoesNotExist()
    }

    @Test
    fun `a tap on a message only takes the message away`() {
        var below = 0
        rule.setContent {
            TrekTalkTheme {
                SheetWithMessages {
                    val message = LocalSheetMessage.current
                    LaunchedEffect(Unit) { message?.invoke("Hold longer") }
                    Box(Modifier.size(300.dp).clickable { below++ })
                }
            }
        }
        rule.onNodeWithText("Hold longer").performTouchInput { click() }
        rule.onNodeWithText("Hold longer").assertDoesNotExist()
        assertEquals(0, below)
    }

    @Test
    fun `values stand still while the SOS button is held`() {
        var value by mutableStateOf("old")
        rule.setContent { BasicText(keptDuringSos(value)) }
        SosTouch.began()
        value = "new"
        rule.onNodeWithText("old").assertExists()
        SosTouch.ended()
        rule.onNodeWithText("new").assertExists()
    }

    companion object {
        @JvmStatic
        @Parameters(name = "SOS button: {0}")
        fun kinds() = listOf(false, true)
    }
}
