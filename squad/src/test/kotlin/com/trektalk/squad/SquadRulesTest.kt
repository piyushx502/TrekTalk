package com.trektalk.squad

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.CreateContent
import com.trektalk.squad.view.components.Me
import com.trektalk.squad.view.components.PeopleCard
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.TalkLook
import com.trektalk.squad.view.components.freshColor
import com.trektalk.squad.view.components.newCount
import com.trektalk.squad.view.components.squadNameFrom
import com.trektalk.squad.view.components.talkLook
import com.trektalk.squad.view.components.whyNoTalk
import com.trektalk.squad.view.screens.ChatActions
import com.trektalk.squad.view.screens.ChatScreen
import com.trektalk.squad.view.screens.ChatSounds
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h1600dp")
class SquadRulesTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(asha)
    private var voice by mutableStateOf(VoiceState())
    private var chats by mutableStateOf(listed)
    private var chatOf by mutableStateOf<String?>(null)
    private var sosButtons = 0
    private val done = mutableListOf<String>()

    private val actions = SquadActions(
        onCreate = { name, color -> done += "create $name $color" },
        onCancelRequest = { done += "take back" },
        onAccept = { roomId, _ -> done += "accept $roomId" },
        onRemove = { done += "remove ${it.name}" },
        onMuted = { roomId, isMuted -> done += "mute $roomId $isMuted" },
        onLeave = { done += "leave $it" },
        onDetails = { done += "details $it" },
    )

    private val news = SquadNews()

    private fun show() = rule.setContent { Screen() }

    @Composable
    private fun Screen() {
        TrekTalkTheme {
            val sos = @Composable { modifier: Modifier ->
                remember { sosButtons++ }
                Box(modifier.size(TouchSize.sos, TouchSize.sosHeight).testTag("SOS"))
            }
            val roomId = chatOf
            if (roomId == null) {
                SquadScreen(state, voice, chats, actions, sos, { room, _, _ -> done += "open $room" }, news)
            } else {
                ChatScreen(roomId, state, talked, ChatSounds(), null, actions, ChatActions(), sos, {}, news = news)
            }
        }
    }

    private fun top(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot().top

    /** Also what is further down in a sheet. */
    private fun tap(text: String) = rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    // The list

    @Test
    fun `the squad of the trek comes first and says so`() {
        show()
        val order = listOf("Sahyadri group", "Family", nameOf(climbers)).map(::top)
        assertEquals(order.sorted(), order)
        rule.onNode(hasText("Sahyadri group") and hasText("On trek")).assertExists()
        state = resting
        rule.onNodeWithText("On trek", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a squad with a running trek says so, and who is on it`() {
        state = onTrek(trekOf(isMine = false), resting)
        show()
        rule.onNode(hasText("Sahyadri group") and hasText("Trek is running") and hasText("Meera, Ishaan"))
            .assertExists()
    }

    @Test
    fun `a tap opens the chat, and holding offers to pin and to mute`() {
        show()
        val row = rule.onNode(hasText("Family") and hasClickAction())
        row.performTouchInput { click() }
        assertEquals("open family", done.last())
        row.performTouchInput { longClick() }
        rule.waitForIdle()
        rule.onNode(hasText("Keep at the top")).assertIsOn()
        rule.onNode(hasText("Mute messages")).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("mute family false", done.last())
        assertEquals(1, done.count { it.startsWith("open") })
    }

    @Test
    fun `nothing covers the last row`() {
        state = asha.copy(squads = asha.squads + List(20) { squad("more$it", "More $it", it) })
        show()
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        rule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        val last = rule.onNode(hasText("More 19")).getBoundsInRoot()
        val add = rule.onNodeWithContentDescription("Create or join a squad").getBoundsInRoot()
        assertTrue(last.bottom <= add.top)
    }

    @Test
    fun `the emergency contact is not in the list`() {
        state = SquadState()
        show()
        rule.onNodeWithText("Create a squad").assertExists()
        rule.onNodeWithText("Emergency contact").assertDoesNotExist()
    }

    private fun nameOf(squad: SquadSummary) = squad.look.name

    @Test
    fun `a squad without a name and without people still has a title`() {
        show()
        rule.onNodeWithText("Squad without a name", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `the number counts new messages and requests, but no messages of a muted squad`() {
        val preview = ChatPreview("family", unread = 1)
        assertEquals(1, trek.newCount(preview))
        assertEquals(0, trek.newCount(null))
        assertEquals(0, family.newCount(preview))
        assertEquals(1, family.copy(role = Role.Admin, requests = listOf(request("Bo"))).newCount(preview))
        // A member cannot answer.
        assertEquals(0, family.copy(role = Role.Member, requests = listOf(request("Bo"))).newCount(preview))
    }

    @Test
    fun `a request to join is seen in the list`() {
        state = asha.copy(squads = listOf(trek.copy(requests = listOf(request("Bo")))))
        show()
        rule.onNodeWithText("Bo wants to join", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `without a connection the page says so once`() {
        state = asha.copy(squads = asha.squads.map { it.copy(link = LinkState.NoConnection) })
        show()
        rule.onAllNodesWithText("No connection", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun `a request can be taken back`() {
        state = waiting
        show()
        tap("Take the request back")
        assertEquals("take back", done.last())
    }

    @Test
    fun `who is talking, and what became of the own talk, stands above the tabs`() {
        voice = VoiceState(speaker = Speaker("Meera"), isBusy = true)
        show()
        rule.onNodeWithText("Meera is talking").assertExists()
        voice = VoiceState(status = TalkStatus.NotSent)
        rule.onNodeWithText("Not sent. There was no signal for too long.").assertExists()
    }

    @Test
    fun `the SOS button keeps its place whatever happens`() {
        state = SquadState()
        show()
        val place = rule.onNodeWithTag("SOS").getBoundsInRoot()
        val offline = asha.copy(squads = listOf(family.copy(link = LinkState.NoConnection)), isBusy = true)
        for (next in listOf(waiting, asha, offline, resting)) {
            state = next
            assertEquals(place, rule.onNodeWithTag("SOS").getBoundsInRoot())
        }
        voice = VoiceState(secondsLeft = 9)
        assertEquals(place, rule.onNodeWithTag("SOS").getBoundsInRoot())
        assertEquals(1, sosButtons)
    }

    // The details

    /** By a tap on the name of its chat. */
    private fun open(squad: SquadSummary) {
        chatOf = squad.roomId
        rule.waitForIdle()
        rule.onNode(hasText(nameOf(squad)) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    @Test
    fun `only those in charge see requests`() {
        val asked = trek.copy(requests = listOf(request("Bo")))
        state = asha.copy(squads = listOf(asked))
        show()
        open(asked)
        assertEquals("details trek", done.last())
        val accept = rule.onNodeWithContentDescription("Accept Bo")
        accept.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("accept trek", done.last())
        state = asha.copy(squads = listOf(asked.copy(role = Role.Member)))
        accept.assertDoesNotExist()
        rule.onNodeWithText("Bo wants to join").assertDoesNotExist()
    }

    @Test
    fun `the details close when the squad is gone`() {
        show()
        open(family)
        rule.onNodeWithText("Leave squad").assertExists()
        state = asha.copy(squads = asha.squads - family)
        rule.waitForIdle()
        rule.onNodeWithText("Leave squad").assertDoesNotExist()
        assertEquals("details null", done.last())
    }

    @Test
    fun `the details survive a turn of the phone`() {
        val turn = StateRestorationTester(rule)
        chatOf = "family"
        turn.setContent { Screen() }
        open(family)
        tap("Leave squad")
        turn.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.onNodeWithText("Leave Family?").assertExists()
    }

    @Test
    fun `a new squad shows its invite once`() {
        show()
        news.created = "family"
        rule.waitForIdle()
        rule.onNodeWithText("Invite to Family").assertExists()
        tap("Done")
        rule.waitForIdle()
        rule.onNodeWithText("Invite to Family").assertDoesNotExist()
        assertNull(news.created)
    }

    @Test
    fun `an open sheet says itself what went wrong`() {
        show()
        assertFalse(news.tell("Did not work"))
        open(family)
        assertTrue(news.tell("Did not work"))
        rule.onNodeWithText("Did not work").assertExists()
        news.clear()
        rule.onNodeWithText("Did not work").assertDoesNotExist()
    }

    @Test
    fun `leaving asks first and names the squad`() {
        show()
        open(family)
        tap("Leave squad")
        rule.onNodeWithText("Leave Family?").assertExists()
        assertFalse("leave family" in done)
        rule.onAllNodesWithText("Leave squad").onLast().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertTrue("leave family" in done)
    }

    @Test
    fun `muting says that an SOS still rings`() {
        show()
        open(family)
        rule.onNode(hasText("Mute messages") and hasText("On. An SOS still rings")).assertIsOn()
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("mute family false", done.last())
    }

    @Test
    fun `somebody is only removed after a question`() {
        show()
        open(trek)
        rule.onNode(hasText("Meera") and hasText("64", substring = true))
            .performSemanticsAction(SemanticsActions.OnClick)
        tap("Remove from squad")
        rule.waitForIdle()
        assertFalse("remove Meera" in done)
        rule.onNodeWithText("Remove Meera?").assertExists()
        tap("Remove")
        rule.waitForIdle()
        assertTrue("remove Meera" in done)
    }

    // Talk in the middle of the tabs

    @Test
    fun `Talk is ready only if a squad would hear it and nobody else talks`() {
        val squad = SquadSummary("1", Invite.create())
        val several = SquadState(squads = listOf(squad, squad.copy(roomId = "2")))
        val ready = SquadState(squads = listOf(squad), talkRoomId = "1")
        assertEquals(TalkLook.Join, talkLook(SquadState(), VoiceState()))
        assertEquals("not read yet", TalkLook.Busy, talkLook(SquadState(isKnown = false), VoiceState()))
        assertEquals(TalkLook.Busy, talkLook(several, VoiceState()))
        assertEquals(TalkLook.Busy, talkLook(several, VoiceState(secondsLeft = 3)))
        assertEquals(TalkLook.Ready, talkLook(ready, VoiceState(status = TalkStatus.NotSent)))
        assertEquals(TalkLook.Busy, talkLook(ready, VoiceState(isBusy = true)))
        assertEquals(TalkLook.Busy, talkLook(ready, VoiceState(playing = TalkId(1, 1))))
        // Whoever began to talk may finish, also if somebody else starts.
        assertEquals(TalkLook.Talking(9), talkLook(ready, VoiceState(secondsLeft = 9, isBusy = true)))
    }

    @Test
    fun `Talk says why it does not work`() {
        assertNull(whyNoTalk(asha))
        assertEquals(R.string.squad_talk_needs_squad, whyNoTalk(SquadState()))
        assertEquals(R.string.squad_talk_needs_trek, whyNoTalk(resting))
        val alone = asha.copy(company = TrekCompany.OnlyMe, talkRoomId = null)
        assertEquals(R.string.squad_talk_only_me, whyNoTalk(alone))
        assertEquals(R.string.squad_talk_no_company, whyNoTalk(alone.copy(company = null)))
    }

    // Names and colours

    @Test
    fun `a name has at most 30 letters in one line, and no half emoji`() {
        assertEquals("a b", squadNameFrom("a\nb"))
        assertEquals("x".repeat(30), squadNameFrom("x".repeat(40)))
        assertEquals("x".repeat(29), squadNameFrom("x".repeat(29) + "\uD83C\uDFD4"))
    }

    @Test
    fun `a new squad gets a colour that no other has`() {
        assertEquals(0, freshColor(emptyList()))
        assertEquals(3, freshColor(asha.squads))
        assertEquals(0, freshColor(List(6) { squad("$it", "", it) }))
    }

    // The members

    @Test
    fun `each age is in words`() {
        val seen = mapOf(
            member("Never", null) to "Not seen yet",
            member("Now", 0) to "Online",
            member("Minutes", 6) to "Last seen 6 min ago",
            member("Hours", 134) to "Last seen 2 h ago",
            member("Days", 3 * 24 * 60) to "Last seen 3 days ago",
        )
        val squad = trek.copy(members = seen.keys.toList(), role = Role.Member)
        rule.setContent {
            TrekTalkTheme {
                Column { PeopleCard(squad, Me("Asha"), { now }, onPerson = {}) }
            }
        }
        tap("Show 3 more")
        rule.waitForIdle()
        // One sentence for screen readers, with the name and the age in it.
        for ((member, words) in seen) rule.onNode(hasText(member.name) and hasText(words)).assertExists()
    }
}

/** What is typed, without the sheet around it: with a text field in a window of its own, Robolectric never rests. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class CreateTest {
    @get:Rule
    val rule = createComposeRule()

    private val made = mutableListOf<String>()

    private fun show(needsOwnName: Boolean) = rule.setContent {
        TrekTalkTheme {
            Column { CreateContent(needsOwnName, 2, false) { own, name, color -> made += "$own/$name/$color" } }
        }
    }

    @Test
    fun `a squad needs a name`() {
        show(needsOwnName = false)
        rule.onNodeWithText("Create squad").performClick()
        rule.onNodeWithText("Enter a name for the squad first.").assertExists()
        assertEquals(emptyList<String>(), made)
        rule.onNode(hasSetTextAction()).performTextInput("Ladakh ")
        rule.onNodeWithContentDescription("Clay").performClick()
        rule.onNodeWithText("Create squad").performClick()
        assertEquals(listOf("null/Ladakh/4"), made)
    }

    @Test
    fun `a missing own name is asked for too`() {
        show(needsOwnName = true)
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Ladakh")
        rule.onNodeWithText("Create squad").performClick()
        assertEquals(emptyList<String>(), made)
        rule.onAllNodes(hasSetTextAction()).onLast().performTextInput("Asha")
        rule.onNodeWithText("Create squad").performClick()
        assertEquals(listOf("Asha/Ladakh/2"), made)
    }
}
