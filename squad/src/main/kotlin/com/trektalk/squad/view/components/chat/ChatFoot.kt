package com.trektalk.squad.view.components.chat

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.FlowRoomOf
import com.trektalk.design.theme.*
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.squad.R
import com.trektalk.squad.view.components.Staying
import com.trektalk.squad.view.components.talk.*

/** A window this low has no room for the field and the live key below each other. */
private val LowWindow = 480.dp
private val LiveHeight = 60.dp

/** What can be done below the messages. */
internal class WriteWays(
    val onText: (TextFieldValue) -> Unit,
    val onSend: () -> Unit,
    val onStopReply: () -> Unit,
    /** Opens the choice between a photo and the own place. */
    val onAdd: () -> Unit,
    /** The finger is down. False if nothing can be recorded, such as before the microphone is allowed. */
    val onRecord: () -> Boolean,
    /** Without a finger, for screen readers and whoever cannot hold. */
    val onRecordFree: () -> Unit,
    /** The button is gone under the finger. */
    val onRecordLost: () -> Unit,
    /** What can be done with the recording after that. */
    val record: RecordWays,
    /** Nobody is talking live. */
    val isSoundFree: Boolean,
)

/**
 * The field with its keys, or a recording in its place. [talk] is null unless a trek with this squad is running, and
 * then the key to talk live stands below. While somebody types it makes way for the keyboard.
 */
@Composable
internal fun ChatFoot(
    text: TextFieldValue, reply: ChatEntry.Message?, recording: () -> Recording?, talk: TalkKey?, ways: WriteWays,
    focus: FocusRequester,
) {
    var isFingerDown by remember { mutableStateOf(false) }
    val slide = remember { Slide() }
    val now = recording()
    val isWaiting = now != null && (now.isLocked || now.isStopped)
    // The recording begins a moment after the finger came down.
    val isHeld = !isWaiting && (isFingerDown || now != null)
    val isTyping = isKeyboardOpen()
    val live = talk?.takeIf { !isTyping || it.look is TalkLook.Talking }
    val isLow = LocalWindowInfo.current.containerDpSize.height < LowWindow
    val canTalk = now == null && !isFingerDown
    Column(
        Modifier.widthIn(max = MaxWidth.list).fillMaxWidth()
            .padding(start = Space.l, end = Space.l, top = Space.xs, bottom = Space.m),
    ) {
        // Its room below is inside, so that it opens and closes with it.
        FlowRoomOf(reply) {
            Staying(reply == null, Modifier.padding(bottom = Space.m)) { ReplyStrip(it, ways.onStopReply) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) {
                if (isWaiting) {
                    RecordingCard(recording, ways.record)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.weight(1f)) {
                            if (isHeld) {
                                HeldStrip(recording, slide)
                            } else {
                                val field = Modifier.focusRequester(focus)
                                MessageField(text, ways.onText, field, onAdd = ways.onAdd)
                            }
                        }
                        SendOrRecord(text.text.isNotBlank() && !isHeld, isHeld, slide, ways) { isFingerDown = it }
                    }
                }
            }
            if (live != null && isLow) LiveKey(live, canTalk, Modifier.widthIn(max = 260.dp))
        }
        if (live != null && !isLow) LiveKey(live, canTalk, Modifier.padding(top = Space.m).fillMaxWidth())
    }
}

/** Not the height itself, which changes with every picture while the keyboard comes. */
@Composable
private fun isKeyboardOpen(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val isOpen by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    return isOpen
}

/** The key beside the field: Send as soon as there are words, otherwise the microphone. */
@Composable
private fun SendOrRecord(
    canSend: Boolean, isHeld: Boolean, slide: Slide, ways: WriteWays, onFinger: (Boolean) -> Unit,
) = Box(contentAlignment = Alignment.BottomCenter) {
    Crossfade(canSend, animationSpec = Flow.open(), label = "send") { isSend ->
        // The key that goes cannot be pressed any more.
        Staying(isSend != canSend) {
            if (isSend) {
                ChatKey(R.drawable.ic_chat_send, stringResource(R.string.chat_send), ways.onSend)
            } else {
                RecordKey(slide, isHeld, ways, onFinger)
            }
        }
    }
    if (isHeld) LockHint(slide, Modifier.aboveKey())
}

/** It lies over the messages and takes no room, so nothing moves under the finger. */
private fun Modifier.aboveKey() = layout { hint, limits ->
    val placed = hint.measure(limits.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(placed.width, 0) { placed.place(0, -placed.height - (TouchSize.button + Space.m).roundToPx()) }
}

/** Held to talk to the squad of the trek at once. It is wide and dark, and the key for a message is small and light. */
@Composable
internal fun LiveKey(talk: TalkKey, isFree: Boolean, modifier: Modifier = Modifier) {
    val busy = stringResource(R.string.chat_live_busy_recording)
    val shown = if (isFree || talk.look is TalkLook.Talking) {
        talk
    } else {
        TalkKey(TalkLook.Busy, busy, null, onStart = {}, onStop = {}, onTap = {})
    }
    val key by rememberUpdatedState(shown)
    var isHeld by remember { mutableStateOf(false) }
    val page = LocalPageColors.current
    val isReady = shown.look == TalkLook.Ready
    val isDark = isReady || shown.look is TalkLook.Talking
    val color = if (isDark) page.chat.onLive else page.quiet
    val words = if (isReady) stringResource(R.string.chat_live_hold) else shown.description
    Row(
        modifier.heldToTalk(words, { key }) { isHeld = it }
            .drawBehind {
                val ground = when {
                    !isDark -> page.tile
                    isHeld || !isReady -> lerp(page.chat.live, page.chat.onLive, 0.14f)
                    else -> page.chat.live
                }
                drawRoundRect(ground, cornerRadius = CornerRadius(minOf(size.height, LiveHeight.toPx()) / 2))
            }.heightIn(min = LiveHeight).padding(horizontal = Space.xl, vertical = Space.s),
        Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_chat_mic), null, Modifier.size(26.dp), tint = color)
        Text(
            words, Modifier.weight(1f, fill = false).clearAndSetSemantics { }, color,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
        )
    }
}
