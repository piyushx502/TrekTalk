package com.trektalk.squad

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.view.components.TalkLook
import com.trektalk.squad.view.components.talkLook
import com.trektalk.squad.view.screens.SquadActions
import com.trektalk.squad.view.screens.SquadScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h780dp")
class SquadRulesTest {
    @get:Rule
    val rule = createComposeRule()

    private val talk = MissedTalk("room", 1, 1, "Meera", 1_780_000_000, 7_300, RecordingState.New)
    private var state by mutableStateOf(
        SquadState(name = "Asha", invite = Invite.create(), link = LinkState.Connected, role = Role.Creator),
    )
    private var voice by mutableStateOf(VoiceState())
    private var sosButtons = 0

    private val actions = SquadActions(
        {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, onPlayOrStop = {},
    )

    private fun show() = rule.setContent {
        TrekTalkTheme {
            SquadScreen(
                state, voice, actions,
                sosButton = {
                    remember { sosButtons++ }
                    Box(it.size(TouchSize.sos, TouchSize.sosHeight).testTag("SOS"))
                },
                emergencyContact = {},
            )
        }
    }

    // The deck

    @Test
    fun `who is talking, and what became of the own talk, stands on the deck`() {
        voice = VoiceState(speaker = Speaker("Meera"), isBusy = true)
        show()
        rule.onNodeWithText("Meera is talking").assertExists()
        voice = VoiceState(status = TalkStatus.Sent)
        rule.onNodeWithText("Sent").assertExists()
        voice = VoiceState(status = TalkStatus.NotSent)
        rule.onNodeWithText("Not sent. There was no signal for too long.").assertExists()
    }

    @Test
    fun `the deck and the SOS button keep their place during a talk`() {
        state = state.copy(missed = listOf(talk), members = listOf(member("Meera", 3)))
        show()
        val deck = deckTop()
        val sos = rule.onNodeWithTag("SOS").getBoundsInRoot()
        for (next in listOf(VoiceState(secondsLeft = 9), VoiceState(status = TalkStatus.Sent), VoiceState())) {
            voice = next
            assertEquals(deck, deckTop())
            assertEquals(sos, rule.onNodeWithTag("SOS").getBoundsInRoot())
        }
        assertEquals(1, sosButtons)
    }

    /** The list of the squad ends where the deck begins. */
    private fun deckTop() = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        .getBoundsInRoot().bottom

    // Talk in the middle of the tabs

    @Test
    fun `Talk is ready only in a squad and while nobody else talks`() {
        assertEquals(TalkLook.Join, talkLook(hasSquad = false, VoiceState()))
        assertEquals(TalkLook.Join, talkLook(hasSquad = false, VoiceState(secondsLeft = 3)))
        assertEquals(TalkLook.Ready, talkLook(hasSquad = true, VoiceState(status = TalkStatus.NotSent)))
        assertEquals(TalkLook.Busy, talkLook(hasSquad = true, VoiceState(isBusy = true)))
        assertEquals(TalkLook.Busy, talkLook(hasSquad = true, VoiceState(playing = TalkId(1, 1))))
        // Whoever began to talk may finish, also if somebody else starts.
        assertEquals(TalkLook.Talking(9), talkLook(hasSquad = true, VoiceState(secondsLeft = 9, isBusy = true)))
    }

    // The members

    private val seen = mapOf(
        member("Never", null) to "Not seen yet",
        member("Now", 0) to "Online",
        member("Minutes", 6) to "Last seen 6 min ago",
        member("Hours", 134) to "Last seen 2 h ago",
        member("Days", 3 * 24 * 60) to "Last seen 3 days ago",
    )

    private fun assertAgesInWords(members: List<Member>) {
        state = state.copy(members = members)
        show()
        for (member in members) {
            val words = seen.getValue(member)
            // One sentence for screen readers, with the name and the age in it.
            rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToNode(hasText(member.name))
            rule.onNode(
                SemanticsMatcher("${member.name}: $words") { node ->
                    val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                    member.name in texts && words in texts
                },
            ).assertExists()
        }
    }

    @Test
    fun `each age is in words in a small squad`() = assertAgesInWords(seen.keys.take(3))

    @Test
    fun `each age is in words in a large squad`() = assertAgesInWords(seen.keys.toList())
}
