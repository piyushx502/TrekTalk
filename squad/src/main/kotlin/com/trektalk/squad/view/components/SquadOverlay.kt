package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.trektalk.design.components.keptDuringSos
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.squad.SquadEffect
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceEffect
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.photos.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/**
 * Shown over every tab, because an invite or an answer can arrive at any time. What became of an own talk is told in a
 * message where the Squad tab, which shows it too, is not open.
 */
@Composable
fun SquadOverlay(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, onMessage: (String) -> Unit, onOpenSquad: () -> Unit,
    isSquadOpen: () -> Boolean,
    /** The page of an SOS is open. Nothing may lie over Call 112. */
    isSosOpen: Boolean,
    sosButton: @Composable (Modifier) -> Unit,
) {
    val photosViewModel = savePhotosViewModel()
    val newest by viewModel.state.collectAsStateWithLifecycle()
    // An invite or an answer that comes during an SOS waits, because it opens another page or takes a sheet away.
    val state = keptDuringSos(newest)
    EffectMessages(viewModel, voiceViewModel, onMessage)
    TalkMessages(voiceViewModel, onMessage, isSquadOpen)
    if (!state.isSetUp) return
    LaunchedEffect(state.offered) { if (state.offered != null) onOpenSquad() }

    val newestLeft by photosViewModel.leftChats.collectAsStateWithLifecycle()
    // Nothing may take the sheet away from under a finger on its SOS button.
    val left = keptDuringSos(newestLeft)
    // Whoever answers later finds the chat in the list, which leads to the same question.
    var later by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val leftChat = left?.firstOrNull { it.roomId !in later }
    // That this phone was removed is told together with the question about the photos.
    val isTold = state.notice?.let { isToldWith(it, left) }
    val notice = state.notice?.takeIf { it.notice != Notice.Removed || isTold == false }
    LaunchedEffect(state.notice, left != null) { if (isTold == true) viewModel.noticeSeen() }
    // One after the other, or two sheets would lie over each other.
    when {
        isSosOpen -> Unit

        state.offered != null -> OfferedInvite(
            state,
            onAsk = { ownName ->
                if (ownName != null) viewModel.setName(ownName)
                viewModel.ask()
            },
            onDecline = viewModel::declineInvite, sosButton,
        )

        leftChat != null -> key(leftChat.roomId) {
            val saving by photosViewModel.state.collectAsStateWithLifecycle()
            val message by rememberUpdatedState(onMessage)
            LeftChatSheet(
                leftChat, squadNews, saveWaysOf(photosViewModel, saving), { message(it) }, sosButton,
                { later = later + leftChat.roomId },
            )
        }

        notice != null -> key(notice) { NoticeSheet(notice, onSeen = viewModel::noticeSeen, sosButton) }
    }
}

/**
 * Whether the question about the photos of a squad that was [left] says the same as this [notice]. Null until the
 * chats are read.
 */
internal fun isToldWith(notice: SquadNotice, left: List<LeftChat>?): Boolean? =
    left?.any { notice.notice == Notice.Removed && it.title.ifBlank { null } == notice.squad }

/** What became of something the user did. An open sheet says it itself, and otherwise the app does. */
@Composable
private fun EffectMessages(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, onMessage: (String) -> Unit,
) {
    val resources = LocalResources.current
    fun tell(@StringRes id: Int) {
        val text = resources.getString(id)
        if (!squadNews.tell(text)) onMessage(text)
    }
    CollectWhileShown(viewModel.effects) { effect ->
        when (effect) {
            is SquadEffect.Created -> squadNews.created = effect.roomId
            is SquadEffect.LookSaved -> squadNews.savedLook = effect.roomId
            SquadEffect.InviteNotValid -> tell(R.string.squad_invite_not_valid)
            SquadEffect.AlreadyInSquad -> tell(R.string.squad_already_in)
            is SquadEffect.ShowProblem -> tell(effect.problem.text())
        }
    }
    CollectWhileShown(voiceViewModel.effects) { effect ->
        when (effect) {
            VoiceEffect.MicrophoneFailed -> onMessage(resources.getString(R.string.squad_microphone_failed))
        }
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
            TalkStatus.Waiting -> if (!squadOpen()) message(resources.getString(R.string.squad_talk_waiting))
            TalkStatus.NotSent -> message(resources.getString(R.string.squad_talk_not_sent))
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
private fun SquadProblem.text(): Int = when (this) {
    SquadProblem.NoConnection -> R.string.squad_problem_no_connection
    SquadProblem.SquadGone -> R.string.squad_problem_gone
    SquadProblem.SquadFull -> R.string.squad_problem_full
    SquadProblem.TooManyWaiting -> R.string.squad_problem_waiting
    SquadProblem.TooManyRequests -> R.string.squad_problem_too_many
    SquadProblem.AlreadyAnswered -> R.string.squad_problem_answered
    SquadProblem.NotAllowed -> R.string.squad_problem_not_allowed
    SquadProblem.LookNotSaved -> R.string.squad_problem_look
    SquadProblem.NewNameNotSaved -> R.string.squad_problem_new_name
    SquadProblem.TooManySquads -> R.string.squad_problem_too_many_squads
}
