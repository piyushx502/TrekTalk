package com.trektalk.squad.view.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.Hint
import com.trektalk.squad.view.components.InviteDialog
import com.trektalk.squad.view.components.MemberDialogs
import com.trektalk.squad.view.components.MemberRow
import com.trektalk.squad.view.components.MissedTalkRow
import com.trektalk.squad.view.components.OwnRequest
import com.trektalk.squad.view.components.Question
import com.trektalk.squad.view.components.RequestRow
import com.trektalk.squad.view.components.VoicePanel
import com.trektalk.squad.view.components.roleLabel
import kotlinx.coroutines.delay

@Composable
internal fun InSquad(
    state: SquadState,
    invite: Invite,
    voice: VoiceState,
    actions: SquadActions,
    emergencyContact: @Composable (Modifier) -> Unit,
) {
    val waitingNumber = state.waitingNumber
    var inviting by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Member?>(null) }
    val now = currentSeconds()

    Column(Modifier.fillMaxSize().padding(bottom = 16.dp)) {
        LazyColumn(Modifier.weight(1f)) {
            if (waitingNumber != null) {
                item { OwnRequest(waitingNumber, state.isBusy, actions.onCancelRequest) }
            }
            items(state.requests, key = { it.id }) { request ->
                RequestRow(request, state.isBusy, actions.onAccept, actions.onDecline)
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.you, state.name)) },
                    overlineContent = roleLabel(state.role),
                )
                HorizontalDivider()
            }
            items(state.members, key = { it.userId }) { member ->
                MemberRow(
                    member, now,
                    Modifier.clickable(enabled = state.mayChange(member)) {
                        selected = member
                    },
                )
                HorizontalDivider()
            }
            when {
                state.members.isEmpty() -> item { Hint(R.string.nobody_yet) }
                state.role == Role.Creator && state.members.none { it.role == Role.Admin } ->
                    item { Hint(R.string.suggest_admin) }
            }
            if (state.missed.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.missed_talks),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp),
                    )
                }
            }
            items(state.missed, key = { "${it.senderId} ${it.talkId}" }) { talk ->
                val isPlaying = voice.playing == TalkId(talk.senderId, talk.talkId)
                MissedTalkRow(talk, isPlaying, onPlay = { actions.onPlayOrStop(talk) })
                HorizontalDivider()
            }
            item {
                Hint(if (state.isRecording) R.string.position_shared else R.string.position_not_shared)
            }
            item { emergencyContact(Modifier.padding(horizontal = 4.dp)) }
        }
        VoicePanel(
            voice,
            onTalk = actions.onTalk,
            onStop = actions.onStopTalking,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { leaving = true }, enabled = !state.isBusy, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.leave_squad))
            }
            Button(
                onClick = { inviting = true },
                enabled = state.link != LinkState.SquadGone,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.invite)) }
        }
    }

    if (inviting) InviteDialog(invite, actions.onShareInvite, onClose = { inviting = false })
    if (leaving) {
        Question(
            title = stringResource(R.string.leave_question),
            text = stringResource(R.string.leave_text),
            action = stringResource(R.string.leave_squad),
            onConfirm = actions.onLeave,
            onClose = { leaving = false },
        )
    }
    selected?.let { member ->
        MemberDialogs(
            member,
            ownRole = state.role,
            onSetAdmin = { isAdmin -> actions.onSetAdmin(member, isAdmin) },
            onRemove = { actions.onRemove(member) },
            onClose = { selected = null },
        )
    }
}

@Composable
private fun currentSeconds(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis() / 1000
            delay(5_000)
        }
    }
    return now
}
