package com.trektalk.trek

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.push.PushState
import com.trektalk.shared.presentation.push.TestAlarm
import com.trektalk.trek.view.components.Check
import com.trektalk.trek.view.components.pushCheck
import com.trektalk.trek.view.screens.PrivacyScreen
import com.trektalk.trek.view.screens.TrekCheckScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Otherwise texts have no real width.
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class TrekCheckScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private var open by mutableIntStateOf(2)
    private val done = mutableListOf<String>()
    private val battery = Intent("battery")

    private fun show() = rule.setContent {
        TrekTalkTheme {
            TrekCheckScreen(
                listOf(
                    Check(R.string.check_battery_setting, open < 1, R.string.check_battery_setting_advice, battery),
                    Check(R.string.check_location, true, R.string.check_location_advice, Intent("location")),
                    Check(R.string.check_battery_level, open < 2, R.string.check_battery_level_advice, null),
                ),
                onSettings = { done += checkNotNull(it.action) },
            )
        }
    }

    private fun find(what: SemanticsMatcher) = rule.onNode(what).also {
        rule.onNode(hasScrollAction()).performScrollToNode(what)
        it.assertIsDisplayed()
    }

    private fun stateOf(title: String) =
        find(hasText(title)).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @Test
    fun `an open point leads to its settings, and a ready one is only named`() {
        show()
        find(hasText("1 of 3 ready"))
        assertEquals("To fix", stateOf("Battery setting"))
        assertEquals("To fix", stateOf("Battery level"))
        assertEquals("Ready", stateOf("Precise location"))
        find(hasContentDescription("Open settings: Battery setting")).performClick()
        // Nothing in Android's settings charges a battery.
        rule.onNode(hasContentDescription("Open settings: Battery level")).assertDoesNotExist()
        rule.onNode(hasContentDescription("Open settings: Precise location")).assertDoesNotExist()
        assertEquals(listOf("battery"), done)
        // It is in Profile, and once is enough.
        rule.onNode(hasText("Privacy")).assertDoesNotExist()
    }

    @Test
    fun `a point that was fixed moves to the ready ones`() {
        show()
        open = 0
        rule.waitForIdle()
        find(hasText("Ready to go"))
        assertEquals("Ready", stateOf("Battery setting"))
    }

    @Test
    fun `the page about privacy names everybody who gets something`() {
        rule.setContent { TrekTalkTheme { PrivacyScreen() } }
        rule.onNodeWithText("No account").assertIsDisplayed()
        for (title in listOf("On this phone", "What your squad sees", "On the server", "Map", "Deleting")) {
            find(hasText(title))
        }
        find(hasText("Google's notification service"))
    }

    @Test
    fun `the line about SOS says what is missing, and how to fix it`() {
        val settings = Intent("notifications")
        val expected = mapOf(
            PushState.NotAsked to "You will not notice an SOS while TrekTalk is closed. ",
            PushState.Refused to "You will not notice an SOS while TrekTalk is closed. ",
            PushState.SosOff to "A kind of SOS notification is switched off.",
            PushState.NoGoogle to
                "This phone cannot get an SOS while TrekTalk is closed. Keep it open or record a trek.",
            PushState.NotSetUp to "made without notifications",
            PushState.ServerMissing to "Our server does not send notifications yet.",
            PushState.Waiting to "not signed up yet",
        )
        val app = RuntimeEnvironment.getApplication()
        for ((state, text) in expected) {
            val check = checkNotNull(pushCheck(state, settings))
            assertFalse(check.isReady)
            assertTrue(state.name, text in app.getString(check.advice))
        }
        val withSettings = PushState.entries.filter { pushCheck(it, settings)?.settings != null }
        assertEquals(listOf(PushState.Refused, PushState.SosOff), withSettings)
        assertEquals(PushState.entries.toSet(), expected.keys + PushState.Ready + PushState.NoSquad)
        assertTrue(checkNotNull(pushCheck(PushState.Ready, settings)).isReady)
        assertNull(pushCheck(PushState.NoSquad, settings))
    }

    @Test
    fun `the question can be asked again, and a test says honestly how far it got`() {
        var test by mutableStateOf<TestAlarm?>(null)
        rule.setContent {
            TrekTalkTheme {
                TrekCheckScreen(
                    listOfNotNull(pushCheck(PushState.NotAsked, Intent())), onSettings = {},
                    onAsk = { done += "ask" }, test = test, onTest = { done += "test" },
                )
            }
        }
        find(hasText("Allow") and hasClickAction()).performClick()
        rule.onNodeWithText("Send a test alarm to this phone").assertDoesNotExist()
        test = TestAlarm.No
        rule.waitForIdle()
        find(hasText("Send a test alarm to this phone")).performClick()
        assertEquals(listOf("ask", "test"), done)
        for ((result, text) in mapOf(
            TestAlarm.Sent to "The server has it.", TestAlarm.TooMany to "Wait 10 minutes.",
            TestAlarm.NoConnection to "There is no connection.", TestAlarm.NoAddress to "did not know this phone",
            TestAlarm.Failed to "Try again later.",
        )) {
            test = result
            rule.waitForIdle()
            find(hasText(text, substring = true))
        }
    }
}
