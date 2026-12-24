package com.trektalk.squad.view.screens

import android.Manifest
import android.content.ClipData
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.hasPermission
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.components.openAppSettings
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.ChatEffect
import com.trektalk.shared.presentation.chat.ChatLine
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.chat.ChatViewModel
import com.trektalk.shared.presentation.chat.key
import com.trektalk.shared.presentation.chat.messageIdOf
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.ChatFoot
import com.trektalk.squad.view.components.ChatGrowth
import com.trektalk.squad.view.components.ChatHead
import com.trektalk.squad.view.components.ChatHills
import com.trektalk.squad.view.components.ChatMessages
import com.trektalk.squad.view.components.ChatPart
import com.trektalk.squad.view.components.ChatPlace
import com.trektalk.squad.view.components.DeleteContent
import com.trektalk.squad.view.components.DetailsSheet
import com.trektalk.squad.view.components.EmptyChat
import com.trektalk.squad.view.components.GrowingPage
import com.trektalk.squad.view.components.HoldMenu
import com.trektalk.squad.view.components.HoldWays
import com.trektalk.squad.view.components.InviteSheet
import com.trektalk.squad.view.components.LeadStrip
import com.trektalk.squad.view.components.MessageWays
import com.trektalk.squad.view.components.MicrophoneContent
import com.trektalk.squad.view.components.ReactionsContent
import com.trektalk.squad.view.components.ReadContent
import com.trektalk.squad.view.components.RecordWays
import com.trektalk.squad.view.components.RequestStrip
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.SquadSheet
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.VoiceLine
import com.trektalk.squad.view.components.WriteWays
import com.trektalk.squad.view.components.clockText
import com.trektalk.squad.view.components.deleteQuestion
import com.trektalk.squad.view.components.name
import com.trektalk.squad.view.components.rememberChatPlace
import com.trektalk.squad.view.components.rememberSeconds
import com.trektalk.squad.view.components.shareInvite
import com.trektalk.squad.view.components.shownRequests
import com.trektalk.squad.view.components.squadNews
import com.trektalk.squad.view.components.whyBusy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What the user can do in a chat. */
internal class ChatActions(
    val onSend: (String) -> Unit = {},
    val onDraft: (text: String, isLeaving: Boolean) -> Unit = { _, _ -> },
    val onReply: (MessageId?) -> Unit = {},
    val onTryAgain: (MessageId) -> Unit = {},
    val onReact: (MessageId, Reaction?) -> Unit = { _, _ -> },
    val onDeleteForMe: (MessageId) -> Unit = {},
    val onDeleteForAll: (MessageId) -> Unit = {},
    val onPlayOrStop: (MessageId) -> Unit = {},
    /** Who has read this one is asked for, until it is null. */
    val onLookAt: (MessageId?) -> Unit = {},
    val onOnScreen: (Boolean) -> Unit = {},
    val onVisible: (MessageId?) -> Unit = {},
    /** The microphone is allowed. Free goes on without a finger. */
    val onRecord: (isFree: Boolean) -> Unit = {},
    /** What the finger does after that. */
    val record: RecordWays = RecordWays(),
    val onBack: () -> Unit = {},
    /** To the chat of another squad. */
    val onOpen: (String) -> Unit = {},
    /** The squad is gone, or this phone is no longer in it. */
    val onGone: () -> Unit = {},
)

private fun actionsOf(
    viewModel: ChatViewModel, onBack: () -> Unit, onOpen: (String) -> Unit, onGone: () -> Unit,
) = ChatActions(
    onSend = viewModel::send,
    onDraft = viewModel::saveDraft,
    onReply = viewModel::reply,
    onTryAgain = viewModel::tryAgain,
    onReact = viewModel::react,
    onDeleteForMe = viewModel::deleteForMe,
    onDeleteForAll = viewModel::deleteForAll,
    onPlayOrStop = viewModel::playOrStop,
    onLookAt = viewModel::lookAt,
    onOnScreen = viewModel::setOnScreen,
    onVisible = viewModel::setVisible,
    onRecord = viewModel::record,
    record = RecordWays(
        onRelease = viewModel::release, onLock = viewModel::lockRecording, onStop = viewModel::stopRecording,
        onDiscard = viewModel::discardRecording, onSend = viewModel::sendRecording,
    ),
    onBack = onBack,
    onOpen = onOpen,
    onGone = onGone,
)

/** The chat of one squad. [at] is the message that the search found, or null. */
@Composable
internal fun ChatRoute(
    roomId: String, at: MessageId?, growth: ChatGrowth, squadViewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel, talk: () -> TalkKey, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, onBack: () -> Unit, onOpen: (String) -> Unit, onGone: () -> Unit,
    viewModel: ChatViewModel = koinViewModel { parametersOf(roomId) },
) {
    val context = LocalContext.current
    val message by rememberUpdatedState(onMessage)
    val back by rememberUpdatedState(onBack)
    val openOther by rememberUpdatedState(onOpen)
    val gone by rememberUpdatedState(onGone)
    val state by squadViewModel.state.collectAsStateWithLifecycle()
    val voice by voiceViewModel.state.collectAsStateWithLifecycle()
    val chat by viewModel.state.collectAsStateWithLifecycle()
    val recording = viewModel.recording.collectAsStateWithLifecycle()
    val playing = viewModel.playing.collectAsStateWithLifecycle()
    val waitingIn by viewModel.waitingIn.collectAsStateWithLifecycle()
    val readBy by viewModel.readBy.collectAsStateWithLifecycle()
    var detailsOf by remember { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(squadViewModel, detailsOf) {
        squadViewModel.setWatching(true, detailsOf)
        onPauseOrDispose { squadViewModel.setWatching(false) }
    }
    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(viewModel) {
        viewModel.effects.collect {
            message(
                resources.getString(
                    when (it) {
                        ChatEffect.HoldToRecord -> R.string.chat_hold_to_record
                        ChatEffect.RecordingElsewhere -> R.string.chat_recording_elsewhere
                        ChatEffect.MicrophoneFailed -> R.string.squad_microphone_failed
                    },
                ),
            )
        }
    }
    val squadActions = remember(squadViewModel, context) {
        actionsOf(
            squadViewModel, squadNews, context::shareInvite, onMessage = { message(it) },
            onDetails = { detailsOf = it },
        )
    }
    val actions = remember(viewModel) { actionsOf(viewModel, { back() }, { openOther(it) }, { gone() }) }
    val isTrekSquad = state.trekSquad?.roomId == roomId
    val sounds = ChatSounds({ recording.value }, { playing.value }, voice, waitingIn)
    ChatScreen(
        roomId, state, chat, sounds, readBy, squadActions, actions, sosButton,
        { message(it) }, talk = if (isTrekSquad) talk() else null, at = at, growth = growth,
        news = squadNews, ownBattery = rememberBattery(),
    )
}

/** What is heard and recorded. The first two change many times a second, so they are read as late as possible. */
internal class ChatSounds(
    val recording: () -> Recording? = { null },
    val playing: () -> Playing? = { null },
    val voice: VoiceState = VoiceState(),
    /** The other squad that a recording still waits for. */
    val waitingIn: String? = null,
) {
    /** Live talk goes first. Until it is over, nothing is recorded or played. */
    val isFree: Boolean get() = !voice.isBusy && !voice.isTalking
}

/** [talk] is null unless a trek with this squad is running. */
@Composable
internal fun ChatScreen(
    roomId: String, state: SquadState, chat: ChatState, sounds: ChatSounds, readBy: ReadBy?,
    squadActions: SquadActions, actions: ChatActions, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, talk: TalkKey? = null, at: MessageId? = null, growth: ChatGrowth = ChatGrowth(),
    news: SquadNews = remember { SquadNews() }, ownBattery: Int? = null, place: ChatPlace = rememberChatPlace(),
) {
    // Nothing that happens to a squad may take the page away from under a finger on its SOS button.
    val kept = keptDuringSos(state)
    BackHandler(SosTouch.isHeld) { }
    val current = kept.squad(roomId)
    val last = remember { Ref<SquadSummary>() }
    if (current != null) last.value = current
    val squad = last.value
    val isGone = kept.isKnown && current == null
    LaunchedEffect(isGone) { if (isGone) actions.onGone() }

    val now = rememberSeconds()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var part by rememberSaveable { mutableStateOf<ChatPart?>(null) }
    // The message that a sheet is about.
    var partId by rememberSaveable { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf<Held?>(null) }
    val open: (ChatPart, MessageId?) -> Unit = { next, id ->
        news.clear()
        partId = id?.key()
        part = next
    }
    OnScreen(isCovered = part != null, actions.onOnScreen)
    StopRecording(sounds.recording, actions.record.onStop)
    KeepScreenOn(sounds.recording)
    val draft = rememberDraft(chat, actions.onDraft)
    val microphone = rememberMicrophone { part = ChatPart.Microphone }
    val notHere = stringResource(R.string.chat_not_available)
    val copied = stringResource(R.string.chat_copied)
    val clipboard = LocalClipboard.current

    val lines by rememberUpdatedState(chat.lines)
    val whyBusy = if (sounds.voice.isTalking) stringResource(R.string.chat_live_first) else whyBusy(sounds.voice)
    val isFree = sounds.isFree

    /** False if live talk has the sound. Then it says so. */
    val hasSound = remember(isFree, whyBusy) { { isFree.also { if (!it) onMessage(whyBusy) } } }
    val activity = LocalActivity.current
    val ways = remember(actions, place, hasSound) {
        MessageWays(
            onHold = { message, bubble ->
                focusManager.clearFocus()
                actions.onLookAt(message.id.takeIf { message.person.isMe })
                held = Held(message.id, bubble)
            },
            onQuote = { id -> scope.launch { if (!place.goTo(id, lines)) onMessage(notHere) } },
            onReactions = { open(ChatPart.Reactions, it) },
            onPlay = { if (hasSound()) actions.onPlayOrStop(it) },
            onTryAgain = actions.onTryAgain,
            onDelete = { id ->
                val isForAll = lines.message(id)?.message?.canDeleteForAll == true
                open(if (isForAll) ChatPart.DeleteForAll else ChatPart.DeleteForMe, id)
            },
        )
    }
    val writeWays = remember(actions, microphone, hasSound) {
        WriteWays(
            onText = { draft.text = it },
            onSend = {
                actions.onSend(draft.text.text)
                draft.text = TextFieldValue()
            },
            onStopReply = { actions.onReply(null) },
            record = actions.record.run {
                RecordWays(
                    onStart = { (hasSound() && microphone.isAllowed()).also { if (it) actions.onRecord(false) } },
                    onStartFree = { if (hasSound() && microphone.isAllowed()) actions.onRecord(true) },
                    onRelease, onLock, onStop,
                    // After a turn of the phone there is no finger any more, but the voice goes on.
                    onLost = { if (activity?.isChangingConfigurations == true) onLock() else onStop() },
                    onDiscard, onSend,
                )
            },
            isSoundFree = isFree,
        )
    }

    val page = remember { Ref<LayoutCoordinates>() }
    val onHeld = held?.let { chat.lines.message(it.id) }
    if (onHeld == null && held != null) held = null
    CompositionLocalProvider(LocalContentColor provides LocalPageColors.current.content) {
        GrowingPage(
            growth, sosButton,
            over = {
                val bubble = held
                val from = remember(bubble) {
                    val whole = page.value?.takeIf { it.isAttached }
                    bubble?.bubble?.takeIf { it.isAttached }?.let { whole?.localBoundingBoxOf(it, clipBounds = false) }
                }
                if (bubble != null && onHeld != null && from != null) {
                    val id = bubble.id
                    HoldMenu(
                        onHeld.message, onHeld.isFirst, from, readBy, sounds.playing,
                        HoldWays(
                            onReact = { actions.onReact(id, it) },
                            onReply = {
                                actions.onReply(id)
                                focus.requestFocus()
                            },
                            onCopy = {
                                val text = (onHeld.message.body as? ChatBody.Text)?.text.orEmpty()
                                scope.launch {
                                    clipboard.setClipEntry(ClipData.newPlainText(null, text).toClipEntry())
                                    // Newer phones say it themselves.
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) onMessage(copied)
                                }
                            },
                            onReadBy = { open(ChatPart.ReadBy, id) },
                            onDeleteForMe = { open(ChatPart.DeleteForMe, id) },
                            onDeleteForAll = { open(ChatPart.DeleteForAll, id) },
                        ),
                    ) { held = null }
                }
            },
        ) {
            ChatHills()
            Column(
                Modifier.fillMaxSize().onPlaced { page.value = it }
                    .then(if (held == null) Modifier else Modifier.clearAndSetSemantics { })
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ChatHead(squad, now::longValue, actions.onBack, onDetails = { open(ChatPart.Details, null) })
                if (squad != null) RequestStrip(squad.shownRequests, { open(ChatPart.Details, null) })
                val other = kept.squad(sounds.waitingIn)
                if (other != null) {
                    val waits = stringResource(R.string.chat_recording_waits, other.name())
                    LeadStrip(waits, { actions.onOpen(other.roomId) })
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (chat.isKnown && chat.isEmpty) {
                        val isAlone = squad != null && squad.members.isEmpty() && squad.link != LinkState.SquadGone
                        EmptyChat(if (isAlone) ({ open(ChatPart.Invite, null) }) else null, Modifier.fillMaxSize())
                    } else if (chat.isKnown) {
                        ChatMessages(
                            chat, place, at, held?.id, sounds.playing, now::longValue, ways, actions.onVisible,
                        )
                    }
                }
                if (talk != null) VoiceLine(sounds.voice)
                if (squad?.link == LinkState.SquadGone) {
                    ProblemLine(
                        stringResource(R.string.squad_gone_text),
                        Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(Space.xl),
                    )
                } else {
                    ChatFoot(draft.text, chat.reply, sounds.recording, talk, writeWays, focus)
                }
            }
        }
    }

    LaunchedEffect(part) { squadActions.onDetails(roomId.takeIf { part == ChatPart.Details }) }
    val shown = remember(partId, chat.lines) { messageIdOf(partId)?.let { chat.lines.message(it)?.message } }
    ChatSheets(
        part, { part = null }, shown, kept, squad, readBy, ownBattery, news, squadActions, actions, microphone,
        now::longValue, sosButton, roomId,
    )
}

/** The message under a finger, and its bubble. */
private class Held(val id: MessageId, val bubble: LayoutCoordinates)

private fun List<ChatLine>.message(id: MessageId): ChatLine.Message? =
    lastOrNull { it is ChatLine.Message && it.message.id == id } as? ChatLine.Message

/** A message counts as read only while the chat itself is in front: not below a sheet, and not while it still grows. */
@Composable
private fun OnScreen(isCovered: Boolean, onOnScreen: (Boolean) -> Unit) {
    val isInFront = LocalWindowInfo.current.isWindowFocused && !isCovered
    LifecycleResumeEffect(isInFront, onOnScreen) {
        onOnScreen(isInFront)
        onPauseOrDispose { onOnScreen(false) }
    }
}

/** Nobody can see that a recording goes on once the chat is left. What was recorded waits. */
@Composable
private fun StopRecording(recording: () -> Recording?, onStop: () -> Unit) {
    val activity = LocalActivity.current
    LifecycleStartEffect(onStop) {
        onStopOrDispose {
            val now = recording()
            if (now != null && !now.isStopped && activity?.isChangingConfigurations != true) onStop()
        }
    }
}

/** Nobody touches the phone while they speak. If it went dark, the recording would stop. */
@Composable
private fun KeepScreenOn(recording: () -> Recording?) {
    val view = LocalView.current
    val newest by rememberUpdatedState(recording)
    val isRecording by remember { derivedStateOf { newest().let { it != null && !it.isStopped } } }
    DisposableEffect(view, isRecording) {
        view.keepScreenOn = isRecording
        onDispose { view.keepScreenOn = false }
    }
}

/** What is being written. It comes back when the chat is opened again. */
@Stable
private class Draft(text: MutableState<TextFieldValue>) {
    var text by text
}

@Composable
private fun rememberDraft(chat: ChatState, onDraft: (String, Boolean) -> Unit): Draft {
    val text = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var isRead by rememberSaveable { mutableStateOf(false) }
    val draft = remember(text) { Draft(text) }
    LaunchedEffect(chat.isKnown) {
        if (chat.isKnown && !isRead) {
            isRead = true
            // Whoever was faster than the storage keeps their own words.
            if (draft.text.text.isEmpty()) draft.text = TextFieldValue(chat.draft, TextRange(chat.draft.length))
        }
    }
    val save by rememberUpdatedState(onDraft)
    LaunchedEffect(draft, isRead) {
        if (isRead) snapshotFlow { draft.text.text }.drop(1).collect { save(it, false) }
    }
    DisposableEffect(draft) { onDispose { if (isRead) save(draft.text.text, true) } }
    return draft
}

/** Whether this phone may record. If not, [isAllowed] opens the explanation. */
internal class Microphone(
    val isAllowed: () -> Boolean,
    val isRefused: Boolean,
    /** Android asks, or its settings open. */
    val onAllow: () -> Unit,
)

@Composable
private fun rememberMicrophone(onExplain: () -> Unit): Microphone {
    val context = LocalContext.current
    val explain by rememberUpdatedState(onExplain)
    var isRefused by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isRefused = !it }
    return remember(context, request, isRefused) {
        Microphone(
            isAllowed = {
                context.hasPermission(Manifest.permission.RECORD_AUDIO).also { if (!it) explain() }
            },
            isRefused = isRefused,
            onAllow = {
                if (isRefused) context.openAppSettings() else request.launch(Manifest.permission.RECORD_AUDIO)
            },
        )
    }
}

/** One at a time, and each with the SOS button above it. */
@Composable
private fun ChatSheets(
    part: ChatPart?, onClose: () -> Unit, message: ChatEntry.Message?, state: SquadState, squad: SquadSummary?,
    readBy: ReadBy?, ownBattery: Int?, news: SquadNews, squadActions: SquadActions, actions: ChatActions,
    microphone: Microphone, now: () -> Long, sosButton: @Composable (Modifier) -> Unit, roomId: String,
) {
    when (part) {
        ChatPart.Details -> DetailsSheet(roomId, state, ownBattery, news, squadActions, now, sosButton, onClose)

        ChatPart.Invite -> if (squad != null) InviteSheet(squad, news, squadActions, sosButton, onClose)

        ChatPart.ReadBy -> if (message != null) {
            // Also after a turn of the phone.
            DisposableEffect(message.id) {
                actions.onLookAt(message.id)
                onDispose { actions.onLookAt(null) }
            }
            val title = stringResource(R.string.chat_your_message, clockText(message.time))
            SquadSheet(news, onClose, sosButton, head = { SheetHead(title) }) {
                if (readBy != null) ReadContent(readBy, squad?.members.orEmpty(), now)
            }
        }

        ChatPart.Reactions -> if (message != null) {
            val title = stringResource(R.string.chat_reactions)
            SquadSheet(news, onClose, sosButton, head = { SheetHead(title) }) { close ->
                val isOver = message.reactions.isEmpty()
                LaunchedEffect(isOver) { if (isOver) close {} }
                ReactionsContent(message.reactions) { close { actions.onReact(message.id, null) } }
            }
        }

        ChatPart.DeleteForMe, ChatPart.DeleteForAll -> if (message != null) {
            val isForAll = part == ChatPart.DeleteForAll
            val title = stringResource(deleteQuestion(message, isForAll))
            SquadSheet(news, onClose, sosButton, head = { SheetHead(title) }) { close ->
                DeleteContent(message, isForAll, onCancel = { close {} }) {
                    close { (if (isForAll) actions.onDeleteForAll else actions.onDeleteForMe)(message.id) }
                }
            }
        }

        ChatPart.Microphone -> SquadSheet(
            news, onClose, sosButton, head = { SheetHead(stringResource(R.string.chat_microphone_title)) },
        ) { close ->
            MicrophoneContent(microphone.isRefused, { close(microphone.onAllow) }, { close {} })
        }

        null -> Unit
    }
}
