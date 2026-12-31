package com.trektalk.squad.view.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.node.Ref
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.*
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.presentation.chat.*
import com.trektalk.shared.presentation.squad.SquadState
import com.trektalk.shared.presentation.voice.VoiceState
import com.trektalk.squad.R
import com.trektalk.squad.view.components.*
import com.trektalk.squad.view.components.chat.*
import com.trektalk.squad.view.components.details.Me
import com.trektalk.squad.view.components.photos.*
import com.trektalk.squad.view.components.talk.*

/** What the user can do with one message. */
internal class MessageActions(
    val onTryAgain: (MessageId) -> Unit,
    val onReact: (MessageId, Reaction?) -> Unit,
    val onDeleteForMe: (MessageId) -> Unit,
    val onDeleteForAll: (MessageId) -> Unit,
    val onPlayOrStop: (MessageId) -> Unit,
)

/** What the user can do in a chat. Nothing has a default, so that a button that is forgotten stops the build. */
internal class ChatActions(
    val message: MessageActions,
    val onSend: (String) -> Unit,
    val onDraft: (text: String, isLeaving: Boolean) -> Unit,
    val onReply: (MessageId?) -> Unit,
    /** Who has read this one is asked for, until it is null. */
    val onLookAt: (MessageId?) -> Unit,
    val onOnScreen: (Boolean) -> Unit,
    val onVisible: (MessageId?) -> Unit,
    /** The microphone is allowed. Free goes on without a finger. */
    val onRecord: (isFree: Boolean) -> Unit,
    /** What can be done after that. */
    val record: RecordWays,
    val onBack: () -> Unit,
    /** To the chat of another squad. */
    val onOpen: (String) -> Unit,
    /** The squad is gone, or this phone is no longer in it. */
    val onGone: () -> Unit,
    /** To the page of an SOS that goes on. */
    val onSos: (ChatEntry.Sos) -> Unit,
    /** To the question whether this phone goes on the trek of the squad. */
    val onJoinTrek: () -> Unit,
)

internal fun actionsOf(
    viewModel: ChatViewModel, onBack: () -> Unit, onOpen: (String) -> Unit, onGone: () -> Unit,
    onSos: (ChatEntry.Sos) -> Unit, onJoinTrek: () -> Unit,
) = ChatActions(
    message = MessageActions(
        onTryAgain = viewModel::tryAgain, onReact = viewModel::react, onDeleteForMe = viewModel::deleteForMe,
        onDeleteForAll = viewModel::deleteForAll, onPlayOrStop = viewModel::playOrStop,
    ),
    onSend = viewModel::send,
    onDraft = viewModel::saveDraft,
    onReply = viewModel::reply,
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

/** What a chat shows. */
internal class ChatData(
    val roomId: String,
    val squads: SquadState,
    val chat: ChatState,
    val sounds: ChatSounds,
    /** Who has read the message that is held. */
    val readBy: ReadBy?,
    val photos: ChatPhotos,
    val ownBattery: Int?,
    /** Null unless a trek with this squad is running. */
    val talk: TalkKey?,
)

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

/** How a chat opens. */
internal class ChatStart(
    /** The message that the search found, or null. */
    val at: MessageId?,
    /** The sheet that is open at once, because a notification led to it. */
    val sheet: ChatPart?,
    val growth: ChatGrowth,
)

/** The [squad] of a chat among [all] squads. This phone may have [left] it, and then [squad] is null. */
internal class ChatSquad(val all: SquadState, val squad: SquadSummary?, val left: LeftChat?) {
    val access: ChatAccess = when {
        left != null -> ChatAccess.ReadOnly
        squad?.link == LinkState.SquadGone -> ChatAccess.NoSending
        else -> ChatAccess.Full
    }
}

@Composable
private fun ChatSquad.name(): String = left?.name() ?: squad?.name().orEmpty()

@Composable
internal fun ChatScreen(
    data: ChatData, actions: ChatActions, squadActions: SquadActions, news: SquadNews, start: ChatStart,
    sosButton: @Composable (Modifier) -> Unit, onMessage: (String) -> Unit,
    place: ChatPlace = rememberChatPlace(), drafts: ChatDrafts = chatDrafts(data.roomId),
) {
    // Nothing that happens to a squad may take the page away from under a finger on its SOS button.
    val squads = keptDuringSos(data.squads)
    BackHandler(SosTouch.isHeld) { }
    val current = squads.squad(data.roomId)
    val last = remember { Ref<SquadSummary>() }
    if (current != null) last.value = current
    val left = keptDuringSos(data.photos.left).takeIf { current == null }
    val squad = ChatSquad(squads, last.value.takeIf { left == null }, left)
    val isGone = squads.isKnown && current == null && left == null && data.photos.isLeftKnown
    LaunchedEffect(isGone) { if (isGone) actions.onGone() }

    val name = squad.name()
    val sounds = data.sounds
    val now: () -> Long = rememberSeconds()::longValue
    val open = rememberChatOpen(start.sheet, news)
    TellDraftNews(drafts, onMessage)
    val sources = rememberPhotoSources(drafts, onMessage)
    val opened = rememberMessage(open.full, data.chat.lines)
    val over = chatPage(drafts.photos, opened)
    TidyWhenCovered(over != null, data.chat.isKnown, open)
    OnScreen(isCovered = open.part != null || over != null, actions.onOnScreen)
    StopRecording(sounds.recording, actions.record.onStop)
    KeepScreenOn(sounds.recording)
    val draft = rememberDraft(data.chat, actions.onDraft)
    TakeWordsLeft(drafts, draft)

    val hasSound = rememberHasSound(sounds, onMessage)
    val ways = rememberMessageWays(data, actions, open, place, squad.access, hasSound, onMessage)
    val writeWays = rememberWriteWays(draft, open, actions, sounds.isFree, hasSound, sosButton, onMessage)
    val savePhoto = rememberSavePhoto(data.photos.actions.onSave, name, onMessage)
    // Its message may go while the menu is open. The page behind it must then be there again for screen readers.
    if (open.held?.let { data.chat.lines.message(it.id) == null } == true) open.held = null
    val canReply = squad.access == ChatAccess.Full && opened?.isOut == true
    val photoWays = photoWaysOf(actions, open, savePhoto, canReply)

    CompositionLocalProvider(
        LocalContentColor provides LocalPageColors.current.content,
        LocalPhotoPictures provides data.photos.actions.pictures,
    ) {
        GrowingPage(
            start.growth, sosButton, isDark = over is ChatPage.Of && over.message.body is ChatBody.Photo,
            over = {
                ChatPages(
                    over, drafts, name, data.photos.actions, now, sources.onGallery, photoWays,
                    from = { open.placeOf(open.bubbles[it.key()]) },
                )
                HeldMenu(data, open, actions, squad.access, savePhoto, onMessage)
            },
        ) {
            ChatHills()
            Column(
                Modifier.fillMaxSize().onPlaced { open.page = it }
                    .then(if (open.held == null && over == null) Modifier else Modifier.clearAndSetSemantics { })
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ChatTop(data, squad, actions, open, now)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ChatMiddle(data.chat, squad, onInvite = { open.show(ChatPart.Invite) }) {
                        ChatMessages(
                            data.chat, place, start.at, open.held?.id, sounds.playing, now, ways, actions.onVisible,
                            actions.onSos,
                        )
                    }
                }
                if (data.talk != null) VoiceLine(sounds.voice)
                ChatBottom(data, squad.access, draft, writeWays, open)
            }
        }
    }
    LaunchedEffect(open.part) { squadActions.onDetails(data.roomId.takeIf { open.part == ChatPart.Details }) }
    ChatSheets(data, squad, open, actions, squadActions, now, sosButton, onMessage)
    PhotoSheets(data, name, open, drafts, sources, now, sosButton, onMessage)
}

private fun photoWaysOf(
    actions: ChatActions, open: ChatOpen, onSave: (suspend (ChatEntry.Message) -> Boolean)?, canReply: Boolean,
): PhotoWays {
    val close = { open.full = null }
    val reply: (MessageId) -> Unit = { id ->
        close()
        actions.onReply(id)
        open.focus.requestFocus()
    }
    return PhotoWays(onSave, reply.takeIf { canReply }, close)
}

/** The [messages], or a hint while there are none. Nothing until the storage has answered. */
@Composable
private fun ChatMiddle(chat: ChatState, about: ChatSquad, onInvite: () -> Unit, messages: @Composable () -> Unit) {
    if (!chat.isKnown) return
    if (!chat.isEmpty) return messages()
    val isAlone = about.access == ChatAccess.Full && about.squad?.members?.isEmpty() == true
    EmptyChat(onInvite.takeIf { isAlone }, chat.isServerOld, Modifier.fillMaxSize())
}

/** Where the user writes and speaks, or why they cannot. */
@Composable
private fun ChatBottom(data: ChatData, access: ChatAccess, draft: Draft, ways: WriteWays, open: ChatOpen) =
    when (access) {
        ChatAccess.Full ->
            ChatFoot(draft.text, data.chat.reply, data.sounds.recording, data.talk, ways, open.focus)

        ChatAccess.NoSending -> ProblemLine(
            stringResource(R.string.squad_gone_text),
            Modifier.widthIn(max = MaxWidth.list).fillMaxWidth().padding(Space.xl),
        )

        ChatAccess.ReadOnly -> LeadStrip(
            stringResource(R.string.squad_left_choose), { open.show(ChatPart.Left) },
            Modifier.padding(bottom = Space.m),
        )
    }

/** The head of the page, and what is important now. */
@Composable
private fun ColumnScope.ChatTop(
    data: ChatData, about: ChatSquad, actions: ChatActions, open: ChatOpen, now: () -> Long,
) {
    val squad = about.squad
    val toDetails = { open.show(ChatPart.Details) }
    ChatHead(squad, now, actions.onBack, toDetails, left = about.left?.name())
    // Below the head, so that SOS stays where it is.
    FlowRoomOf(squad?.trek.takeIf { about.access == ChatAccess.Full }) { trek ->
        if (squad != null) {
            val me = Me(about.all.name, picture = about.all.ownPicture)
            ChatTrekBar(squad, trek, me, onWho = { open.show(ChatPart.Trek) }, actions.onJoinTrek)
        }
    }
    if (squad != null) RequestStrip(squad.shownRequests, toDetails)
    val soon = data.photos.soon
    if (soon != null) LeadStrip(soonText(soon.count, soon.today), { open.show(ChatPart.SavePhotos) })
    // A recording that was not sent yet.
    val waitingIn = about.all.squad(data.sounds.waitingIn)
    if (waitingIn != null) {
        val waits = stringResource(R.string.chat_recording_waits, waitingIn.name())
        LeadStrip(waits, { actions.onOpen(waitingIn.roomId) })
    }
}

/** Tells whether something can be heard or recorded. If live talk has the sound, it also says so to the user. */
@Composable
private fun rememberHasSound(sounds: ChatSounds, onMessage: (String) -> Unit): () -> Boolean {
    val isFree = sounds.isFree
    val whyBusy = if (sounds.voice.isTalking) stringResource(R.string.chat_live_first) else whyBusy(sounds.voice)
    return remember(isFree, whyBusy) {
        {
            if (!isFree) onMessage(whyBusy)
            isFree
        }
    }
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
