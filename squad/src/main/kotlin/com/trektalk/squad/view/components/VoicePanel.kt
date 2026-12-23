package com.trektalk.squad.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Deck
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.TalkStatus
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.R

/**
 * What there is to hear and to know about talking: the talks that were missed, who is talking, and what became of the
 * own talk. The key itself is in the middle of the tabs.
 */
@Composable
internal fun VoicePanel(state: VoiceState, missed: List<MissedTalk>, onPlayOrStop: (MissedTalk) -> Unit) = Deck {
    Column(
        Modifier.align(Alignment.CenterHorizontally).widthIn(max = MaxWidth.action).fillMaxWidth()
            .padding(horizontal = Space.l, vertical = Space.m),
        Arrangement.spacedBy(Space.s),
    ) {
        if (missed.isNotEmpty()) {
            MissedTalks(missed, state.playing, onPlayOrStop, Modifier.weight(1f, fill = false))
        }
        VoiceLine(
            voiceText(state), isProblem = !state.isChannelBusy() && state.status == TalkStatus.NotSent,
            isLarge = state.speaker != null && missed.isEmpty(),
            // With large text the missed talks need the room more.
            isLowWhenEmpty = missed.isNotEmpty() && isTextLarge(),
        )
    }
}

private fun VoiceState.isChannelBusy() = speaker != null || isTalking || isBusy

@Composable
private fun voiceText(state: VoiceState): String {
    val speaker = state.speaker
    return when {
        speaker != null -> stringResource(R.string.is_talking, speaker.name ?: stringResource(DesignR.string.someone))
        state.isChannelBusy() -> ""
        state.status == TalkStatus.Waiting -> stringResource(R.string.talk_waiting)
        state.status == TalkStatus.Sent -> stringResource(R.string.talk_sent)
        state.status == TalkStatus.NotSent -> stringResource(R.string.talk_not_sent)
        else -> ""
    }
}

/** Always as high as one line, also without a text, and always there, so that screen readers notice a new text. */
@Composable
private fun VoiceLine(text: String, isProblem: Boolean, isLarge: Boolean, isLowWhenEmpty: Boolean) = Row(
    // A long text in a low window scrolls.
    Modifier.fillMaxWidth().then(if (isLowWhenEmpty && text.isEmpty()) Modifier.height(Space.xs) else Modifier)
        .verticalScroll(rememberScrollState()),
    Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
) {
    val deck = LocalDeckColors.current
    if (isProblem) Icon(painterResource(DesignR.drawable.ic_warning), null, Modifier.size(20.dp), tint = deck.content)
    Text(
        text, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, deck.content,
        style = MaterialTheme.typography.run { if (isLarge) titleLarge else titleSmall },
    )
}
