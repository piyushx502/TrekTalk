package com.trektalk.squad.view.components

import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.vibrate
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.MAX_TALK_PACKETS
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R

/** How long a talk can be. */
const val MAX_TALK_SECONDS = MAX_TALK_PACKETS * OPUS_PACKET_MILLIS / 1000

/** What the button in the middle of the tabs is at the moment. */
sealed interface TalkLook {
    /** This phone is in no squad. */
    data object Join : TalkLook
    data object Ready : TalkLook

    /** Somebody else is talking, a message is playing, or no squad would hear this phone. */
    data object Busy : TalkLook
    data class Talking(val secondsLeft: Int) : TalkLook
}

/** What the tabs need to know about talking. [description] and [action] are for screen readers. */
class TalkKey(
    val look: TalkLook,
    val description: String,
    val action: String?,
    /** When a finger comes down while the look is [TalkLook.Ready]. */
    val onStart: () -> Unit,
    /** When it is lifted or slides off. */
    val onStop: () -> Unit,
    /** After a tap in the other looks. */
    val onTap: () -> Unit,
)

/**
 * Held to talk, or tapped in the other looks. It must never move or change its size, so that a talk does not end by
 * itself while a finger lies on it. [onHeld] is told when the finger comes and goes.
 */
fun Modifier.heldToTalk(description: String, key: () -> TalkKey, onHeld: (Boolean) -> Unit): Modifier =
    // With a screen reader, one tap starts and the next one stops, because holding is not possible.
    semantics {
        role = Role.Button
        contentDescription = description
        onClick(key().action) {
            when (key().look) {
                TalkLook.Ready -> key().onStart()
                is TalkLook.Talking -> key().onStop()
                else -> key().onTap()
            }
            true
        }
    }.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown()
            val first = key().look
            if (first is TalkLook.Talking) return@awaitEachGesture
            val isTalk = first == TalkLook.Ready
            if (isTalk) key().onStart()
            onHeld(true)
            var isTap = false
            try {
                isTap = waitForUpOrCancellation() != null
            } finally {
                onHeld(false)
                if (isTalk) key().onStop() // Also if the button disappears while it is held.
            }
            if (isTap && !isTalk) key().onTap()
        }
    }

/**
 * Talking works the same on every tab, so this stands above them. It asks for the microphone, and vibrates when a talk
 * starts and ends.
 */
@Composable
fun rememberTalkKey(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, onOpenSquad: () -> Unit,
): TalkKey {
    val squad by viewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    val canTalk = squad.talkRoomId != null
    val message by rememberUpdatedState(onMessage)
    val refused by rememberUpdatedState(stringResource(R.string.squad_microphone_refused))
    val microphone = rememberMicrophone(sosButton, onRefused = { message(refused) })
    TalkVibration(voice.isTalking)
    // Somebody who was removed from the squad has nobody to talk to.
    LaunchedEffect(canTalk) { if (!canTalk) voiceViewModel.stopTalking() }
    val look = talkLook(squad, voice)
    val whyNot = whyNoTalk(squad)?.let { stringResource(it) } ?: whyBusy(voice)
    return TalkKey(
        look,
        description = when (look) {
            TalkLook.Join -> stringResource(R.string.squad_join_one)
            TalkLook.Ready -> stringResource(R.string.squad_hold_to_talk)
            is TalkLook.Talking -> stringResource(R.string.squad_seconds_left, look.secondsLeft)
            else -> whyNot
        },
        action = when (look) {
            TalkLook.Ready -> stringResource(R.string.squad_start_talking)
            is TalkLook.Talking -> stringResource(R.string.squad_stop_talking)
            else -> null
        },
        onStart = { if (microphone.isAllowed()) voiceViewModel.startTalking() },
        onStop = voiceViewModel::stopTalking,
        onTap = {
            when (look) {
                TalkLook.Join -> onOpenSquad()
                TalkLook.Busy -> onMessage(whyNot)
                else -> Unit
            }
        },
    )
}

internal fun talkLook(squad: SquadState, voice: VoiceState): TalkLook {
    val secondsLeft = voice.secondsLeft
    return when {
        squad.squads.isEmpty() && squad.isKnown -> TalkLook.Join
        squad.talkRoomId == null -> TalkLook.Busy
        secondsLeft != null -> TalkLook.Talking(secondsLeft)
        voice.isChannelTaken -> TalkLook.Busy
        else -> TalkLook.Ready
    }
}

/** Why no squad would hear this phone, or null if one does. */
@StringRes
internal fun whyNoTalk(state: SquadState): Int? = when {
    state.talkRoomId != null -> null
    !state.isSetUp -> R.string.squad_not_set_up
    state.squads.isEmpty() -> R.string.squad_talk_needs_squad
    !state.isRecording -> R.string.squad_talk_needs_trek
    state.company == TrekCompany.OnlyMe -> R.string.squad_talk_only_me
    else -> R.string.squad_talk_no_company
}

@Composable
internal fun whyBusy(voice: VoiceState): String {
    val speaker = voice.speaker
    return when {
        speaker != null ->
            stringResource(R.string.squad_is_talking, speaker.name ?: stringResource(DesignR.string.someone))

        voice.playing != null -> stringResource(R.string.squad_missed_is_playing)
        else -> stringResource(R.string.squad_channel_busy)
    }
}

@Composable
private fun TalkVibration(isTalking: Boolean) {
    val context = LocalContext.current
    var wasTalking by rememberSaveable { mutableStateOf(isTalking) }
    LaunchedEffect(isTalking) {
        if (isTalking != wasTalking) context.vibrate(if (isTalking) 60 else 30)
        wasTalking = isTalking
    }
}
