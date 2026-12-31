package com.trektalk.squad.view.screens

import android.content.ClipData
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.chat.*
import com.trektalk.squad.R
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.talk.rememberMicrophone
import kotlinx.coroutines.launch

/** The message under a finger, and its bubble. */
internal class Held(val id: MessageId, val bubble: LayoutCoordinates)

internal fun List<ChatLine>.message(id: MessageId): ChatLine.Message? =
    lastOrNull { it is ChatLine.Message && it.message.id == id } as? ChatLine.Message

/** What is open over the messages of a chat: a sheet, a photo or place in full, or the menu of a held message. */
@Stable
internal class ChatOpen(
    part: MutableState<ChatPart?>, partId: MutableState<String?>, full: MutableState<String?>, val news: SquadNews,
) {
    var part by part

    /** The message that a sheet is about. */
    var partId by partId
        private set

    /** The photo or the place that is open in full. */
    var full by full
    var held by mutableStateOf<Held?>(null)

    /** Brings the keyboard back to the message field. */
    val focus = FocusRequester()

    /** Where the bubbles are, and the page around them. */
    val bubbles = mutableMapOf<String, LayoutCoordinates>()
    var page: LayoutCoordinates? = null

    fun show(next: ChatPart, about: MessageId? = null) {
        news.clear()
        partId = about?.key()
        part = next
    }

    fun placeOf(bubble: LayoutCoordinates?, isClipped: Boolean = true): Rect? {
        val whole = page?.takeIf { it.isAttached }
        return bubble?.takeIf { it.isAttached }?.let { whole?.localBoundingBoxOf(it, isClipped) }
    }
}

@Composable
internal fun rememberChatOpen(first: ChatPart?, news: SquadNews): ChatOpen {
    val part = rememberSaveable { mutableStateOf(first) }
    val partId = rememberSaveable { mutableStateOf<String?>(null) }
    val full = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(news) { ChatOpen(part, partId, full, news) }
}

/** The message that something open is about, as it is now. Null if there is none any more. */
@Composable
internal fun rememberMessage(key: String?, lines: List<ChatLine>): ChatEntry.Message? =
    remember(key, lines) { messageIdOf(key)?.let { lines.message(it)?.message } }

/** What a finger can do with a message. Where the squad is missing, so is what needs it. */
@Composable
internal fun rememberMessageWays(
    data: ChatData, actions: ChatActions, open: ChatOpen, place: ChatPlace, access: ChatAccess,
    hasSound: () -> Boolean, onMessage: (String) -> Unit,
): MessageWays {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val lines by rememberUpdatedState(data.chat.lines)
    val recording = data.sounds.recording
    val notHere = stringResource(R.string.chat_not_available)
    val photos = data.photos.actions
    val canSend = access == ChatAccess.Full
    val isReadOnly = access == ChatAccess.ReadOnly
    val onReply: (MessageId) -> Unit = {
        actions.onReply(it)
        // While a recording waits, there is no field.
        if (recording() == null) open.focus.requestFocus()
    }
    val onDelete: (MessageId) -> Unit = {
        val isForAll = lines.message(it)?.message?.canDeleteForAll == true
        open.show(if (isForAll) ChatPart.DeleteForAll else ChatPart.DeleteForMe, it)
    }
    return remember(actions, place, hasSound, photos, access) {
        MessageWays(
            places = open.bubbles,
            onHold = { message, bubble ->
                if (!isReadOnly || message.body.canBeKept(photos.onSave != null)) {
                    focusManager.clearFocus()
                    actions.onLookAt(message.id.takeIf { message.person.isMe })
                    open.held = Held(message.id, bubble)
                }
            },
            onQuote = { scope.launch { if (!place.goTo(it, lines)) onMessage(notHere) } },
            onReply = onReply.takeIf { canSend },
            onReactions = { if (!isReadOnly) open.show(ChatPart.Reactions, it) },
            onPlay = { if (hasSound()) actions.message.onPlayOrStop(it) },
            onOpen = { open.full = it.key() },
            onLoad = photos.onLoad,
            onTryAgain = actions.message.onTryAgain.takeIf { canSend },
            onDelete = onDelete.takeIf { !isReadOnly },
        )
    }
}

/** What the field at the lower end can do: write, add and record. */
@Composable
internal fun rememberWriteWays(
    draft: Draft, open: ChatOpen, actions: ChatActions, isFree: Boolean, hasSound: () -> Boolean,
    sosButton: @Composable (Modifier) -> Unit, onMessage: (String) -> Unit,
): WriteWays {
    val focusManager = LocalFocusManager.current
    val activity = LocalActivity.current
    val refused = stringResource(R.string.squad_microphone_refused)
    val microphone = rememberMicrophone(sosButton, onRefused = { onMessage(refused) })
    return remember(actions, microphone, hasSound) {
        val canRecord = { hasSound() && microphone.isAllowed() }
        val record = actions.record
        WriteWays(
            onText = { draft.text = it },
            onSend = {
                actions.onSend(draft.text.text)
                draft.text = TextFieldValue()
            },
            onStopReply = { actions.onReply(null) },
            onAdd = {
                focusManager.clearFocus()
                open.show(ChatPart.Add)
            },
            onRecord = { canRecord().also { if (it) actions.onRecord(false) } },
            onRecordFree = { if (canRecord()) actions.onRecord(true) },
            // After a turn of the phone there is no finger any more, but the voice goes on.
            onRecordLost = { if (activity?.isChangingConfigurations == true) record.onLock() else record.onStop() },
            record = record,
            isSoundFree = isFree,
        )
    }
}

/** The menu of the message under a finger. */
@Composable
internal fun HeldMenu(
    data: ChatData, open: ChatOpen, actions: ChatActions, access: ChatAccess,
    onSave: (suspend (ChatEntry.Message) -> Boolean)?, onMessage: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val copied = stringResource(R.string.chat_copied)
    val held = open.held
    val line = held?.let { data.chat.lines.message(it.id) }
    val from = remember(held) { open.placeOf(held?.bubble, isClipped = false) }
    if (held == null || line == null || from == null) return
    val message = line.message
    val copy: () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(ClipData.newPlainText(null, message.body.words.orEmpty()).toClipEntry())
            // Newer phones say it themselves.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) onMessage(copied)
        }
    }
    val ways = HoldWays(
        onReact = { actions.message.onReact(held.id, it) },
        onReply = {
            actions.onReply(held.id)
            open.focus.requestFocus()
        },
        onCopy = copy,
        onSave = onSave?.let { save -> { scope.launch { save(message) } } },
        onReadBy = { open.show(ChatPart.ReadBy, held.id) },
        onDeleteForMe = { open.show(ChatPart.DeleteForMe, held.id) },
        onDeleteForAll = { open.show(ChatPart.DeleteForAll, held.id) },
    )
    HoldMenu(message, line.isFirst, from, data.readBy, data.sounds.playing, access, ways) { open.held = null }
    // However the menu goes away. The sheet that says who has read it still needs the answer.
    DisposableEffect(actions) {
        onDispose { if (open.part != ChatPart.ReadBy) actions.onLookAt(null) }
    }
}
