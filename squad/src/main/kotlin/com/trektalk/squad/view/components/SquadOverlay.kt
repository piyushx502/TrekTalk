package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.presentation.squad.SquadEffect
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceEffect
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import kotlinx.coroutines.flow.Flow

/** Shown over every tab, because an invite or an answer can arrive at any time. */
@Composable
fun SquadOverlay(
    viewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel,
    onMessage: (String) -> Unit,
    onOpenSquad: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by rememberUpdatedState(onMessage)
    val openSquad by rememberUpdatedState(onOpenSquad)
    val resources by rememberUpdatedState(LocalResources.current)
    CollectWhileShown(viewModel.effects) { message(resources.getString(it.text())) }
    CollectWhileShown(voiceViewModel.effects) { effect ->
        when (effect) {
            VoiceEffect.MicrophoneFailed -> message(resources.getString(R.string.microphone_failed))
        }
    }
    LaunchedEffect(state.offered) { if (state.offered != null) openSquad() }
    if (!state.isSetUp) return
    if (state.offered != null) {
        OfferedInvite(state, viewModel::setName, onAsk = viewModel::ask, onDecline = viewModel::declineInvite)
    }
    if (state.canSwitch) SwitchQuestion(onSwitch = viewModel::switchSquad, onStay = viewModel::cancelRequest)
    state.notice?.let { NoticeDialog(it, onSeen = viewModel::noticeSeen) }
}

/** What happens while the app is not on screen waits until it is. */
@Composable
private fun <T> CollectWhileShown(effects: Flow<T>, onEffect: (T) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handle by rememberUpdatedState(onEffect)
    LaunchedEffect(effects, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { effects.collect { handle(it) } }
    }
}

@StringRes
private fun SquadEffect.text(): Int = when (this) {
    SquadEffect.InviteNotValid -> R.string.invite_not_valid
    SquadEffect.AlreadyInSquad -> R.string.already_in_squad
    is SquadEffect.ShowProblem -> when (problem) {
        SquadProblem.NoConnection -> R.string.problem_no_connection
        SquadProblem.SquadGone -> R.string.problem_squad_gone
        SquadProblem.SquadFull -> R.string.problem_squad_full
        SquadProblem.TooManyWaiting -> R.string.problem_too_many_waiting
        SquadProblem.TooManyRequests -> R.string.problem_too_many
        SquadProblem.AlreadyAnswered -> R.string.problem_already_answered
        SquadProblem.NotAllowed -> R.string.problem_not_allowed
    }
}

@Composable
private fun OfferedInvite(state: SquadState, onName: (String) -> Unit, onAsk: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(stringResource(R.string.join_question)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (state.invite != null) R.string.join_text_in_squad else R.string.join_text))
                NameField(state, onName)
            }
        },
        confirmButton = {
            TextButton(onClick = onAsk, enabled = state.name.isNotBlank()) {
                Text(stringResource(R.string.ask_to_join))
            }
        },
        dismissButton = { TextButton(onClick = onDecline) { Text(stringResource(DesignR.string.cancel)) } },
    )
}

@Composable
private fun SwitchQuestion(onSwitch: () -> Unit, onStay: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.accepted)) },
        text = { Text(stringResource(R.string.switch_text)) },
        confirmButton = { TextButton(onClick = onSwitch) { Text(stringResource(R.string.leave_and_switch)) } },
        dismissButton = { TextButton(onClick = onStay) { Text(stringResource(R.string.stay)) } },
    )
}

@Composable
private fun NoticeDialog(notice: Notice, onSeen: () -> Unit) {
    val text = when (notice) {
        Notice.Removed -> R.string.notice_removed
        Notice.Declined -> R.string.notice_declined
        Notice.RequestExpired -> R.string.notice_expired
        Notice.RequestedSquadGone -> R.string.notice_gone
    }
    AlertDialog(
        onDismissRequest = onSeen,
        text = { Text(stringResource(text)) },
        confirmButton = { TextButton(onClick = onSeen) { Text(stringResource(DesignR.string.ok)) } },
    )
}
