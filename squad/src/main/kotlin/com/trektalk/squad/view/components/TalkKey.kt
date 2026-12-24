package com.trektalk.squad.view.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.vibrate
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R

/** What the button in the middle of the tabs is at the moment. */
sealed interface TalkLook {
    /** Without a squad it leads to one. */
    data object Join : TalkLook
    data object Ready : TalkLook

    /** Somebody else is talking, or a missed talk is playing. */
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
 * Talking works the same on every tab, so this stands above them. It asks for the microphone, and vibrates when a talk
 * starts and ends.
 */
@Composable
fun rememberTalkKey(
    viewModel: SquadViewModel, voiceViewModel: VoiceViewModel, onMessage: (String) -> Unit, onOpenSquad: () -> Unit,
): TalkKey {
    val squad by viewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    val hasSquad = squad.canTalk
    val message by rememberUpdatedState(onMessage)
    val refused by rememberUpdatedState(stringResource(R.string.microphone_refused))
    val start = rememberTalkAction(voiceViewModel::startTalking, onRefused = { message(refused) })
    TalkVibration(voice.isTalking)
    // Somebody who was removed from the squad has nobody to talk to.
    LaunchedEffect(hasSquad) { if (!hasSquad) voiceViewModel.stopTalking() }
    val look = talkLook(hasSquad, voice)
    val whyBusy = whyBusy(voice)
    return TalkKey(
        look,
        description = when (look) {
            TalkLook.Join -> stringResource(R.string.join_squad)
            TalkLook.Ready -> stringResource(R.string.hold_to_talk)
            TalkLook.Busy -> stringResource(R.string.channel_busy)
            is TalkLook.Talking -> stringResource(R.string.seconds_left, look.secondsLeft)
        },
        action = when (look) {
            TalkLook.Ready -> stringResource(R.string.start_talking)
            is TalkLook.Talking -> stringResource(R.string.stop_talking)
            else -> null
        },
        onStart = start,
        onStop = voiceViewModel::stopTalking,
        onTap = {
            when (look) {
                TalkLook.Join -> onOpenSquad()
                TalkLook.Busy -> onMessage(whyBusy)
                else -> Unit
            }
        },
    )
}

internal fun talkLook(hasSquad: Boolean, voice: VoiceState): TalkLook {
    val secondsLeft = voice.secondsLeft
    return when {
        !hasSquad -> TalkLook.Join
        secondsLeft != null -> TalkLook.Talking(secondsLeft)
        voice.isChannelTaken -> TalkLook.Busy
        else -> TalkLook.Ready
    }
}

@Composable
private fun whyBusy(voice: VoiceState): String {
    val speaker = voice.speaker
    return when {
        speaker != null -> stringResource(R.string.is_talking, speaker.name ?: stringResource(DesignR.string.someone))
        voice.playing != null -> stringResource(R.string.missed_is_playing)
        else -> stringResource(R.string.channel_busy)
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
