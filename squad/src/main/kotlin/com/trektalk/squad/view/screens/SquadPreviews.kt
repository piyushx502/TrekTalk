package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.presentation.chat.ChatListState
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState

private fun squads(): SquadState {
    val now = System.currentTimeMillis() / 1000
    val trek = SquadSummary(
        "trek", Invite.create(), SquadLook("Sahyadri group", 0), LinkState.Connected, Role.Creator,
        listOf(
            Member("trek", "1", 1, "Meera", Role.Admin, batteryPercent = 64, lastSeen = now),
            Member("trek", "2", 2, "Tenzin", Role.Member, batteryPercent = 18, lastSeen = now - 700),
        ),
    )
    val family = trek.copy(
        roomId = "family", look = SquadLook("Family", 1), isPinned = true, isMuted = true,
    )
    return SquadState(
        name = "Asha", squads = listOf(trek, family), company = TrekCompany.OneSquad("trek"), talkRoomId = "trek",
        isRecording = true,
    )
}

private fun chats(): ChatListState {
    val last = ChatEntry.Message(
        MessageId(1, 1, 1), System.currentTimeMillis() / 1000 - 900, ChatPerson(1, "Meera"),
        ChatBody.Text("Water break at the big tree?"),
    )
    return ChatListState(
        mapOf("trek" to ChatPreview("trek", last, unread = 3), "family" to ChatPreview("family", last)),
    )
}

@Composable
private fun Preview(state: SquadState, voice: VoiceState = VoiceState()) = TrekTalkTheme {
    Surface(Modifier.fillMaxSize()) {
        SquadScreen(
            state, voice, chats(), SquadActions(),
            sosButton = { Surface(it.size(TouchSize.sos, TouchSize.sosHeight), CircleShape, SosRed) { } },
        )
    }
}

@ScreenPreviews
@Composable
private fun SquadListPreview() = Preview(squads())

@ScreenPreviews
@Composable
private fun ListeningPreview() = Preview(squads(), VoiceState(speaker = Speaker("Meera"), isBusy = true))

@ScreenPreviews
@Composable
private fun NoSquadPreview() = Preview(SquadState())

@ScreenPreviews
@Composable
private fun WaitingPreview() = Preview(SquadState(name = "Asha", waitingNumber = "4821"))
