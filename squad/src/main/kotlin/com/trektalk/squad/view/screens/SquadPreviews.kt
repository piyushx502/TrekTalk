package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.InfoRow
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.theme.SosRed
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.Speaker
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState

private val noActions = SquadActions({}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {})

private fun inSquad(): SquadState {
    val now = System.currentTimeMillis() / 1000
    return SquadState(
        name = "Asha", invite = Invite.create(), link = LinkState.Connected, role = Role.Creator,
        members = listOf(
            Member("room", "1", 1, "Meera", Role.Admin, batteryPercent = 64, lastSeen = now),
            Member("room", "2", 2, "Tenzin", Role.Member, batteryPercent = 18, lastSeen = now - 700),
            Member("room", "3", 3, "Ishaan", Role.Member),
        ),
        missed = listOf(MissedTalk("room", 1, 1, "Meera", now - 900, 7_300, RecordingState.New)),
        isRecording = true,
    )
}

@Composable
private fun Preview(state: SquadState, voice: VoiceState = VoiceState()) = TrekTalkTheme {
    Surface(Modifier.fillMaxSize()) {
        SquadScreen(
            state, voice, noActions,
            sosButton = { Box(it.size(72.dp)) { Surface(Modifier.size(60.dp), CircleShape, SosRed) { } } },
            emergencyContact = { InfoRow("Emergency contact", it) },
        )
    }
}

@ScreenPreviews
@Composable
private fun InSquadPreview() = Preview(inSquad())

@ScreenPreviews
@Composable
private fun TalkingPreview() = Preview(inSquad(), VoiceState(secondsLeft = 11))

@ScreenPreviews
@Composable
private fun ListeningPreview() = Preview(inSquad(), VoiceState(speaker = Speaker("Meera"), isBusy = true))

@ScreenPreviews
@Composable
private fun NoSquadPreview() = Preview(SquadState())

@ScreenPreviews
@Composable
private fun WaitingPreview() = Preview(SquadState(name = "Asha", waitingNumber = "4821"))
