package com.trektalk.squad.view.components

import android.text.format.DateUtils
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.trektalk.design.R as DesignR
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.squad.R

@Composable
internal fun MissedTalkRow(talk: MissedTalk, isPlaying: Boolean, onPlay: () -> Unit) {
    val context = LocalContext.current
    ListItem(
        headlineContent = {
            Text(
                talk.name ?: stringResource(DesignR.string.someone),
                fontWeight = if (talk.state == RecordingState.New) FontWeight.Bold else null,
            )
        },
        overlineContent = if (talk.state == RecordingState.New) {
            { Text(stringResource(R.string.new_talk), color = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        supportingContent = {
            val time = DateUtils.formatDateTime(context, talk.time * 1000, DateUtils.FORMAT_SHOW_TIME)
            Text(stringResource(R.string.talk_details, time, (talk.lengthMillis + 999) / 1000))
        },
        trailingContent = {
            TextButton(onClick = onPlay) {
                Text(stringResource(if (isPlaying) R.string.stop else R.string.play))
            }
        },
    )
}
