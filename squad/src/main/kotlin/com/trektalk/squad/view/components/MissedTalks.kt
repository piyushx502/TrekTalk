package com.trektalk.squad.view.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.domain.voice.TalkId
import com.trektalk.squad.R

/** So many of the talks are in sight at once. */
private const val FIRST_TALKS = 3

@Composable
internal fun MissedTalks(talks: List<MissedTalk>, playing: TalkId?, onPlayOrStop: (MissedTalk) -> Unit) = SheetCard {
    CardTitle(stringResource(R.string.squad_missed))
    FirstFew(talks, FIRST_TALKS) { talk ->
        val id = TalkId(talk.senderId, talk.talkId)
        key(id) { MissedTalkRow(talk, isPlaying = playing == id, onPlay = { onPlayOrStop(talk) }) }
    }
}

@Composable
private fun MissedTalkRow(talk: MissedTalk, isPlaying: Boolean, onPlay: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(Space.m),
    Alignment.CenterVertically,
) {
    val page = LocalPageColors.current
    val name = talk.name ?: stringResource(DesignR.string.someone)
    val isNew = talk.state == RecordingState.New
    val action = stringResource(if (isPlaying) R.string.squad_stop_person else R.string.squad_play_person, name)
    // One that was played is quieter. The word "New" says the same.
    val isStrong = isNew || isPlaying
    Box(
        Modifier.size(TouchSize.least).semantics { contentDescription = action }
            .clickable(null, indication = null, role = Role.Button, onClick = onPlay)
            .background(if (isStrong) page.key else page.tile, RoundedCornerShape(18.dp)),
        Alignment.Center,
    ) {
        Icon(
            painterResource(if (isPlaying) DesignR.drawable.ic_stop else DesignR.drawable.ic_play), null,
            Modifier.size(26.dp), if (isStrong) page.onKey else page.content,
        )
    }
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
        val time = DateUtils.formatDateTime(LocalContext.current, talk.time * 1000, DateUtils.FORMAT_SHOW_TIME)
        val details = stringResource(R.string.squad_missed_details, time, (talk.lengthMillis + 999) / 1000)
        Text(name, color = page.content, style = MaterialTheme.typography.titleSmall)
        Text(
            if (isNew) stringResource(R.string.squad_missed_new, details) else details, color = page.quiet,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
