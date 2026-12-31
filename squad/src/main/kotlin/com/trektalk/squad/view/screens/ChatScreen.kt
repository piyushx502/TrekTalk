package com.trektalk.squad.view.screens

import android.content.ClipData
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trektalk.design.components.FlowRoomOf
import com.trektalk.design.components.ProblemLine
import com.trektalk.design.components.SosTouch
import com.trektalk.design.components.keptDuringSos
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.MaxWidth
import com.trektalk.design.theme.Space
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.ChatEffect
import com.trektalk.shared.presentation.chat.ChatLine
import com.trektalk.shared.presentation.chat.ChatState
import com.trektalk.shared.presentation.chat.ChatViewModel
import com.trektalk.shared.presentation.chat.PlaceViewModel
import com.trektalk.shared.presentation.chat.SavePhotosViewModel
import com.trektalk.shared.presentation.chat.key
import com.trektalk.shared.presentation.chat.messageIdOf
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.squad.SquadViewModel
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.shared.presentation.voice.VoiceViewModel
import com.trektalk.squad.R
import com.trektalk.squad.view.components.ChatDrafts
import com.trektalk.squad.view.components.ChatFoot
import com.trektalk.squad.view.components.ChatGrowth
import com.trektalk.squad.view.components.ChatHead
import com.trektalk.squad.view.components.ChatHills
import com.trektalk.squad.view.components.ChatMessages
import com.trektalk.squad.view.components.ChatPage
import com.trektalk.squad.view.components.ChatPages
import com.trektalk.squad.view.components.ChatPart
import com.trektalk.squad.view.components.ChatPhotos
import com.trektalk.squad.view.components.ChatPlace
import com.trektalk.squad.view.components.ChatTrekBar
import com.trektalk.squad.view.components.ChatTrekSheet
import com.trektalk.squad.view.components.DeleteContent
import com.trektalk.squad.view.components.DetailsSheet
import com.trektalk.squad.view.components.EmptyChat
import com.trektalk.squad.view.components.GrowingPage
import com.trektalk.squad.view.components.HoldMenu
import com.trektalk.squad.view.components.HoldWays
import com.trektalk.squad.view.components.InviteSheet
import com.trektalk.squad.view.components.LeadStrip
import com.trektalk.squad.view.components.LocalPhotoPictures
import com.trektalk.squad.view.components.Me
import com.trektalk.squad.view.components.MessageWays
import com.trektalk.squad.view.components.PhotoActions
import com.trektalk.squad.view.components.PhotoPictures
import com.trektalk.squad.view.components.PhotoSheets
import com.trektalk.squad.view.components.PlaceSearch
import com.trektalk.squad.view.components.ReactionsContent
import com.trektalk.squad.view.components.ReadContent
import com.trektalk.squad.view.components.RecordWays
import com.trektalk.squad.view.components.RequestStrip
import com.trektalk.squad.view.components.SaveWays
import com.trektalk.squad.view.components.SheetHead
import com.trektalk.squad.view.components.SquadNews
import com.trektalk.squad.view.components.SquadSheet
import com.trektalk.squad.view.components.TalkKey
import com.trektalk.squad.view.components.TellDraftNews
import com.trektalk.squad.view.components.VoiceLine
import com.trektalk.squad.view.components.WriteWays
import com.trektalk.squad.view.components.canBeKept
import com.trektalk.squad.view.components.chatDrafts
import com.trektalk.squad.view.components.chatPage
import com.trektalk.squad.view.components.clockText
import com.trektalk.squad.view.components.deleteQuestion
import com.trektalk.squad.view.components.fitting
import com.trektalk.squad.view.components.isOut
import com.trektalk.squad.view.components.isPhotoWarningOn
import com.trektalk.squad.view.components.name
import com.trektalk.squad.view.components.placeFinder
import com.trektalk.squad.view.components.placeViewModel
import com.trektalk.squad.view.components.rememberChatPlace
import com.trektalk.squad.view.components.rememberMicrophone
import com.trektalk.squad.view.components.rememberPhotoSources
import com.trektalk.squad.view.components.rememberSeconds
import com.trektalk.squad.view.components.savePhotosViewModel
import com.trektalk.squad.view.components.saveWaysOf
import com.trektalk.squad.view.components.shareInvite
import com.trektalk.squad.view.components.shownRequests
import com.trektalk.squad.view.components.soonText
import com.trektalk.squad.view.components.squadNews
import com.trektalk.squad.view.components.textOf
import com.trektalk.squad.view.components.whyBusy
import com.trektalk.squad.view.components.words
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
    /** To the page of an SOS that goes on. */
    val onSos: (ChatEntry.Sos) -> Unit = {},
    /** To the question whether this phone goes on the trek of the squad. */
    val onJoinTrek: () -> Unit = {},
)

internal fun actionsOf(
    viewModel: ChatViewModel, onBack: () -> Unit, onOpen: (String) -> Unit, onGone: () -> Unit,
    onSos: (ChatEntry.Sos) -> Unit, onJoinTrek: () -> Unit,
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
    onSos = onSos,
    onJoinTrek = onJoinTrek,
)

/** The chat of one squad. [at] is the message that the search found, or null. */
@Composable
internal fun ChatRoute(
    roomId: String, at: MessageId?, growth: ChatGrowth, squadViewModel: SquadViewModel,
    voiceViewModel: VoiceViewModel, talk: () -> TalkKey, sosButton: @Composable (Modifier) -> Unit,
    onMessage: (String) -> Unit, onBack: () -> Unit, onOpen: (String) -> Unit, onGone: () -> Unit,
    onSos: (ChatEntry.Sos) -> Unit, onJoinTrek: () -> Unit = {},
    viewModel: ChatViewModel = koinViewModel { parametersOf(roomId) }, first: ChatPart? = null,
) {
    val context = LocalContext.current
    val message by rememberUpdatedState(onMessage)
    val back by rememberUpdatedState(onBack)
    val openOther by rememberUpdatedState(onOpen)
    val gone by rememberUpdatedState(onGone)
    val openSos by rememberUpdatedState(onSos)
    val joinTrek by rememberUpdatedState(onJoinTrek)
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
                        ChatEffect.PlayingFailed -> R.string.chat_sound_failed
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
    val actions = remember(viewModel) {
        actionsOf(viewModel, { back() }, { openOther(it) }, { gone() }, { openSos(it) }, { joinTrek() })
    }
    val isTrekSquad = state.trekSquad?.roomId == roomId
    val sounds = ChatSounds({ recording.value }, { playing.value }, voice, waitingIn)
    ChatScreen(
        roomId, state, chat, sounds, readBy, squadActions, actions, sosButton,
        { message(it) }, talk = if (isTrekSquad) talk() else null, at = at, growth = growth,
        news = squadNews, ownBattery = rememberBattery(detailsOf), first = first,
        photos = photosOf(roomId, viewModel),
    )
}

/** Everything about photos and places, which comes from other places than the messages. */
@Composable
private fun photosOf(
    roomId: String, viewModel: ChatViewModel, saveViewModel: SavePhotosViewModel = savePhotosViewModel(),
    placeViewModel: PlaceViewModel = placeViewModel(),
): ChatPhotos {
    val context = LocalContext.current
    val saving by saveViewModel.state.collectAsStateWithLifecycle()
    val expiring by saveViewModel.expiring.collectAsStateWithLifecycle()
    val left by saveViewModel.leftChats.collectAsStateWithLifecycle()
    val found by placeViewModel.found.collectAsStateWithLifecycle()
    // It may change in the settings of the phone.
    var hasNotices by remember { mutableStateOf(true) }
    LifecycleResumeEffect(context) {
        hasNotices = isPhotoWarningOn(context)
        onPauseOrDispose { }
    }
    val actions = remember(viewModel, saveViewModel) {
        PhotoActions(
            PhotoPictures(viewModel::photo), viewModel::sendPhotos, viewModel::sendPlace, viewModel::loadPhoto,
            onSave = if (saveViewModel.canSave) {
                { message, squad -> saveViewModel.save(roomId, squad, message.id, message.time) }
            } else {
                null
            },
            findPlace = { placeFinder()?.find() ?: PlaceFinder.Result.NotFound },
        )
    }
    val isLeft = left?.any { it.roomId == roomId } == true
    return ChatPhotos(
        actions, saveWaysOf(saveViewModel, saving),
        PlaceSearch(found, placeViewModel::look, placeViewModel::lookAgain, placeViewModel::stop),
        // No notification tells about the chat of a squad that this phone is no longer in.
        expiring.find { it.roomId == roomId && it.count > 0 }
            .takeIf { (!hasNotices || isLeft) && saveViewModel.canSave },
        left?.find { it.roomId == roomId }, left != null,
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
    /** The sheet that is open at once, because a notification led to it. */
    first: ChatPart? = null,
    photos: ChatPhotos = ChatPhotos(), drafts: ChatDrafts = chatDrafts(roomId),
) {
    // Nothing that happens to a squad may take the page away from under a finger on its SOS button.
    val kept = keptDuringSos(state)
    BackHandler(SosTouch.isHeld) { }
    val current = kept.squad(roomId)
    val last = remember { Ref<SquadSummary>() }
    if (current != null) last.value = current
    val left = keptDuringSos(photos.left).takeIf { current == null }
    val squad = last.value.takeIf { left == null }
    val squadName = left?.name() ?: squad?.name().orEmpty()
    val isGone = kept.isKnown && current == null && left == null && photos.isLeftKnown
    LaunchedEffect(isGone) { if (isGone) actions.onGone() }

    val now = rememberSeconds()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var part by rememberSaveable { mutableStateOf(first) }
    // The message that a sheet is about.
    var partId by rememberSaveable { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf<Held?>(null) }
    val open: (ChatPart, MessageId?) -> Unit = { next, id ->
        news.clear()
        partId = id?.key()
        part = next
    }
    TellDraftNews(drafts, onMessage)
    val sources = rememberPhotoSources(drafts, onMessage)
    // The photo or the place that is open in full.
    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    val opened = remember(openKey, chat.lines) { messageIdOf(openKey)?.let { chat.lines.message(it)?.message } }
    val over = chatPage(drafts.photos, opened)
    LaunchedEffect(over == null, chat.isKnown) {
        when {
            over != null -> focusManager.clearFocus()
            chat.isKnown -> openKey = null
        }
    }
    OnScreen(isCovered = part != null || over != null, actions.onOnScreen)
    StopRecording(sounds.recording, actions.record.onStop)
    KeepScreenOn(sounds.recording)
    val draft = rememberDraft(chat, actions.onDraft)
    TakeWordsLeft(drafts, draft)
    val refused = stringResource(R.string.squad_microphone_refused)
    val microphone = rememberMicrophone(sosButton, onRefused = { onMessage(refused) })
    val notHere = stringResource(R.string.chat_not_available)
    val copied = stringResource(R.string.chat_copied)
    val clipboard = LocalClipboard.current

    val lines by rememberUpdatedState(chat.lines)
    val whyBusy = if (sounds.voice.isTalking) stringResource(R.string.chat_live_first) else whyBusy(sounds.voice)
    val isFree = sounds.isFree

    /** False if live talk has the sound. Then it says so. */
    val hasSound = remember(isFree, whyBusy) { { isFree.also { if (!it) onMessage(whyBusy) } } }
    val activity = LocalActivity.current
    val canSave = photos.actions.onSave != null
    val isReadOnly = left != null
    val canSend = !isReadOnly && squad?.link != LinkState.SquadGone
    val bubbles = remember { mutableMapOf<String, LayoutCoordinates>() }
    val ways = remember(actions, place, hasSound, photos.actions, isReadOnly, canSend) {
        MessageWays(
            places = bubbles,
            onHold = onHold@{ message, bubble ->
                if (isReadOnly && !message.body.canBeKept(canSave)) return@onHold
                focusManager.clearFocus()
                actions.onLookAt(message.id.takeIf { message.person.isMe })
                held = Held(message.id, bubble)
            },
            onQuote = { id -> scope.launch { if (!place.goTo(id, lines)) onMessage(notHere) } },
            onReply = { id: MessageId ->
                actions.onReply(id)
                // While a recording waits, there is no field.
                if (sounds.recording() == null) focus.requestFocus()
            }.takeIf { canSend },
            onReactions = { if (!isReadOnly) open(ChatPart.Reactions, it) },
            onPlay = { if (hasSound()) actions.onPlayOrStop(it) },
            onPhoto = { openKey = it.key() },
            onLoad = photos.actions.onLoad,
            onPlace = { openKey = it.key() },
            onTryAgain = actions.onTryAgain.takeIf { canSend },
            onDelete = { id: MessageId ->
                val isForAll = lines.message(id)?.message?.canDeleteForAll == true
                open(if (isForAll) ChatPart.DeleteForAll else ChatPart.DeleteForMe, id)
            }.takeIf { !isReadOnly },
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
            onAdd = {
                focusManager.clearFocus()
                open(ChatPart.Add, null)
            },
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

    val savePhoto = rememberSavePhoto(photos.actions.onSave, squadName, onMessage)
    val page = remember { Ref<LayoutCoordinates>() }
    val onHeld = held?.let { chat.lines.message(it.id) }
    if (onHeld == null && held != null) held = null
    CompositionLocalProvider(
        LocalContentColor provides LocalPageColors.current.content, LocalPhotoPictures provides photos.actions.pictures,
    ) {
        GrowingPage(
            growth, sosButton, isDark = over is ChatPage.Of && over.message.body is ChatBody.Photo,
            over = {
                ChatPages(
                    over, drafts, squadName, photos.actions, now::longValue, sources.onGallery, savePhoto,
                    onReply = if (!canSend || opened?.isOut != true) {
                        null
                    } else {
                        {
                            openKey = null
                            actions.onReply(it)
                            focus.requestFocus()
                        }
                    },
                    onClose = { openKey = null },
                    from = { id ->
                        val whole = page.value?.takeIf { it.isAttached }
                        bubbles[id.key()]?.takeIf { it.isAttached }?.let { whole?.localBoundingBoxOf(it) }
                    },
                )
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
                                val text = onHeld.message.body.words.orEmpty()
                                scope.launch {
                                    clipboard.setClipEntry(ClipData.newPlainText(null, text).toClipEntry())
                                    // Newer phones say it themselves.
                                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) onMessage(copied)
                                }
                            },
                            onSave = savePhoto?.let { save -> { scope.launch { save(onHeld.message) } } },
                            onReadBy = { open(ChatPart.ReadBy, id) },
                            onDeleteForMe = { open(ChatPart.DeleteForMe, id) },
                            onDeleteForAll = { open(ChatPart.DeleteForAll, id) },
                            isReadOnly = isReadOnly, canSend = canSend,
                        ),
                    ) { held = null }
                    // However the menu goes away. The sheet that says who has read it still needs the answer.
                    DisposableEffect(actions) {
                        onDispose { if (part != ChatPart.ReadBy) actions.onLookAt(null) }
                    }
                }
            },
        ) {
            ChatHills()
            Column(
                Modifier.fillMaxSize().onPlaced { page.value = it }
                    .then(if (held == null && over == null) Modifier else Modifier.clearAndSetSemantics { })
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ChatHead(
                    squad, now::longValue, actions.onBack, onDetails = { open(ChatPart.Details, null) },
                    left = left?.name(),
                )
                // Below the head, so that SOS stays where it is.
                FlowRoomOf(squad?.trek.takeIf { squad?.link != LinkState.SquadGone }) { trek ->
                    if (squad != null) {
                        ChatTrekBar(
                            squad, trek, Me(state.name, picture = state.ownPicture),
                            onWho = { open(ChatPart.Trek, null) }, actions.onJoinTrek,
                        )
                    }
                }
                if (squad != null) RequestStrip(squad.shownRequests, { open(ChatPart.Details, null) })
                val soon = photos.soon
                if (soon != null) {
                    val words = soonText(soon.count, soon.today)
                    LeadStrip(words, { open(ChatPart.SavePhotos, null) })
                }
                val other = kept.squad(sounds.waitingIn)
                if (other != null) {
                    val waits = stringResource(R.string.chat_recording_waits, other.name())
                    LeadStrip(waits, { actions.onOpen(other.roomId) })
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (chat.isKnown && chat.isEmpty) {
                        val isAlone = squad != null && squad.members.isEmpty() && squad.link != LinkState.SquadGone
                        val invite = { open(ChatPart.Invite, null) }
                        EmptyChat(invite.takeIf { isAlone }, chat.isServerOld, Modifier.fillMaxSize())
                    } else if (chat.isKnown) {
                        ChatMessages(
                            chat, place, at, held?.id, sounds.playing, now::longValue, ways, actions.onVisible,
                            actions.onSos,
                        )
                    }
                }
                if (talk != null) VoiceLine(sounds.voice)
                if (left != null) {
                    LeadStrip(
                        stringResource(R.string.squad_left_choose), { open(ChatPart.Left, null) },
                        Modifier.padding(bottom = Space.m),
                    )
                } else if (squad?.link == LinkState.SquadGone) {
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
        part, { part = null }, shown, kept, squad, readBy, ownBattery, news, squadActions, actions, now::longValue,
        sosButton, roomId, photos.saving, onMessage,
    )
    PhotoSheets(
        part, roomId, squadName, photos, drafts, news, now::longValue, sources, { part = it }, onMessage, sosButton,
    )
}

/** Says what became of it, because the gallery is another app. Null where there is none. */
@Composable
private fun rememberSavePhoto(
    save: (suspend (ChatEntry.Message, String) -> Boolean?)?, squad: String, onMessage: (String) -> Unit,
): (suspend (ChatEntry.Message) -> Boolean)? {
    if (save == null) return null
    val saved = stringResource(R.string.chat_photo_saved, PhotoSaver.albumOf(squad))
    val notSaved = stringResource(R.string.chat_photo_not_saved)
    val message by rememberUpdatedState(onMessage)
    return remember(save, squad, saved, notSaved) {
        {
            // Null after a second tap. The first one tells it.
            val isSaved = save(it, squad)
            if (isSaved != null) message(if (isSaved) saved else notSaved)
            isSaved == true
        }
    }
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
private class Draft(text: MutableState<TextFieldValue>, isRead: MutableState<Boolean>) {
    var text by text

    /** What was typed before the chat was left is here again. */
    var isRead by isRead
}

/** Words for photos that were not sent go on in the message field. What does not fit waits until it is empty. */
@Composable
private fun TakeWordsLeft(drafts: ChatDrafts, draft: Draft) = LaunchedEffect(drafts, draft) {
    snapshotFlow { Triple(draft.isRead, drafts.wordsLeft, draft.text.text) }.collect { (isRead, left, typed) ->
        if (!isRead || left.isEmpty()) return@collect
        val all = if (typed.isBlank()) fitting(textOf(left)).text else typed.trimEnd() + "\n" + left
        if (all.length > MAX_CHAT_TEXT) return@collect
        draft.text = textOf(all)
        drafts.wordsLeft = if (typed.isBlank()) left.substring(all.length) else ""
    }
}

@Composable
private fun rememberDraft(chat: ChatState, onDraft: (String, Boolean) -> Unit): Draft {
    val text = rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val isRead = rememberSaveable { mutableStateOf(false) }
    val draft = remember(text, isRead) { Draft(text, isRead) }
    LaunchedEffect(chat.isKnown) {
        if (chat.isKnown && !draft.isRead) {
            // Whoever was faster than the storage keeps their own words.
            if (draft.text.text.isEmpty()) draft.text = textOf(chat.draft)
            draft.isRead = true
        }
    }
    val save by rememberUpdatedState(onDraft)
    LaunchedEffect(draft, draft.isRead) {
        if (draft.isRead) snapshotFlow { draft.text.text }.drop(1).collect { save(it, false) }
    }
    DisposableEffect(draft) { onDispose { if (draft.isRead) save(draft.text.text, true) } }
    return draft
}

/** One at a time, and each with the SOS button above it. */
@Composable
private fun ChatSheets(
    part: ChatPart?, onClose: () -> Unit, message: ChatEntry.Message?, state: SquadState, squad: SquadSummary?,
    readBy: ReadBy?, ownBattery: Int?, news: SquadNews, squadActions: SquadActions, actions: ChatActions,
    now: () -> Long, sosButton: @Composable (Modifier) -> Unit, roomId: String, saving: SaveWays,
    onMessage: (String) -> Unit,
) {
    when (part) {
        ChatPart.Details ->
            DetailsSheet(roomId, state, ownBattery, news, squadActions, now, sosButton, onClose, saving, onMessage)

        ChatPart.Trek -> ChatTrekSheet(squad, state, news, sosButton, onClose, actions.onJoinTrek)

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

        // The others are about photos and places.
        else -> Unit
    }
}
