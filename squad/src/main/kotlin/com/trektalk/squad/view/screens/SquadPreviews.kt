package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.trektalk.design.components.InfoRow
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TouchSize
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.Speaker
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
        missed = listOf(MissedTalk("trek", 1, 1, "Meera", now - 900, 7_300, RecordingState.New)),
    )
    val family = trek.copy(
        roomId = "family", look = SquadLook("Family", 1), missed = emptyList(), isPinned = true, isMuted = true,
    )
    return SquadState(
        name = "Asha", squads = listOf(trek, family), company = TrekCompany.OneSquad("trek"), talkRoomId = "trek",
        isRecording = true,
    )
}

@Composable
private fun Preview(state: SquadState, voice: VoiceState = VoiceState()) = TrekTalkTheme {
    Surface(Modifier.fillMaxSize()) {
        SquadScreen(
            state, voice, SquadActions(),
            sosButton = { Surface(it.size(TouchSize.sos, TouchSize.sosHeight), CircleShape, SosRed) { } },
            emergencyContact = { InfoRow("Emergency contact", it) },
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
