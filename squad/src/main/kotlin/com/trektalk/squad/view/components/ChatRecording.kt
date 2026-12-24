package com.trektalk.squad.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardSign
import com.trektalk.design.components.part
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TouchSize
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.MAX_VOICE_MESSAGE_SECONDS
import com.trektalk.squad.R

/** The finger must go so far to throw the recording away, or to go on without it. */
internal val CancelWay = 110.dp
internal val LockWay = 72.dp

/** What can be done with a voice message while it is made. */
internal class RecordWays(
    /** The finger is down. False if the microphone is not allowed yet. */
    val onStart: () -> Boolean = { true },
    /** Without a finger, for screen readers and whoever cannot hold. */
    val onStartFree: () -> Unit = {},
    val onRelease: () -> Unit = {},
    val onLock: () -> Unit = {},
    val onStop: () -> Unit = {},
    /** The button is gone under the finger. */
    val onLost: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onSend: () -> Unit = {},
)

/** How far the finger slid from where it came down. To the side where the line begins, and up. Both count from 0. */
internal class Slide {
    var back by mutableStateOf(0f)
    var up by mutableStateOf(0f)

    fun reset() {
        back = 0f
        up = 0f
    }
}

/**
 * Held to record. While something else has the sound it is pale, and a touch tells why. It stays in its place while the
 * field beside it makes way, so the finger never loses it.
 */
@Composable
internal fun RecordKey(
    slide: Slide, isHeld: Boolean, isFree: Boolean, ways: RecordWays, modifier: Modifier = Modifier,
) {
    val page = LocalPageColors.current
    val newest by rememberUpdatedState(ways)
    val haptics = LocalHapticFeedback.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val description = stringResource(R.string.chat_record)
    val free = stringResource(R.string.chat_record_free)
    Box(
        modifier.size(TouchSize.button)
            .semantics {
                role = Role.Button
                contentDescription = description
                onClick(free) {
                    newest.onStartFree()
                    true
                }
            }
            .pointerInput(isRtl) {
                awaitRecording(
                    slide, isRtl, { newest }, feel = haptics::performHapticFeedback,
                )
            }
            .background(if (isHeld) page.key else page.tile, RoundedCornerShape(20.dp)),
        Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_chat_mic), null, Modifier.size(28.dp),
            tint = when {
                isHeld -> page.onKey
                isFree -> page.content
                else -> page.quiet
            },
        )
    }
}

private suspend fun PointerInputScope.awaitRecording(
    slide: Slide, isRtl: Boolean, ways: () -> RecordWays, feel: (HapticFeedbackType) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    down.consume()
    if (!ways().onStart()) return@awaitEachGesture
    feel(HapticFeedbackType.LongPress)
    var isOver = false
    try {
        while (!isOver) {
            val finger = awaitPointerEvent().changes.find { it.id == down.id } ?: break
            // The button goes away under the finger. Compose says so with a finger that was lifted and is used already.
            if (!finger.pressed && finger.isConsumed) break
            finger.consume()
            val way = finger.position - down.position
            slide.follow(way, isRtl)
            when {
                !finger.pressed -> {
                    isOver = true
                    ways().onRelease()
                }

                slide.back >= CancelWay.toPx() -> {
                    isOver = true
                    feel(HapticFeedbackType.Reject)
                    ways().onDiscard()
                }

                slide.up >= LockWay.toPx() -> {
                    isOver = true
                    feel(HapticFeedbackType.Confirm)
                    ways().onLock()
                }
            }
        }
    } finally {
        slide.reset()
        // The chat was left, the phone was turned, or something else took the sound. What was recorded is not sent.
        if (!isOver) ways().onLost()
    }
}

private fun Slide.follow(way: Offset, isRtl: Boolean) {
    back = (if (isRtl) way.x else -way.x).coerceAtLeast(0f)
    up = (-way.y).coerceAtLeast(0f)
}

/** Stands in the place of the field while a finger holds the microphone. */
@Composable
internal fun HeldStrip(recording: () -> Recording?, slide: Slide, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seconds = recording()?.seconds ?: 0
    Row(
        modifier.fillMaxWidth().heightIn(min = TouchSize.button)
            .background(page.card, RoundedCornerShape(TouchSize.button / 2)).padding(horizontal = 20.dp),
        Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
    ) {
        // Screen readers would otherwise read every second.
        val says = stringResource(R.string.chat_recording)
        Text(
            lengthText(seconds),
            Modifier.clearAndSetSemantics {
                contentDescription = says
                liveRegion = LiveRegionMode.Polite
            },
            page.content, style = MaterialTheme.typography.titleSmall,
        )
        Row(
            Modifier.weight(1f).graphicsLayer {
                val way = slide.back
                translationX = (if (isRtl) way else -way) * 0.5f
                alpha = 1 - part(way, 0f, CancelWay.toPx()) * 0.8f
            },
            Arrangement.End, Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(DesignR.drawable.ic_chevron), null,
                Modifier.size(20.dp).graphicsLayer { rotationZ = 180f }, tint = page.quiet,
            )
            Text(
                stringResource(R.string.chat_slide_to_cancel), color = page.quiet, maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Above the finger: the way up, to go on without holding. */
@Composable
internal fun LockHint(slide: Slide, modifier: Modifier = Modifier) {
    val page = LocalPageColors.current
    Column(
        modifier.graphicsLayer { translationY = -slide.up * 0.4f }.clearAndSetSemantics { }
            .size(TouchSize.button, 72.dp).background(page.card, RoundedCornerShape(20.dp))
            // A message in either colour can lie behind it.
            .border(2.dp, page.ground, RoundedCornerShape(20.dp)),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_chat_lock), null, Modifier.size(26.dp), tint = page.content)
        Icon(
            painterResource(R.drawable.ic_chat_open), null, Modifier.size(20.dp).graphicsLayer { rotationZ = 180f },
            tint = page.content,
        )
    }
}

/** So many bars fit beside the buttons. */
private const val LIVE_BARS = 34

/** A recording that goes on without a finger, or has stopped and waits. */
@Composable
internal fun RecordingCard(recording: () -> Recording?, ways: RecordWays, modifier: Modifier = Modifier) {
    val now = recording() ?: return
    val page = LocalPageColors.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 90.dp).background(page.card, RoundedCornerShape(28.dp))
            .padding(horizontal = 10.dp, vertical = Space.s),
        Arrangement.spacedBy(Space.xs), Alignment.CenterVertically,
    ) {
        CardSign(R.drawable.ic_squad_bin, stringResource(R.string.chat_throw_away), ways.onDiscard)
        Column(Modifier.weight(1f).padding(horizontal = Space.xs)) {
            Wave(rememberLevels(recording), { 1f }, Modifier.fillMaxWidth().height(30.dp))
            val state = stringResource(if (now.isStopped) R.string.chat_recorded else R.string.chat_recording)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.chat_recording_time, state, lengthText(now.seconds)),
                    Modifier.clearAndSetSemantics {
                        contentDescription = state
                        liveRegion = LiveRegionMode.Polite
                    },
                    page.content, style = MaterialTheme.typography.labelMedium,
                )
                if (!now.isStopped) {
                    val left = (MAX_VOICE_MESSAGE_SECONDS - now.seconds).coerceAtLeast(0)
                    Text(
                        stringResource(R.string.chat_seconds_left, left), color = page.quiet,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        if (!now.isStopped) {
            ChatKey(
                R.drawable.ic_chat_stop, stringResource(R.string.chat_stop_recording), ways.onStop,
                size = TouchSize.least, ground = page.tile, sign = page.content,
            )
        }
        ChatKey(
            R.drawable.ic_chat_send, stringResource(R.string.chat_send), ways.onSend,
        )
    }
}

/** The loudness of the last moments, the newest at the end. */
@Composable
private fun rememberLevels(recording: () -> Recording?): List<Float> {
    val levels = remember { mutableStateListOf<Float>() }
    val newest by rememberUpdatedState(recording)
    LaunchedEffect(Unit) {
        snapshotFlow { newest() }.collect {
            if (it != null && !it.isStopped) {
                levels += it.level
                if (levels.size > LIVE_BARS) levels.removeAt(0)
            }
        }
    }
    return List((LIVE_BARS - levels.size).coerceAtLeast(0)) { 0f } + levels
}
