package com.trektalk.sos

import android.app.Application
import android.content.pm.ApplicationInfo
import androidx.activity.ComponentDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.components.HeldButton
import com.trektalk.sos.view.components.SAFE_AFTER_MILLIS
import com.trektalk.sos.view.components.SosHold
import com.trektalk.sos.view.screens.OwnActions
import com.trektalk.sos.view.screens.OwnSosScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val QUESTION = "Are you safe?"

/** An SOS never ends or starts without a clear answer. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class SosQuestionsTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf<SosState>(sent)
    private val done = mutableListOf<String>()

    @Composable
    private fun Page() = TrekTalkTheme {
        state.own?.let { own ->
            OwnSosScreen(
                state, own, mayLocate = true,
                OwnActions(
                    onCall = { done += "call" }, onText = {}, onTellSquads = {}, onAllowLocation = {},
                    onHide = { done += "hide" }, onEnd = { done += "end" },
                ),
            )
        }
    }

    private fun count(text: String) = rule.onAllNodes(hasText(text)).fetchSemanticsNodes().size
    private fun isAsked() = count(QUESTION) > 0
    private fun SemanticsNodeInteraction.press() = performSemanticsAction(SemanticsActions.OnClick)

    /** The page behind has a key with the same words, so the one of the sheet is the last. */
    private fun safeKeys() = rule.onAllNodes(hasText("I am safe"))

    private fun ask() {
        rule.waitForIdle()
        safeKeys()[0].press()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertTrue(isAsked())
        assertEquals(2, count("I am safe"))
    }

    private fun open() {
        rule.setContent { Page() }
        ask()
    }

    @Test
    fun `the SOS ends once, after the sheet is gone`() {
        open()
        rule.mainClock.autoAdvance = false
        safeKeys()[1].press()
        rule.mainClock.advanceTimeBy(200)
        assertEquals("the sheet still sinks", emptyList<String>(), done)
        safeKeys()[1].press()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertFalse(isAsked())
        assertEquals(listOf("end"), done)
    }

    @Test
    fun `keeping the SOS brings back the page with call 112`() {
        open()
        rule.onNodeWithText("Keep the SOS").press()
        rule.waitForIdle()
        assertFalse(isAsked())
        rule.onNodeWithText("Call 112").performClick()
        assertEquals(listOf("call"), done)
    }

    @Test
    fun `a tap beside the sheet keeps the SOS and the page`() {
        open()
        rule.onNodeWithContentDescription("Close sheet").press()
        rule.waitForIdle()
        assertFalse(isAsked())
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `the way back closes only the question`() {
        open()
        rule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        rule.waitForIdle()
        assertFalse(isAsked())
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `every answer says who is told`() {
        open()
        for ((next, text) in mapOf(
            sent to "This ends the SOS and tells your squad that it is over.",
            partlySent to "This ends the SOS and tells your squads that it is over.",
            onlyContact to "This ends the SOS. If you texted or called somebody, tell them that you are safe.",
        )) {
            state = next
            rule.waitForIdle()
            assertEquals(1, count(text))
        }
    }

    @Test
    fun `the question goes with its SOS`() {
        open()
        state = sent.copy(own = null)
        rule.waitForIdle()
        assertFalse(isAsked())
        state = sent
        rule.waitForIdle()
        assertFalse("a later SOS is not asked about", isAsked())
        ask()
        state = sent.copy(own = sent.own?.copy(sosId = 2))
        rule.waitForIdle()
        assertFalse("another SOS", isAsked())
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `an SOS that ends while the sheet sinks is not ended twice`() {
        open()
        rule.mainClock.autoAdvance = false
        safeKeys()[1].press()
        rule.mainClock.advanceTimeBy(200)
        state = sent.copy(own = null)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertFalse(isAsked())
        assertEquals(emptyList<String>(), done)
    }

    @Test
    fun `the question survives turning the phone`() {
        val phone = StateRestorationTester(rule)
        phone.setContent { Page() }
        ask()
        phone.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        assertTrue(isAsked())
        rule.mainClock.advanceTimeBy(1_000)
        safeKeys()[1].press()
        rule.waitForIdle()
        assertEquals(listOf("end"), done)
    }

    @Test
    fun `the finger that opened the question is not over the answer that ends the SOS`() = checkCorner()

    @Test
    fun `it is not over it from right to left either`() {
        // As in the app's manifest. Without it, windows of their own are never turned.
        RuntimeEnvironment.getApplication().applicationInfo.flags += ApplicationInfo.FLAG_SUPPORTS_RTL
        checkCorner(LayoutDirection.Rtl)
    }

    private fun checkCorner(direction: LayoutDirection = LayoutDirection.Ltr) {
        rule.setContent { CompositionLocalProvider(LocalLayoutDirection provides direction) { Page() } }
        ask()
        val places = safeKeys().fetchSemanticsNodes().map { Rect(it.positionOnScreen, it.boundsInRoot.size) }
        assertEquals("the page is turned", direction == LayoutDirection.Rtl, places[0].left < places[1].left)
        assertFalse("$places", places[0].overlaps(places[1]))
    }

    @Test
    fun `a second tap does not end the SOS, whatever the animation speed is`() {
        for (speed in listOf(0f, 1f)) {
            val scale = object : MotionDurationScale {
                override val scaleFactor = speed
            }
            done.clear()
            runComposeUiTest(effectContext = scale) {
                mainClock.autoAdvance = false
                setContent { Page() }
                mainClock.advanceTimeByFrame()
                val keys = onAllNodes(hasText("I am safe"))
                keys[0].press()
                advance(SAFE_AFTER_MILLIS - 200)
                keys[1].press()
                advance(100)
                assertEquals("speed $speed", emptyList<String>(), done)
                assertTrue(has(QUESTION))
                advance(700)
                keys[1].press()
                advance(1_000)
                assertEquals("speed $speed", listOf("end"), done)
                assertFalse(has(QUESTION))
            }
        }
    }

    /** In small steps, because the sheet is laid out only between them. */
    private fun ComposeUiTest.advance(millis: Long) = repeat((millis / 50).toInt()) {
        Snapshot.sendApplyNotifications()
        mainClock.advanceTimeBy(50)
        waitForIdle()
    }

    private fun ComposeUiTest.has(text: String) = onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    // The question for people who cannot hold the button

    private fun askToSend() {
        rule.setContent {
            TrekTalkTheme {
                HeldButton(SosHold(SosAudience.TrekSquad, 1), onSend = { done += "sent" }, onMessage = {})
            }
        }
        rule.onNodeWithContentDescription("SOS", substring = true).press()
        rule.waitForIdle()
        rule.onNodeWithText("Send an SOS?").assertExists()
    }

    @Test
    fun `an answer sends the SOS at once and only once`() {
        askToSend()
        rule.mainClock.autoAdvance = false
        val send = rule.onNodeWithText("Send SOS")
        send.press()
        assertEquals("it does not wait for the sheet", listOf("sent"), done)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(0, count("Send an SOS?"))
        assertEquals(listOf("sent"), done)
    }

    @Test
    fun `after cancel, a tap on the sinking sheet sends nothing`() {
        askToSend()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Cancel").press()
        rule.mainClock.advanceTimeBy(200)
        rule.onNodeWithText("Send SOS").press()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(0, count("Send an SOS?"))
        assertEquals(emptyList<String>(), done)
    }
}
