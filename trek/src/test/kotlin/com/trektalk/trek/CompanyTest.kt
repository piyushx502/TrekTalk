package com.trektalk.trek

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.SosTouch
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackStats
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.trek.Company
import com.trektalk.shared.presentation.trek.TrekState
import com.trektalk.trek.view.screens.TrekScreen
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal fun squad(id: String, name: String, people: Int, color: Int = 0) = SquadSummary(
    id, Invite.create(), SquadLook(name, color), LinkState.Connected, Role.Member,
    List(people - 1) {
        Member(id, "$id$it", it.toLong(), "Person $it", Role.Member, null, if (it % 2 == 0) 0 else null)
    },
)

internal fun company(chosen: TrekCompany?) = Company(
    listOf(squad("1", "Sahyadri group", 6), squad("2", "Family", 4, 1), squad("3", "Sunday walkers", 9, 2)), chosen,
)

/** Who comes along: before a trek, and while it is recorded. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class CompanyTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(TrekState(whereabouts = Whereabouts(0), company = company(null)))
    private var hasContact by mutableStateOf(true)
    private var mayStart = true
    private val done = mutableListOf<String>()
    private val family = TrekCompany.OneSquad("2")

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            TrekTalkTheme {
                TrekScreen(
                    state, isAllowed = true, isDenied = false, sosButton = { Text("SOS", it) }, checkButton = {},
                    onAllow = {}, onSettings = {}, onFollowPhone = {},
                    onStart = { _, company, _ -> done += "start ${company.short()}" }, onFinish = {},
                    onFinishInterrupted = {}, onCompany = { company, _ -> done += "change ${company.short()}" },
                    hasContact = hasContact,
                    onContact = {
                        done += "number $it"
                        hasContact = true
                    },
                    mayStart = { mayStart }, background = Dispatchers.Unconfined,
                )
            }
        }
    }

    private fun TrekCompany.short() = if (this is TrekCompany.OneSquad) roomId else "alone"

    private fun recording(chosen: TrekCompany?, isLost: Boolean = false) = state.copy(
        current = TrekView(Trek(1, 0, null, TrackingMode.Endurance), emptyList(), TrackStats(0.0, 0.0)),
        isRecording = true, company = company(chosen).copy(isLost = isLost),
    )

    private fun tap(text: String) {
        rule.onNodeWithText(text).performScrollTo().performClick()
        rule.waitForIdle()
    }

    /** The key on the screen and the pill in the sheet have the same words. */
    private fun press() = rule.onNodeWithText("Start trek").performClick()
    private fun confirm() {
        rule.onAllNodes(hasText("Start trek"))[1].performScrollTo().performClick()
        rule.waitForIdle()
    }

    @Test
    fun `the squad of the last trek is ticked, and a second tap starts`() {
        state = state.copy(company = state.company.copy(last = family))
        show()
        press()
        rule.onNodeWithText("Family").assertIsSelected()
        assertTrue("no trek before the answer", done.isEmpty())
        confirm()
        assertEquals(listOf("start 2"), done)
    }

    @Test
    fun `the SOS button is at the top while the question is open, and nothing covers it`() {
        show()
        press()
        rule.waitForIdle()
        val button = rule.onAllNodesWithText("SOS").onLast().getBoundsInRoot()
        assertEquals(16.dp, button.top)
        // The one of this test is narrower than the real one.
        assertEquals(411.dp - 16.dp, button.right)
        val title = rule.onNodeWithText("Who are you trekking with?").getBoundsInRoot()
        assertTrue(title.top >= button.top + TouchSize.sosHeight)
    }

    @Test
    fun `another squad can be ticked`() {
        show()
        press()
        tap("Sunday walkers")
        confirm()
        assertEquals(listOf("start 3"), done)
    }

    @Test
    fun `only me without a number asks for one, and it can be skipped`() {
        hasContact = false
        show()
        press()
        tap("Only me")
        confirm()
        assertTrue(done.isEmpty())
        rule.onNodeWithText("Save and start trek").assertIsNotEnabled()
        tap("Skip and start without one")
        assertEquals(listOf("start alone"), done)
        press()
        tap("Only me")
        confirm()
        rule.onNodeWithContentDescription("Phone number").performTextInput("98a765")
        tap("Save and start trek")
        assertEquals(listOf("start alone", "number 98765", "start alone"), done)
    }

    @Test
    fun `without any squad there is no question`() {
        state = state.copy(company = Company())
        show()
        press()
        rule.waitForIdle()
        assertEquals(listOf("start alone"), done)
    }

    @Test
    fun `nobody treks alone only because the squads are not read yet`() {
        state = state.copy(company = Company(isKnown = false))
        show()
        press()
        rule.waitForIdle()
        assertTrue(done.isEmpty())
        state = state.copy(company = company(null))
        rule.waitForIdle()
        rule.onNodeWithText("Who are you trekking with?").assertExists()
    }

    @Test
    fun `with location off nothing is asked`() {
        mayStart = false
        show()
        press()
        rule.onNodeWithText("Who are you trekking with?").assertDoesNotExist()
        assertTrue(done.isEmpty())
    }

    @Test
    fun `an interrupted trek goes on without a question`() {
        state = recording(family).copy(isRecording = false)
        show()
        rule.onNodeWithText("Continue").performClick()
        assertEquals(listOf("start 2"), done)
    }

    @Test
    fun `an interrupted trek that has no squad yet asks for one`() {
        state = recording(null).copy(isRecording = false)
        show()
        rule.onNodeWithText("Continue").performClick()
        rule.waitForIdle()
        assertTrue(done.isEmpty())
        tap("Family")
        rule.onNodeWithText("Start trek").assertDoesNotExist()
        rule.onAllNodes(hasText("Continue"))[1].performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(listOf("start 2"), done)
    }

    @Test
    fun `an interrupted trek goes on as soon as its squad is read`() {
        state = recording(null).copy(isRecording = false, company = Company(isKnown = false))
        show()
        rule.onNodeWithText("Continue").performClick()
        rule.waitForIdle()
        assertTrue(done.isEmpty())
        state = state.copy(company = company(family))
        rule.waitForIdle()
        assertEquals(listOf("start 2"), done)
        rule.onNodeWithText("Who are you trekking with?").assertDoesNotExist()
    }

    @Test
    fun `no trek starts by itself when the last squad is gone while the question is open`() {
        show()
        press()
        rule.waitForIdle()
        state = state.copy(company = Company())
        rule.waitForIdle()
        rule.onNodeWithText("Who are you trekking with?").assertDoesNotExist()
        assertTrue(done.isEmpty())
    }

    @Test
    fun `no interrupted trek goes on by itself when the last squad is gone while the question is open`() {
        state = recording(null).copy(isRecording = false)
        show()
        rule.onNodeWithText("Continue").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Who are you trekking with?").assertExists()
        state = state.copy(company = Company())
        rule.waitForIdle()
        rule.onNodeWithText("Who are you trekking with?").assertDoesNotExist()
        assertTrue(done.isEmpty())
    }

    @Test
    fun `the question stays while SOS is held, also when the last squad is gone`() {
        show()
        press()
        rule.waitForIdle()
        SosTouch.began()
        try {
            state = state.copy(company = Company())
            rule.waitForIdle()
            rule.onNodeWithText("Who are you trekking with?").assertExists()
        } finally {
            SosTouch.ended()
        }
        rule.waitForIdle()
        rule.onNodeWithText("Who are you trekking with?").assertDoesNotExist()
        assertTrue(done.isEmpty())
    }

    @Test
    fun `the squad is changed after a question`() {
        state = recording(family)
        show()
        rule.onNodeWithContentDescription("Trekking with: Family. Change").performClick()
        rule.onNodeWithText("Change squad").assertIsNotEnabled()
        tap("Sahyadri group")
        rule.onNodeWithText("Change to Sahyadri group?").assertExists()
        rule.onNodeWithText(
            "From now on, Sahyadri group gets your position, your talk and your SOS. Family no longer does. " +
                "Only the people with a tick are asked to come.",
        ).assertExists()
        assertTrue(done.isEmpty())
        tap("Change squad")
        assertEquals(listOf("change 1"), done)
    }

    @Test
    fun `during an SOS the squad cannot be changed, and an open question closes`() {
        state = recording(family)
        show()
        rule.onNodeWithContentDescription("Trekking with: Family. Change").performClick()
        rule.onNodeWithText("Change squad").assertExists()
        state = state.copy(isSosActive = true)
        rule.waitForIdle()
        rule.onNodeWithText("Change squad").assertDoesNotExist()
        rule.onNodeWithContentDescription("Trekking with: Family").assertIsNotEnabled()
    }

    @Test
    fun `somebody who is no longer in the squad of the trek is asked at once`() {
        state = recording(family)
        show()
        state = recording(null, isLost = true)
        rule.waitForIdle()
        rule.onNodeWithText("You are no longer in the squad of this trek", substring = true).assertExists()
        tap("Choose")
        assertEquals(listOf("change 1"), done)
        rule.onNodeWithContentDescription("Trekking with: No squad chosen. Change").assertExists()
    }
}
