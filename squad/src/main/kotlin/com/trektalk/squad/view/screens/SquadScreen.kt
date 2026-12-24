package com.trektalk.squad.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.BusyBar
import com.trektalk.design.components.EmptyState
import com.trektalk.design.components.StateLine
import com.trektalk.design.components.StateLook
import com.trektalk.design.components.aboveTabs
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.SquadLayout
import com.trektalk.squad.view.components.VoicePanel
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
        EmptyState(stringResource(R.string.squads_not_set_up), DesignR.drawable.ic_squad, Modifier.aboveTabs())
        return
    }
    val invite = state.invite
    val number = state.waitingNumber
    SquadLayout(
        header = { Header(state, sosButton) },
        body = {
            when {
                invite != null -> key(invite.roomId) { InSquad(state, actions, emergencyContact) }
                number != null -> Waiting(number)
                else -> NoSquad(state, actions.onName, emergencyContact)
            }
        },
        deck = {
            when {
                invite != null -> key(invite.roomId) { VoicePanel(voice, state.missed, actions.onPlayOrStop) }
                number != null -> WaitingKeys(state.isBusy, actions.onCancelRequest)
                else -> NoSquadKeys(state, actions)
            }
        },
    )
}

/** High enough for the title and the line below it, so that the SOS button does not move when that line comes. */
private val TitleHeight = 80.dp

/**
 * The SOS button has one place here, in or out of a squad, and is always whole. It stays at the top, because a message
 * leaves only that place free.
 */
@Composable
private fun Header(state: SquadState, sosButton: @Composable (Modifier) -> Unit) = Column {
    BusyBar(state.isBusy)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs),
        Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).heightIn(min = TitleHeight).verticalScroll(rememberScrollState()),
            Arrangement.Center,
        ) {
            Text(
                stringResource(DesignR.string.squad), Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
            if (state.invite != null) ConnectionState(state.link)
        }
        sosButton(Modifier)
    }
}

@Composable
private fun ConnectionState(link: LinkState?) {
    val (text, look) = when (link) {
        LinkState.Connected -> R.string.connected to StateLook.Good
        LinkState.NoConnection -> R.string.no_connection to StateLook.Problem
        LinkState.SquadGone -> R.string.squad_gone to StateLook.Problem
        LinkState.Connecting, LinkState.Removed, null -> R.string.connecting to StateLook.Waiting
    }
    StateLine(stringResource(text), look)
}
