package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.rememberTalkAction
import com.trektalk.squad.view.components.shareInvite

/** What the user can do on the Squad tab. */
internal class SquadActions(
    val onName: (String) -> Unit,
    val onCreate: () -> Unit,
    /** A scanned or pasted text that should have an invite in it. */
    val onInviteText: (String) -> Unit,
    val onCameraRefused: () -> Unit,
    val onShareInvite: (link: String) -> Unit,
    val onCancelRequest: () -> Unit,
    val onAccept: (JoinRequest) -> Unit,
    val onDecline: (JoinRequest) -> Unit,
    val onRemove: (Member) -> Unit,
    val onSetAdmin: (Member, isAdmin: Boolean) -> Unit,
    val onLeave: () -> Unit,
    val onTalk: () -> Unit,
    val onStopTalking: () -> Unit,
    val onPlayOrStop: (MissedTalk) -> Unit,
)

@Composable
internal fun SquadRoute(
    viewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel,
    sosButton: @Composable (Modifier) -> Unit,
    emergencyContact: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.setWatching(true)
        onStopOrDispose { viewModel.setWatching(false) }
    }
    val talk by rememberUpdatedState(rememberTalkAction(voiceViewModel::startTalking))
    val message by rememberUpdatedState(onMessage)
    val cameraRefused by rememberUpdatedState(stringResource(R.string.camera_refused))
    val actions = remember(viewModel, voiceViewModel, context) {
        SquadActions(
            onName = viewModel::setName,
            onCreate = viewModel::create,
            onInviteText = viewModel::offerInvite,
            onCameraRefused = { message(cameraRefused) },
            onShareInvite = context::shareInvite,
            onCancelRequest = viewModel::cancelRequest,
            onAccept = viewModel::accept,
            onDecline = viewModel::decline,
            onRemove = viewModel::remove,
            onSetAdmin = viewModel::setAdmin,
            onLeave = viewModel::leave,
            onTalk = { talk() },
            onStopTalking = voiceViewModel::stopTalking,
            onPlayOrStop = voiceViewModel::playOrStop,
        )
    }
    SquadScreen(state, voice, actions, sosButton, emergencyContact)
}

@Composable
internal fun SquadScreen(
    state: SquadState,
    voice: VoiceState,
    actions: SquadActions,
    sosButton: @Composable (Modifier) -> Unit,
    emergencyContact: @Composable (Modifier) -> Unit,
) {
    if (!state.isSetUp) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.squads_not_set_up))
        }
        return
    }
    val invite = state.invite
    val number = state.waitingNumber
    Column(Modifier.fillMaxSize().imePadding()) {
        if (state.isBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (invite != null) ConnectionState(state.link) }
            sosButton(Modifier)
        }
        when {
            invite != null -> InSquad(state, invite, voice, actions, emergencyContact)
            number != null -> Waiting(number, state.isBusy, actions.onCancelRequest)
            else -> NoSquad(state, actions, emergencyContact)
        }
    }
}

@Composable
private fun ConnectionState(link: LinkState?) {
    val (text, isProblem) = when (link) {
        LinkState.Connected -> R.string.connected to false
        LinkState.NoConnection -> R.string.no_connection to true
        LinkState.SquadGone -> R.string.squad_gone to true
        LinkState.Connecting, LinkState.Removed, null -> R.string.connecting to false
    }
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = if (isProblem) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}
