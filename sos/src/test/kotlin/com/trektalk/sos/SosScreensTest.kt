package com.trektalk.sos

import android.app.Application
import androidx.activity.ComponentDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.toLines
import com.trektalk.sos.view.screens.AlertPage
import com.trektalk.sos.view.screens.AlertScreen
import com.trektalk.sos.view.screens.OwnSosPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** What must stay true about the SOS screens, whatever they look like. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xhdpi")
class SosScreensTest {
    @get:Rule
    val rule = createComposeRule()

    private var own by mutableStateOf(notSent)
    private var mayLocate by mutableStateOf(true)
    private var alertState by mutableStateOf(watching)
    private var shown by mutableStateOf(alert)
    private val done = mutableListOf<String>()

    private fun showOwn() = rule.setContent {
        TrekTalkTheme {
            OwnSosPage(
                own, checkNotNull(own.own), mayLocate, onCall = { done += "call" }, onText = { done += "text" },
                onAllowLocation = {}, onHide = {}, onEnd = {},
            )
        }
    }

    private fun showAlert() = rule.setContent {
        TrekTalkTheme { AlertPage(alertState, shown, onSeen = { done += "seen" }, onHide = {}, onShowMap = {}) }
    }

    private fun placeOf(text: String): Rect {
        rule.waitForIdle()
        return rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    }

    private fun isThere(text: String): Boolean {
        rule.waitForIdle()
        return rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun lowestButton(): String {
        rule.waitForIdle()
        val buttons = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
        return buttons.maxBy { it.boundsInRoot.bottom }.config[SemanticsProperties.Text].joinToString { it.text }
    }

    private val ownStates: List<SosState> = listOf(
        notSent, stillNotSent, sent, answered, noSquad, sent.copy(answers = answers("Meera", LONG_NAME, null)),
        notSent.copy(whereabouts = notSent.whereabouts.copy(position = null)),
    )

    private val alertStates = listOf(
        alert, seen, old, ended, withoutPlace, withoutPlace.copy(seen = true), alert.copy(name = LONG_NAME),
    )

    @Test
    fun `call 112 keeps its lower edge during the own SOS`() {
        showOwn()
        val bottom = placeOf("Call 112").bottom
        for (state in ownStates) {
            for (allowed in listOf(true, false)) {
                own = state
                mayLocate = allowed
                assertEquals("$state, location allowed: $allowed", bottom, placeOf("Call 112").bottom, 0.5f)
            }
        }
    }

    @Test
    fun `call 112 is the last thing to press on an alert and keeps its lower edge`() {
        showAlert()
        val bottom = placeOf("Call 112").bottom
        for (state in alertStates) {
            shown = state
            assertEquals("$state", "Call 112", lowestButton())
            assertEquals("$state", bottom, placeOf("Call 112").bottom, 0.5f)
        }
    }

    @Test
    fun `an alert that was not seen cannot be closed`() {
        var closed = 0
        rule.setContent {
            TrekTalkTheme { AlertScreen(alertState, shown, onSeen = {}, onHide = { closed++ }, onShowMap = {}) }
        }
        fun goBack() = rule.runOnUiThread {
            (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        }
        rule.waitForIdle()
        goBack()
        rule.waitForIdle()
        assertEquals("not seen", 0, closed)
        assertTrue(isThere("Meera"))
        assertFalse(isThere("Back to the app"))
        shown = seen
        rule.waitForIdle()
        goBack()
        rule.waitForIdle()
        assertEquals("seen", 1, closed)
    }

    @Test
    fun `how far the SOS got is read out at once`() {
        showOwn()
        val isReadOut = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive)
        for ((state, text) in mapOf(
            notSent to "NOT SENT, still trying",
            sent to "Sent. Nobody has answered yet",
            answered to "Meera has seen it",
            noSquad to "Nobody will receive this. You are not in a squad.",
        )) {
            own = state
            rule.waitForIdle()
            rule.onNodeWithText(text).assert(isReadOut)
        }
        // An age changes every minute and would talk over everything else.
        val others = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        assertEquals(1, others.fetchSemanticsNodes().size)
    }

    @Test
    fun `it never says more than is known`() {
        showOwn()
        own = notSent
        assertTrue(isThere("NOT SENT, still trying"))
        assertFalse(isThere("Last sent"))
        assertFalse(isThere("has seen it"))

        own = sent.copy(roomId = "another squad")
        assertTrue("sent to a squad that was left", isThere("NOT SENT, still trying"))
        assertFalse(isThere("Last sent"))

        own = sent
        assertTrue(isThere("Sent. Nobody has answered yet"))
        assertTrue(isThere("Last sent"))
        assertFalse(isThere("has seen it"))
        assertFalse(isThere("NOT SENT"))

        own = answered
        assertTrue(isThere("Meera has seen it"))
        assertFalse(isThere("Nobody has answered"))

        own = noSquad
        assertTrue(isThere("Nobody will receive this"))
        assertFalse(isThere("still trying"))
        assertTrue(isThere("This does not replace emergency services."))
    }

    @Test
    fun `an alert says whose it is and how old everything is`() {
        showAlert()
        fun says(alert: SosAlert, vararg texts: String) {
            shown = alert
            for (text in texts) assertTrue("$text in $alert", isThere(text))
        }
        says(alert, "Meera needs help", "2.1 km", "41%", "just now")
        says(old, "Old SOS from Meera", "1 h ago", "9%")
        says(ended, "Meera is safe. The SOS is over.")
        says(alert.copy(name = null), "Someone needs help")
        says(withoutPlace, "Their position is not known.")
        assertFalse(isThere("km"))
    }

    @Test
    fun `the keys do what they say`() {
        showOwn()
        rule.onNodeWithText("Call 112").performClick()
        rule.onNodeWithText("Text my emergency contact").performClick()
        assertEquals(listOf("call", "text"), done)
    }

    // The same in windows with little room.

    @Test
    @Config(qualifiers = "w360dp-h560dp-xhdpi")
    fun `call 112 keeps its place on a small phone`() = checkCallStaysInSight()

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `call 112 keeps its place on a phone on its side`() = checkCallStaysInSight()

    @Test
    @Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 2f)
    fun `call 112 keeps its place with very large text`() = checkCallStaysInSight()

    @Test
    @Config(qualifiers = "w640dp-h320dp-land-xhdpi", fontScale = 2f)
    fun `call 112 keeps its place on a phone on its side with very large text`() = checkCallStaysInSight()

    private fun checkCallStaysInSight() {
        var isOwn by mutableStateOf(true)
        rule.setContent {
            TrekTalkTheme {
                if (isOwn) {
                    OwnSosPage(own, checkNotNull(own.own), mayLocate, {}, {}, {}, {}, {})
                } else {
                    AlertPage(alertState, shown, onSeen = {}, onHide = {}, onShowMap = {})
                }
            }
        }
        val window = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val bottom = placeOf("Call 112").bottom
        fun check(state: Any) {
            val call = placeOf("Call 112")
            assertEquals("$state", bottom, call.bottom, 0.5f)
            assertTrue("$call is in sight during $state", call.top >= 0 && call.bottom <= window.bottom)
            // What is cut off by the window would be lower than this.
            assertTrue("all of it", with(rule.density) { call.height.toDp() } >= 56.dp)
        }
        for (state in ownStates) {
            own = state
            check(state)
            // Nothing gets lost where there is little room.
            for (key in listOf("Text my emergency contact", "Back to the app", "I am safe")) assertTrue(isThere(key))
        }
        isOwn = false
        for (state in alertStates) {
            shown = state
            check(state)
        }
    }

    @Test
    fun `a second tap on I have seen this cannot open the dialler`() {
        showAlert()
        val pressed = placeOf("I have seen this")
        for (after in listOf(seen, withoutPlace.copy(seen = true), ended)) {
            shown = after
            assertFalse("$after", placeOf("Call 112").overlaps(pressed))
        }
    }

    @Test
    fun `a direction is shown only if both places are known and apart`() {
        showAlert()
        assertTrue(isThere("north-east of you"))
        shown = alert.copy(latitude = here.latitude + 0.0001, longitude = here.longitude)
        assertFalse("11 m away", isThere("of you"))
        assertTrue(isThere("11 m from you"))
        shown = alert
        alertState = watching.copy(whereabouts = watching.whereabouts.copy(position = null))
        assertFalse("own place not known", isThere("of you"))
        assertTrue(isThere("Position updated"))
        alertState = watching
        shown = withoutPlace
        assertFalse("their place not known", isThere("of you"))
    }

    @Test
    fun `the age of both places stands beside the direction`() {
        showAlert()
        shown = old
        alertState = watching.withOldPlace()
        rule.waitForIdle()
        rule.onNode(hasText("north-east of you") and hasText("1 h ago")).assertExists()
        assertTrue(isThere("Your own position is from 3 h ago"))
    }

    @Test
    fun `only a bar that is old or over can be closed`() {
        var alerts by mutableStateOf(listOf(seen))
        val opened = mutableListOf<SosAlert>()
        rule.setContent {
            TrekTalkTheme {
                SosBars(watching.copy(alerts = alerts).toLines(), {}, onOpen = { opened += it }, {})
            }
        }
        assertFalse(isThere("Close"))
        rule.onNodeWithText("Meera needs help").performClick()
        assertEquals(listOf(seen), opened)
        alerts = listOf(old)
        assertTrue(isThere("Close"))
        alerts = listOf(ended)
        assertTrue(isThere("Close"))
    }
}
