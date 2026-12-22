package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.vibrate
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.R

@Composable
internal fun VoicePanel(state: VoiceState, onTalk: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isTalking = state.isTalking
    var wasTalking by remember { mutableStateOf(false) }
    LaunchedEffect(isTalking) {
        if (isTalking != wasTalking) context.vibrate(if (isTalking) 60 else 30)
        wasTalking = isTalking
    }

    val speaker = state.speaker
    Column(modifier) {
        val line = when {
            speaker != null ->
                stringResource(R.string.is_talking, speaker.name ?: stringResource(DesignR.string.someone))
            isTalking || state.isBusy -> ""
            state.status == TalkStatus.Waiting -> stringResource(R.string.talk_waiting)
            state.status == TalkStatus.Sent -> stringResource(R.string.talk_sent)
            state.status == TalkStatus.NotSent -> stringResource(R.string.talk_not_sent)
            else -> ""
        }
        Text(
            line,
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.status == TalkStatus.NotSent && speaker == null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(bottom = 4.dp),
        )
        val secondsLeft = state.secondsLeft
        TalkButton(
            text = when {
                secondsLeft != null -> stringResource(R.string.seconds_left, secondsLeft)
                state.isChannelTaken -> stringResource(R.string.channel_busy)
                else -> stringResource(R.string.hold_to_talk)
            },
            isTalking = isTalking,
            isEnabled = isTalking || !state.isChannelTaken,
            onPress = onTalk,
            onRelease = onStop,
        )
    }
}
