package com.trektalk.squad.view.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.R
import kotlinx.coroutines.delay

/** That a talk was sent is only interesting at this moment. */
private const val SENT_MILLIS = 5_000L
private const val GROW_MILLIS = 300

/**
 * Who is talking, and what became of the own talk. It stands just above the tabs, near Talk, so nothing above it moves.
 * It is always there, also without a text, so that screen readers notice a new one.
 */
@Composable
internal fun VoiceLine(state: VoiceState) {
    var isSentOver by rememberSaveable { mutableStateOf(state.status == TalkStatus.Sent) }
    LaunchedEffect(state.status) {
        if (state.status == TalkStatus.Sent) {
            if (!isSentOver) delay(SENT_MILLIS)
            isSentOver = true
        } else {
            isSentOver = false
        }
    }
    val text = voiceText(state, isSentOver)
    Box(
        Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(horizontal = Space.l)
            .animateContentSize(tween(GROW_MILLIS)).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (text != null) {
            val page = LocalPageColors.current
            Box(
                Modifier.padding(vertical = Space.s).fillMaxWidth().background(page.tile, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = Space.m),
            ) {
                if (state.speaker == null && state.status == TalkStatus.NotSent) {
                    ProblemLine(text)
                } else {
                    Text(text, color = page.content, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

@Composable
private fun voiceText(state: VoiceState, isSentOver: Boolean): String? {
    val speaker = state.speaker
    if (speaker != null) {
        return stringResource(R.string.squad_is_talking, speaker.name ?: stringResource(DesignR.string.someone))
    }
    if (state.isTalking || state.isBusy) return null
    return when (state.status) {
        TalkStatus.Waiting -> stringResource(R.string.squad_talk_waiting)
        TalkStatus.Sent -> if (isSentOver) null else stringResource(R.string.squad_talk_sent)
        TalkStatus.NotSent -> stringResource(R.string.squad_talk_not_sent)
        null -> null
    }
}
