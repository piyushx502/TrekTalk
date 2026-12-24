package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.MainButton
import com.trektalk.design.components.SecondButton
import com.trektalk.design.components.TrekTalkDialog
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.squad.SquadEffect
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceEffect
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/**
 * Shown over every tab, because an invite or an answer can arrive at any time. What became of an own talk is told in a
 * message where the Squad tab, which shows it too, is not open.
 */
@Composable
fun SquadOverlay(
    viewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel,
    onMessage: (String) -> Unit,
    onOpenSquad: () -> Unit,
    isSquadOpen: () -> Boolean,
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
    TalkMessages(voiceViewModel, onMessage, isSquadOpen)
    if (!state.isSetUp) return
    LaunchedEffect(state.offered) { if (state.offered != null) openSquad() }
    when {
        state.offered != null ->
            OfferedInvite(state, viewModel::setName, onAsk = viewModel::ask, onDecline = viewModel::declineInvite)
        state.canSwitch -> SwitchQuestion(onSwitch = viewModel::switchSquad, onStay = viewModel::cancelRequest)
        else -> state.notice?.let { NoticeDialog(it, onSeen = viewModel::noticeSeen) }
    }
}

/** That a talk was sent is not told. That it was not is told on every tab, and only once. */
@Composable
private fun TalkMessages(voiceViewModel: VoiceViewModel, onMessage: (String) -> Unit, isSquadOpen: () -> Boolean) {
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    val message by rememberUpdatedState(onMessage)
    val squadOpen by rememberUpdatedState(isSquadOpen)
    val resources by rememberUpdatedState(LocalResources.current)
    var told by rememberSaveable { mutableStateOf(voice.status) }
    LaunchedEffect(voice.status) {
        if (voice.status == told) return@LaunchedEffect
        // With signal, a talk waits only for a moment.
        if (voice.status == TalkStatus.Waiting) delay(WAITING_MILLIS)
        told = voice.status
        when (voice.status) {
            TalkStatus.Waiting -> if (!squadOpen()) message(resources.getString(R.string.talk_waiting))
            TalkStatus.NotSent -> message(resources.getString(R.string.talk_not_sent))
            TalkStatus.Sent, null -> Unit
        }
    }
}

private const val WAITING_MILLIS = 2_000L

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
internal fun OfferedInvite(state: SquadState, onName: (String) -> Unit, onAsk: () -> Unit, onDecline: () -> Unit) {
    TrekTalkDialog(
        onDismiss = onDecline,
        title = stringResource(R.string.join_question),
        confirm = {
            MainButton(
                stringResource(R.string.ask_to_join), onAsk, enabled = state.name.isNotBlank(), isWide = false,
            )
        },
        dismiss = { SecondButton(stringResource(DesignR.string.cancel), onDecline, isWide = false) },
    ) {
        Text(stringResource(if (state.invite != null) R.string.join_text_in_squad else R.string.join_text))
        NameField(state, onName)
    }
}

@Composable
internal fun SwitchQuestion(onSwitch: () -> Unit, onStay: () -> Unit) {
    // It has to be answered. A touch beside it does nothing.
    TrekTalkDialog(
        onDismiss = {},
        title = stringResource(R.string.accepted),
        confirm = { MainButton(stringResource(R.string.leave_and_switch), onSwitch, isWide = false) },
        dismiss = { SecondButton(stringResource(R.string.stay), onStay, isWide = false) },
    ) { Text(stringResource(R.string.switch_text)) }
}

@Composable
internal fun NoticeDialog(notice: Notice, onSeen: () -> Unit) {
    val text = when (notice) {
        Notice.Removed -> R.string.notice_removed
        Notice.Declined -> R.string.notice_declined
        Notice.RequestExpired -> R.string.notice_expired
        Notice.RequestedSquadGone -> R.string.notice_gone
        Notice.SafeNotTold -> R.string.notice_safe_not_told
    }
    TrekTalkDialog(
        onDismiss = onSeen,
        title = null,
        confirm = { MainButton(stringResource(DesignR.string.ok), onSeen, isWide = false) },
    ) { Text(stringResource(text)) }
}
