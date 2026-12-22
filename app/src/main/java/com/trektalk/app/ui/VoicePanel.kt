package com.trektalk.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.app.R
import com.trektalk.app.data.MissedTalk
import com.trektalk.app.data.VoiceState
import com.trektalk.app.voice.TalkStatus
import com.trektalk.app.voice.Voice

@Composable
fun VoicePanel(voice: Voice, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val secondsLeft by voice.secondsLeft.collectAsStateWithLifecycle()
    val status by voice.status.collectAsStateWithLifecycle()
    val speaker by voice.speaker.collectAsStateWithLifecycle()
    val busy by voice.busy.collectAsStateWithLifecycle()
    val playing by voice.playing.collectAsStateWithLifecycle()
    var explaining by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refused = !it }

    val isTalking = secondsLeft != null
    var wasTalking by remember { mutableStateOf(false) }
    LaunchedEffect(isTalking) {
        if (isTalking != wasTalking) context.vibrate(if (isTalking) 60 else 30)
        wasTalking = isTalking
    }

    val someone = stringResource(R.string.someone)
    Column(modifier) {
        val line = when {
            speaker != null -> stringResource(R.string.is_talking, speaker?.name ?: someone)
            isTalking || busy -> ""
            status == TalkStatus.Waiting -> stringResource(R.string.talk_waiting)
            status == TalkStatus.Sent -> stringResource(R.string.talk_sent)
            status == TalkStatus.NotSent -> stringResource(R.string.talk_not_sent)
            else -> ""
        }
        Text(
            line,
            style = MaterialTheme.typography.bodyMedium,
            color = if (status == TalkStatus.NotSent && speaker == null) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(bottom = 4.dp),
        )
        TalkButton(
            text = when {
                secondsLeft != null -> stringResource(R.string.seconds_left, secondsLeft ?: 0)
                busy || playing != null -> stringResource(R.string.channel_busy)
                else -> stringResource(R.string.hold_to_talk)
            },
            isTalking = isTalking,
            isEnabled = isTalking || !(busy || playing != null),
            onPress = { if (context.mayRecord()) voice.startTalking() else explaining = true },
            onRelease = voice::stopTalking,
        )
    }

    if (explaining) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            title = { Text(stringResource(R.string.microphone_title)) },
            text = { Text(stringResource(if (refused) R.string.microphone_refused else R.string.microphone_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        explaining = false
                        if (refused) context.openAppSettings() else request.launch(Manifest.permission.RECORD_AUDIO)
                    },
                ) { Text(stringResource(if (refused) R.string.open_settings else R.string.allow)) }
            },
            dismissButton = {
                TextButton(onClick = { explaining = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun TalkButton(
    text: String, isTalking: Boolean, isEnabled: Boolean, onPress: () -> Unit, onRelease: () -> Unit,
) {
    val enabled by rememberUpdatedState(isEnabled)
    val talking by rememberUpdatedState(isTalking)
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val colors = MaterialTheme.colorScheme
    Surface(
        color = when {
            isTalking -> colors.error
            isEnabled -> colors.primary
            else -> colors.surfaceVariant
        },
        contentColor = when {
            isTalking -> colors.onError
            isEnabled -> colors.onPrimary
            else -> colors.onSurfaceVariant
        },
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            // With a screen reader, one tap starts and the next one stops, because holding is not possible.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick { if (talking) release() else if (enabled) press(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    if (!enabled || talking) return@awaitEachGesture
                    press()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        release() // Also if the button disappears while it is held.
                    }
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
            Text(text, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun MissedTalkRow(talk: MissedTalk, isPlaying: Boolean, onPlay: () -> Unit) {
    val context = LocalContext.current
    ListItem(
        headlineContent = {
            Text(
                talk.name ?: stringResource(R.string.someone),
                fontWeight = if (talk.state == VoiceState.New) FontWeight.Bold else null,
            )
        },
        overlineContent = if (talk.state == VoiceState.New) {
            { Text(stringResource(R.string.new_talk), color = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        supportingContent = {
            val time = DateUtils.formatDateTime(context, talk.time * 1000, DateUtils.FORMAT_SHOW_TIME)
            Text(stringResource(R.string.talk_details, time, (talk.lengthMillis + 999) / 1000))
        },
        trailingContent = {
            TextButton(onClick = onPlay) { Text(stringResource(if (isPlaying) R.string.stop else R.string.play)) }
        },
    )
}

private fun Context.mayRecord() =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun Context.vibrate(millis: Long) = getSystemService(Vibrator::class.java)
    .vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))

private fun Context.openAppSettings() = startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
)
