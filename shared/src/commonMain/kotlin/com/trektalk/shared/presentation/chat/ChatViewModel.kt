package com.trektalk.shared.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.chat.ChatVoice
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.data.chat.OpenChat
import com.trektalk.shared.data.chat.Playing
import com.trektalk.shared.data.chat.Recording
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.shared.domain.chat.MAX_PHOTOS_AT_ONCE
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.asState
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

data class ChatState(
    /** False for the moment until the messages are read. */
    val isKnown: Boolean = false,
    /** The oldest first. */
    val lines: List<ChatLine> = emptyList(),
    /** Nobody has written anything yet. */
    val isEmpty: Boolean = true,
    val unread: Int = 0,
    /** What was typed before the chat was left. */
    val draft: String = "",
    /** The message that the next one answers. */
    val reply: ChatEntry.Message? = null,
    /** The server forgets everything after 24 hours, because its file for the chat was not run. */
    val isServerOld: Boolean = false,
)

sealed interface ChatEffect {
    /** The recording was too short, so nothing was sent. */
    data object HoldToRecord : ChatEffect

    /** A recording in another chat still waits to be sent or thrown away. */
    data object RecordingElsewhere : ChatEffect
    data object MicrophoneFailed : ChatEffect
    data object PlayingFailed : ChatEffect
}

/**
 * One open chat. [work] outlives the screen, so that what was just written is also sent if the chat is left at once.
 * [chats] and [voice] are null in a build without a server.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val roomId: String,
    private val chats: Chats?,
    private val voice: ChatVoice?,
    private val work: CoroutineScope,
    background: CoroutineContext,
    private val openChat: OpenChat = OpenChat(),
    private val zone: () -> TimeZone = TimeZone::currentSystemDefault,
) : ViewModel() {
    private val mutableEffects = Channel<ChatEffect>(Channel.BUFFERED)
    val effects: Flow<ChatEffect> = mutableEffects.receiveAsFlow()

    /** Written on the background thread. */
    @Volatile
    private var newest = ChatContent(isKnown = false)
    private val mark = MutableStateFlow<NewMark?>(null)
    private val replyId = MutableStateFlow<MessageId?>(null)
    private val lookedAt = MutableStateFlow<MessageId?>(null)
    private var isOnScreen = false
    private var visible: MessageId? = null
    private var told: MessageId? = null
    private var draftJob: Job? = null
    private var isSending = false
    private var hasFailed = false

    private val content: Flow<ChatContent> = (chats?.content(roomId) ?: flowOf(ChatContent())).onEach(::arrived)

    val state: StateFlow<ChatState> = combine(
        content, mark, replyId, chats?.isServerOld ?: flowOf(false),
    ) { content, _, replyId, isServerOld ->
        ChatState(
            // The mark of this content may not have come through its flow yet.
            content.isKnown, chatLines(content.entries, mark.value, zone()), content.entries.isEmpty(), content.unread,
            content.draft,
            // One that was deleted meanwhile can no longer be answered.
            replyId?.let { id -> content.message(id) }?.takeIf { it.body != ChatBody.Deleted },
            isServerOld,
        )
    }.flowOn(background).asState(this, ChatState())

    /** Apart from the messages, because these change many times a second. */
    val recording: StateFlow<Recording?> =
        (voice?.recording ?: MutableStateFlow(null)).map { it?.takeIf { now -> now.roomId == roomId } }
            .asState(this, null, SharingStarted.Eagerly)

    /** The other squad that a recording still waits for. Until then nothing new can be recorded. */
    val waitingIn: StateFlow<String?> = (voice?.recording ?: MutableStateFlow(null))
        .map { it?.roomId?.takeIf { other -> other != roomId } }.asState(this, null)
    val playing: StateFlow<Playing?> =
        (voice?.playing ?: MutableStateFlow(null)).map { it?.takeIf { now -> now.roomId == roomId } }
            .asState(this, null)

    /** Who has read the message that [lookAt] names. */
    val readBy: StateFlow<ReadBy?> = lookedAt.flatMapLatest { id ->
        if (id == null || chats == null) flowOf(null) else chats.readBy(roomId, id)
    }.asState(this, null)

    init {
        if (voice != null) {
            viewModelScope.launch {
                voice.microphoneFailed.collect { failed ->
                    if (failed) {
                        hasFailed = true
                        mutableEffects.send(ChatEffect.MicrophoneFailed)
                        voice.microphoneFailureSeen()
                    }
                }
            }
            viewModelScope.launch {
                voice.playingFailed.collect { failed ->
                    if (failed) {
                        mutableEffects.send(ChatEffect.PlayingFailed)
                        voice.playingFailureSeen()
                    }
                }
            }
        }
    }

    /** Comes on the background thread, before the lines are made from it. */
    private fun arrived(now: ChatContent) {
        val isFirst = !newest.isKnown && now.isKnown
        newest = now
        if (isFirst) markNew()
        viewModelScope.launch { tellSeen() }
    }

    private fun markNew() {
        val first = newest.firstUnread
        if (first != null && newest.unread > 0) mark.value = NewMark(first, newest.unread)
    }

    // Reading

    /** [isOnScreen] is false while the app is left or something lies over the chat. */
    fun setOnScreen(isOnScreen: Boolean) {
        // What came while nobody looked gets the line too.
        if (isOnScreen && !this.isOnScreen && newest.isKnown) markNew()
        this.isOnScreen = isOnScreen
        if (isOnScreen) openChat.shown(roomId) else openChat.left(roomId)
        tellSeen()
    }

    /** The newest message that can be seen. */
    fun setVisible(id: MessageId?) {
        visible = id
        tellSeen()
    }

    private fun tellSeen() {
        val chats = chats ?: return
        val id = visible?.takeIf { isOnScreen && it != told } ?: return
        val now = newest
        val first = now.firstUnread ?: return
        // From the end, because that is where people read.
        val entries = now.entries
        val at = entries.indexOfLast { it is ChatEntry.Message && it.id == id }
        val unreadAt = entries.indexOfLast { it is ChatEntry.Message && it.id == first }
        if (at < 0 || unreadAt < 0 || at < unreadAt) return
        told = id
        work.launch { chats.seen(roomId, id) }
    }

    // Writing

    fun send(text: String) {
        val chats = chats ?: return
        val clean = clean(text)
        if (clean.isEmpty()) return
        draftJob?.cancel()
        val replyTo = takeReply()
        work.launch {
            chats.send(roomId, clean, replyTo)
            chats.saveDraft(roomId, "")
        }
    }

    /** Kept a moment after the last letter, or at once when the chat is left. */
    fun saveDraft(text: String, isLeaving: Boolean = false) {
        val chats = chats ?: return
        draftJob?.cancel()
        draftJob = work.launch {
            if (!isLeaving) delay(DRAFT_MILLIS)
            chats.saveDraft(roomId, text)
        }
    }

    fun reply(id: MessageId?) {
        replyId.value = id
    }

    /** The state may be a moment behind, so a second message sent at once would answer the same one again. */
    private fun replyNow(): MessageId? = state.value.reply?.id?.takeIf { it == replyId.value }

    private fun takeReply(): MessageId? = replyNow().also { replyId.value = null }

    fun tryAgain(id: MessageId) = change { tryAgain(roomId, id) }

    private fun clean(text: String) = text.trim().take(MAX_CHAT_TEXT)

    // Photos and places

    /**
     * Each one is a message of its own. [text] goes with the first, because that one arrives first. The same [draft]
     * sends nothing twice. What was begun is finished even if the page is closed meanwhile.
     */
    suspend fun sendPhotos(photos: List<OutgoingPhoto>, text: String, draft: String): PhotosSent {
        val chats = chats ?: return PhotosSent(photos.indices.toList())
        if (photos.isEmpty()) return PhotosSent(emptyList())
        val replyTo = replyNow()
        val fitting = photos.take(MAX_PHOTOS_AT_ONCE)
        val sent = work.async { chats.sendPhotos(roomId, fitting, clean(text), replyTo, draft) }.await()
        if (sent.refused.size < fitting.size) dropReply(replyTo)
        return sent.copy(refused = sent.refused + (fitting.size until photos.size))
    }

    suspend fun sendPlace(place: FoundPlace, text: String, draft: String): PlaceSent {
        val chats = chats ?: return PlaceSent.TooOld
        val replyTo = replyNow()
        val result = work.async { chats.sendPlace(roomId, place, clean(text), replyTo, draft) }.await()
        if (result == PlaceSent.Sent) dropReply(replyTo)
        return result
    }

    /** The user may have chosen another message to answer meanwhile. */
    private fun dropReply(sent: MessageId?) {
        if (replyId.value == sent) replyId.value = null
    }

    /** The user has tapped it. */
    fun loadPhoto(id: MessageId) = change { loadPhoto(roomId, id) }

    /** Null if it is not on this phone. */
    suspend fun photo(id: MessageId): ByteArray? = chats?.photo(roomId, id)

    // One message

    /** Null when nobody asks any more. */
    fun lookAt(id: MessageId?) {
        lookedAt.value = id
    }

    fun react(id: MessageId, reaction: Reaction?) = change { react(roomId, id, reaction) }
    fun deleteForMe(id: MessageId) = change { deleteForMe(roomId, id) }
    fun deleteForAll(id: MessageId) = change { deleteForAll(roomId, id) }

    private fun change(action: suspend Chats.() -> Unit) {
        val chats = chats ?: return
        work.launch { chats.action() }
    }

    // Voice

    /** Needs the microphone permission. [isFree] goes on without a finger. */
    fun record(isFree: Boolean = false) {
        val voice = voice ?: return
        if (ownRecording() != null) return
        hasFailed = false
        // One that waits for a squad that is gone makes room. Any other stays.
        voice.start(roomId)
        val now = voice.recording.value
        when {
            now != null && now.roomId != roomId -> show(ChatEffect.RecordingElsewhere)
            isFree -> voice.lock()
        }
    }

    fun lockRecording() {
        voice?.lock()
    }

    fun stopRecording() {
        voice?.stop()
    }

    fun discardRecording() {
        if (ownRecording() != null) voice?.discard()
    }

    /** The finger was lifted. What goes on without it, or was stopped by something else, stays. */
    fun release() {
        val now = voice?.recording?.value
        when {
            // The microphone was not even open yet, and must not open after this.
            now == null -> if (!hasFailed) {
                voice?.discard()
                show(ChatEffect.HoldToRecord)
            }

            now.roomId == roomId && !now.isLocked && !now.isStopped -> sendRecording()
        }
    }

    fun sendRecording() {
        val voice = voice ?: return
        if (isSending || ownRecording() == null) return
        isSending = true
        val replyTo = replyNow()
        work.launch {
            try {
                if (voice.send(replyTo)) replyId.value = null else show(ChatEffect.HoldToRecord)
            } finally {
                isSending = false
            }
        }
    }

    fun playOrStop(id: MessageId) {
        voice?.playOrStop(roomId, id)
    }

    /** Not from [recording], which may be a moment behind. */
    private fun ownRecording() = voice?.recording?.value?.takeIf { it.roomId == roomId }

    private fun show(effect: ChatEffect) {
        mutableEffects.trySend(effect)
    }

    private companion object {
        const val DRAFT_MILLIS = 500L
    }
}

private fun ChatContent.message(id: MessageId): ChatEntry.Message? =
    entries.lastOrNull { it is ChatEntry.Message && it.id == id } as? ChatEntry.Message
