package com.trektalk.sos

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.activity.ComponentDialog
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.sos.ContactText
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.presentation.sos.SosState
import com.trektalk.sos.view.components.SosBars
import com.trektalk.sos.view.components.offersText
import com.trektalk.sos.view.components.toLines
import com.trektalk.sos.view.screens.AlertPage
import com.trektalk.sos.view.screens.AlertScreen
import com.trektalk.sos.view.screens.OwnActions
import com.trektalk.sos.view.screens.OwnSosPage
import com.trektalk.sos.view.screens.rememberLocationQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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
            val actions = OwnActions(
                onCall = { done += "call" }, onText = { done += "text" }, onTellSquads = { done += "tell" },
                onAllowLocation = {}, onHide = {}, onEnd = {}, onTextTo = { done += "text $it" },
            )
            OwnSosPage(own, checkNotNull(own.own), mayLocate, actions)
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
        notSent, stillNotSent, sent, answered, noSquad, answeredBy("Meera", LONG_NAME, null),
        notSent.copy(whereabouts = notSent.whereabouts.copy(position = null)),
        partlySent, sentToAll, sentToNone, onlyContact, onlyContactNoNumber, onlyContact.copy(squadCount = 0),
    ) + texts.flatMap { text ->
        listOf(notSent, stillNotSent, sent, noSquad, noSquad.copy(squadCount = 2), onlyContact).map { it.texted(text) }
    }

    private val alertStates = listOf(
        alert, seen, old, ended, withoutPlace, withoutPlace.copy(seen = true), alert.copy(name = LONG_NAME),
    )

    @Test
    fun `Allow opens the settings when Android asks no more, but not right after a refusal`() {
        val app = RuntimeEnvironment.getApplication()
        val asked = mutableListOf<Int>()
        // Stands for Android's own question.
        val android = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
                ) {
                    asked += requestCode
                }
            }
        }
        var ask = {}
        var answers = 0
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                ask = rememberLocationQuestion { answers++ }
            }
        }
        fun refuse(mayAskAgain: Boolean) {
            rule.runOnIdle { ask() }
            shadowOf(app.packageManager)
                .setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION, mayAskAgain)
            rule.runOnIdle {
                android.activityResultRegistry.dispatchResult(asked.last(), emptyMap<String, Boolean>())
            }
            rule.waitForIdle()
        }
        refuse(mayAskAgain = true)
        assertNull("the first refusal", shadowOf(app).nextStartedActivity)
        refuse(mayAskAgain = false)
        assertNull("the last refusal", shadowOf(app).nextStartedActivity)
        refuse(mayAskAgain = false)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, shadowOf(app).nextStartedActivity?.action)
        assertEquals(3, answers)
    }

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
    fun `with several contacts each is listed, and only who has not got it can be texted by hand`() {
        val contacts = listOf(SosContact("111", "Mum"), SosContact("222"), SosContact("333", "Ravi"))
        val statuses = listOf(TextStatus.Sent(NOW, hasPosition = true), TextStatus.Trying, TextStatus.Failed)
        own = onlyContact.copy(
            contacts = contacts, texts = contacts.zip(statuses, ::ContactText), text = statuses[0],
            emergencyNumber = "111",
        )
        showOwn()
        for (word in listOf("Mum", "Sent", "Sending", "Not sent", "Text sent to 1 of 3 contacts")) {
            rule.onNodeWithText(word, substring = false).assertExists()
        }
        rule.onNodeWithText("Text my emergency contact").assertDoesNotExist()
        rule.onNodeWithText("Text Mum yourself").assertDoesNotExist()
        rule.onNodeWithText("Text Ravi yourself").performScrollTo().performClick()
        assertEquals(listOf("text 333"), done)
        rule.onNodeWithText("Call 112").assertIsDisplayed()
    }

    @Test
    fun `how far the SOS got is read out at once`() {
        showOwn()
        val isReadOut = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive)
        for ((state, text) in mapOf(
            notSent to "NOT SENT, still trying",
            sent to "Sent. Nobody has answered yet",
            answered to "Meera has seen it",
            onlyContact to "Your text is ready to send",
            partlySent to "Sent to 2 of 3 squads",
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

        own = partlySent
        assertTrue(isThere("Sent to 2 of 3 squads"))
        assertFalse("not all have it", isThere("Sent. Nobody has answered yet"))
        assertFalse(isThere("Last sent"))

        own = sentToNone
        assertFalse(isThere("Sent"))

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

    @Test
    fun `every squad says how far the SOS got there`() {
        showOwn()
        own = partlySent
        rule.waitForIdle()
        fun row(people: String, state: String) =
            rule.onNode(hasText(people, substring = true) and hasText(state)).assertExists()
        row("Ravi, Noor", "Seen by Ravi")
        row("Tenzin, Dev", "Sent, nobody has answered")
        row("Sam", "NOT SENT, still trying")
        own = sentToNone
        rule.waitForIdle()
        row("Squad 2", "NOT SENT, still trying")
        own = sentToAll
        assertTrue(isThere("Sent. Nobody has answered yet"))
        assertFalse(isThere("NOT SENT"))
        own = sent
        assertFalse("one squad needs no list", isThere("Sent, nobody has answered"))
    }

    @Test
    fun `on a trek with only me, the text comes first and no squad is promised`() {
        showOwn()
        own = onlyContact
        for (text in listOf(
            "Your text is ready to send", "You are trekking alone, so no squad gets this SOS.", "98765 43210",
            "TrekTalk cannot see whether the text was sent.", "This does not replace emergency services.",
        )) {
            assertTrue(text, isThere(text))
        }
        for (text in listOf("NOT SENT", "Nobody will receive this", "Last sent")) assertFalse(text, isThere(text))
        assertTrue(placeOf("Text my emergency contact").height > placeOf("Call 112").height)
        rule.onNodeWithText("Also tell my squads").performClick()
        assertEquals(listOf("tell"), done)
        own = onlyContact.copy(squadCount = 0)
        assertFalse(isThere("Also tell"))
    }

    @Test
    fun `after leaving the squad that got it, the others can be told`() {
        showOwn()
        own = noSquad
        assertTrue(isThere("You are not in a squad"))
        assertFalse(isThere("Also tell"))
        own = noSquad.copy(squadCount = 2)
        assertTrue(isThere("You left the squad that got it"))
        rule.onNodeWithText("Also tell my squads").performClick()
        assertEquals(listOf("tell"), done)
    }

    @Test
    fun `the page says what became of the text, and offers the button when it may be needed`() {
        showOwn()
        val key = "Text my emergency contact"
        fun check(status: TextStatus, words: String, hasKey: Boolean) {
            for (state in listOf(sent, noSquad, onlyContact)) {
                own = state.texted(status)
                assertTrue("$words: $state", isThere(words))
                assertEquals("$status: $state", hasKey, isThere(key))
                assertTrue("the number may be wrong", isThere("98765 43210"))
                for (wrong in listOf("Your text is ready", "press send", "Nobody will receive", "cannot see whether")) {
                    assertFalse("$wrong, although $status", isThere(wrong))
                }
            }
        }
        check(TextStatus.Sending(), "Texting your emergency contact…", hasKey = false)
        check(TextStatus.Sending(isSlow = true), "Texting your emergency contact…", hasKey = true)
        check(TextStatus.Trying, "Text not sent, still trying", hasKey = true)
        check(TextStatus.Failed, "Text not sent", hasKey = true)
        assertFalse("nobody tries any more", isThere("still trying"))
        check(TextStatus.Unknown, "TrekTalk does not know if your text was sent", hasKey = true)
        check(TextStatus.Sent(NOW, hasPosition = false), "without your position", hasKey = true)
        check(TextStatus.Sent(NOW, hasPosition = true), "Text sent to your emergency contact at", hasKey = false)
    }

    @Test
    fun `the line about the text is read out, but does not talk over the squads`() {
        showOwn()
        own = notSent.texted(TextStatus.Trying)
        rule.waitForIdle()
        fun mode(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsProperties.LiveRegion]
        assertEquals(LiveRegionMode.Polite, mode("Text not sent, still trying"))
        assertEquals(LiveRegionMode.Assertive, mode("NOT SENT, still trying"))
        own = onlyContact.texted(TextStatus.Trying)
        rule.waitForIdle()
        assertEquals(LiveRegionMode.Assertive, mode("Text not sent, still trying"))
    }

    @Test
    fun `no other key comes under the finger when the text changes`() {
        showOwn()
        for (state in listOf(notSent, stillNotSent, noSquad.copy(squadCount = 2), onlyContact)) {
            for (before in texts.map(state::texted).filter { it.offersText }) {
                own = before
                val pressed = placeOf("Text my emergency contact")
                for (after in texts) {
                    own = state.texted(after)
                    rule.waitForIdle()
                    for (key in listOf("Call 112", "Also tell my squads", "I am safe", "Back to the app")) {
                        if (isThere(key)) assertFalse("$key, $after", placeOf(key).overlaps(pressed))
                    }
                }
            }
        }
    }

    @Test
    fun `call 112 is the largest button as long as nobody got the SOS`() {
        showOwn()
        for (text in texts.filter { it !is TextStatus.Sent }) {
            for (state in listOf(stillNotSent, noSquad, onlyContact)) {
                own = state.texted(text)
                val call = placeOf("Call 112").height
                if (isThere("Text my emergency contact")) {
                    assertTrue("$text", call > placeOf("Text my emergency contact").height)
                }
            }
        }
    }

    @Test
    fun `without a saved number, call 112 is the largest button`() {
        showOwn()
        own = onlyContactNoNumber
        assertTrue(placeOf("Call 112").height > placeOf("Text my emergency contact").height)
        assertTrue(isThere("No number is saved"))
        rule.onNodeWithText("Text my emergency contact").performClick()
        assertEquals(listOf("text"), done)
    }

    @Test
    fun `a key that grows or goes never brings call 112 under the finger`() {
        showOwn()
        val text = placeOf("Text my emergency contact")
        own = stillNotSent
        assertTrue("it has grown", placeOf("Call 112").height > text.height)
        assertFalse(placeOf("Call 112").overlaps(text))
        own = onlyContact
        val tell = placeOf("Also tell my squads")
        own = notSent
        for (key in listOf("Call 112", "Text my emergency contact")) assertFalse(key, placeOf(key).overlaps(tell))
    }

    @Test
    fun `a bar never says sent if only some squads have it`() {
        var state by mutableStateOf(partlySent)
        rule.setContent { TrekTalkTheme { SosBars(state.toLines(), {}, {}, {}) } }
        assertTrue(isThere("Your SOS: Sent to 2 of 3 squads. Seen by Ravi"))
        state = sentToNone
        assertTrue(isThere("Your SOS: NOT SENT, still trying"))
        state = onlyContact
        assertTrue(isThere("Your SOS: No squad gets it. Text your emergency contact"))
        state = noSquad
        assertTrue(isThere("Your SOS: Nobody receives it"))
        state = noSquad.texted(TextStatus.Trying)
        assertTrue(isThere("Your SOS: Text not sent, still trying"))
        state = onlyContact.texted(TextStatus.Sending())
        assertTrue(isThere("Your SOS: Texting your emergency contact…"))
        state = sentToAll
        assertTrue(isThere("Your SOS: Sent. Nobody has answered yet"))
        state = answered
        assertTrue(isThere("Your SOS: Meera has seen it"))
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
                    OwnSosPage(own, checkNotNull(own.own), mayLocate, noActions)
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
            val text = "Text my emergency contact".takeIf { state.offersText }
            for (key in listOfNotNull(text, "Back to the app", "I am safe")) assertTrue("$key: $state", isThere(key))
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

    @Test
    fun `bars wait for the finger on SOS, but the alarm of somebody else does not`() {
        var state by mutableStateOf(watching)
        rule.setContent {
            TrekTalkTheme {
                SosBars(state.toLines(), {}, {}, {})
                // As in the overlay of the app.
                state.shownAlert?.let { AlertScreen(state, it, onSeen = {}, onHide = {}, onShowMap = {}) }
            }
        }
        SosTouch.began()
        try {
            state = watching.copy(alerts = listOf(seen))
            assertFalse("a bar came", isThere("Meera needs help"))
            state = watching.copy(alerts = listOf(seen, alert.copy(sosId = 2, name = "Ravi")))
            assertTrue("the alarm waits", isThere("Ravi"))
            state = watching.copy(alerts = listOf(seen))
        } finally {
            SosTouch.ended()
        }
        assertTrue("it came at once", isThere("Meera needs help"))
        SosTouch.began()
        try {
            state = watching
            assertTrue("a bar went", isThere("Meera needs help"))
        } finally {
            SosTouch.ended()
        }
        assertFalse(isThere("Meera needs help"))
    }
}
