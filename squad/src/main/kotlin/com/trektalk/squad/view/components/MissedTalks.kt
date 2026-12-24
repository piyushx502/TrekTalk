package com.trektalk.squad.view.components

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.Key
import com.trektalk.design.components.KeyDefaults
import com.trektalk.design.components.RulerHeight
import com.trektalk.design.components.SectionTitle
import com.trektalk.design.components.alongRuler
import com.trektalk.design.components.drawRuler
import com.trektalk.design.components.scrollsVisibly
import com.trektalk.design.theme.Line
import com.trektalk.design.theme.LocalDeckColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.squad.R

/** One talk and the start of the next. The others are reached by scrolling, or they would push the squad away. */
private val ListMost = 100.dp

@Composable
internal fun MissedTalks(
    talks: List<MissedTalk>, playing: TalkId?, onPlayOrStop: (MissedTalk) -> Unit, modifier: Modifier = Modifier,
) = Column(modifier, Arrangement.spacedBy(Space.s)) {
    SectionTitle(stringResource(R.string.missed_talks))
    Column(
        Modifier.weight(1f, fill = false)
            .heightIn(max = ListMost)
            .scrollsVisibly(LocalDeckColors.current.quietContent, outside = Space.m),
        Arrangement.spacedBy(Space.m),
    ) {
        for (talk in talks) {
            val id = TalkId(talk.senderId, talk.talkId)
            key(id) { MissedTalkRow(talk, isPlaying = playing == id, onPlay = { onPlayOrStop(talk) }) }
        }
    }
}

@Composable
private fun MissedTalkRow(talk: MissedTalk, isPlaying: Boolean, onPlay: () -> Unit) {
    val name = talk.name ?: stringResource(DesignR.string.someone)
    val isNew = talk.state == RecordingState.New
    val type = MaterialTheme.typography
    val deck = LocalDeckColors.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.m), Alignment.CenterVertically) {
        Key(
            onPlay, Modifier.size(TouchSize.button), colors = if (isPlaying) KeyDefaults.main() else KeyDefaults.pale(),
            description = stringResource(if (isPlaying) R.string.stop_person else R.string.play_person, name),
            padding = PaddingValues(0.dp),
        ) {
            Box(Modifier.size(28.dp), Alignment.Center) {
                Icon(painterResource(if (isPlaying) DesignR.drawable.ic_stop else DesignR.drawable.ic_play), null)
            }
        }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
            val time = DateUtils.formatDateTime(LocalContext.current, talk.time * 1000, DateUtils.FORMAT_SHOW_TIME)
            val details = @Composable { modifier: Modifier ->
                Text(
                    stringResource(R.string.talk_details, time, (talk.lengthMillis + 999) / 1000), modifier,
                    color = deck.quietContent, style = type.bodyMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Text(
                    if (isNew) stringResource(R.string.with_dot, name, stringResource(R.string.new_talk)) else name,
                    Modifier.weight(1f).alignByBaseline(),
                    fontWeight = if (isNew) null else FontWeight.Normal, style = type.titleSmall,
                )
                if (!isTextLarge()) details(Modifier.alignByBaseline())
            }
            if (isTextLarge()) details(Modifier)
            LengthRuler(talk.lengthMillis, isFull = isNew, Modifier.padding(top = Space.xs))
        }
    }
}

/** How long a talk is, on the same 15 seconds as the own one. One that was played is only an outline. */
@Composable
private fun LengthRuler(lengthMillis: Int, isFull: Boolean, modifier: Modifier) {
    val color = LocalDeckColors.current.content
    Canvas(modifier.fillMaxWidth().height(RulerHeight + 12.dp).clearAndSetSemantics { }) {
        val top = size.height - RulerHeight.toPx()
        val length = size.width * (lengthMillis / 1000f / MAX_TALK_SECONDS).coerceIn(0f, 1f)
        if (isFull) {
            drawRect(color, Offset(alongRuler(0f, length), 0f), Size(length, top))
        } else {
            val line = Line.strong.toPx()
            val inner = Size((length - line).coerceAtLeast(0f), (top - line).coerceAtLeast(0f))
            drawRect(color, Offset(alongRuler(line / 2, inner.width), line / 2), inner, style = Stroke(line))
        }
        drawRuler(MAX_TALK_SECONDS, LONG_MARK, color, top)
    }
}
