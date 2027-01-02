package com.trektalk.shared.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.chat.*
import com.trektalk.shared.domain.chat.*
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.presentation.asState
import com.trektalk.shared.presentation.collectFailures
import com.trektalk.shared.storage.couldSave
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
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
    /** False while older messages are still being read. */
    val isWhole: Boolean = true,
)

sealed interface ChatEffect {
    /** The recording was too short, so nothing was sent. */
    data object HoldToRecord : ChatEffect

    /** A recording in another chat still waits to be sent or thrown away. */
    data object RecordingElsewhere : ChatEffect
    data object MicrophoneFailed : ChatEffect
    data object PlayingFailed : ChatEffect

    /** Nothing can be saved, mostly because the storage is full. [text] was not sent and goes back into the field. */
    data class NotSaved(val text: String = "") : ChatEffect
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

    /** What was told last: the newest message that was seen, and the first unread one at that time. */
    private var told: Pair<MessageId, MessageId>? = null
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
            isServerOld, content.isWhole,
        )
    }.flowOn(background).asState(this, ChatState())

    /** In whichever chat it is. */
    private val anyRecording: StateFlow<Recording?> = voice?.recording ?: MutableStateFlow(null)

    /** Apart from the messages, because these change many times a second. */
    val recording: StateFlow<Recording?> =
        anyRecording.map { it?.takeIf { now -> now.roomId == roomId } }.asState(this, null, SharingStarted.Eagerly)

    /** The other squad that a recording still waits for. Until then nothing new can be recorded. */
    val waitingIn: StateFlow<String?> =
        anyRecording.map { it?.roomId?.takeIf { other -> other != roomId } }.asState(this, null)
    val playing: StateFlow<Playing?> =
        (voice?.playing ?: MutableStateFlow(null)).map { it?.takeIf { now -> now.roomId == roomId } }
            .asState(this, null)

    /** Who has read the message that [lookAt] names. */
    val readBy: StateFlow<ReadBy?> = lookedAt.flatMapLatest { id ->
        if (id == null || chats == null) flowOf(null) else chats.readBy(roomId, id)
    }.asState(this, null)

    init {
        if (voice != null) {
            collectFailures(voice.microphoneFailed, voice::microphoneFailureSeen) {
                hasFailed = true
                mutableEffects.send(ChatEffect.MicrophoneFailed)
            }
            collectFailures(voice.playingFailed, voice::playingFailureSeen) {
                mutableEffects.send(ChatEffect.PlayingFailed)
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
        val id = visible?.takeIf { isOnScreen } ?: return
        val now = newest
        val first = now.firstUnread ?: return
        // An older message that arrives late is unread too, although the newest one stays the same.
        if (told == id to first) return
        // From the end, because that is where people read.
        val at = now.indexOf(id)
        val unreadAt = now.indexOf(first)
        if (at < 0 || unreadAt < 0 || at < unreadAt) return
        told = id to first
        work.launch { couldSave { chats.seen(roomId, id) } }
    }

    // Writing

    fun send(text: String) {
        val chats = chats ?: return
        val clean = clean(text)
        if (clean.isEmpty()) return
        draftJob?.cancel()
        val replyTo = takeReply()
        work.launch {
            if (couldSave { chats.send(roomId, clean, replyTo) }) {
                couldSave { chats.saveDraft(roomId, "") }
            } else {
                // Unless the user has chosen another message to answer meanwhile.
                replyId.compareAndSet(null, replyTo)
                show(ChatEffect.NotSaved(clean))
            }
        }
    }

    /** Kept a moment after the last letter, or at once when the chat is left. */
    fun saveDraft(text: String, isLeaving: Boolean = false) {
        val chats = chats ?: return
        draftJob?.cancel()
        draftJob = work.launch {
            if (!isLeaving) delay(DRAFT_MILLIS)
            couldSave { chats.saveDraft(roomId, text) }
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
        // Trying again is safe, because the same draft sends nothing twice.
        var sent = PhotosSent(fitting.indices.toList())
        work.async { couldSave { sent = chats.sendPhotos(roomId, fitting, clean(text), replyTo, draft) } }.await()
        if (sent.refused.size < fitting.size) dropReply(replyTo)
        return sent.copy(refused = sent.refused + (fitting.size until photos.size))
    }

    suspend fun sendPlace(place: FoundPlace, text: String, draft: String): PlaceSent {
        val chats = chats ?: return PlaceSent.TooOld
        val replyTo = replyNow()
        var result = PlaceSent.NotSaved
        work.async { couldSave { result = chats.sendPlace(roomId, place, clean(text), replyTo, draft) } }.await()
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
        work.launch { if (!couldSave { chats.action() }) show(ChatEffect.NotSaved()) }
    }

    // Voice

    /** Needs the microphone permission. [isFree] goes on without a finger. */
    fun record(isFree: Boolean = false) {
        val voice = voice ?: return
        if (ownRecording() != null) return
        hasFailed = false
        // One that waits for a squad that is gone makes room. Any other stays.
        voice.start(roomId)
        val now = anyRecording.value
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
        val now = anyRecording.value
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
                var isSent = false
                when {
                    !couldSave { isSent = voice.send(replyTo) } -> show(ChatEffect.NotSaved())
                    isSent -> replyId.value = null
                    else -> show(ChatEffect.HoldToRecord)
                }
            } finally {
                isSending = false
            }
        }
    }

    fun playOrStop(id: MessageId) {
        voice?.playOrStop(roomId, id)
    }

    /** Not from [recording], which may be a moment behind. */
    private fun ownRecording() = anyRecording.value?.takeIf { it.roomId == roomId }

    private fun show(effect: ChatEffect) {
        mutableEffects.trySend(effect)
    }

    private companion object {
        const val DRAFT_MILLIS = 500L
    }
}

/** -1 if it is not there. */
private fun ChatContent.indexOf(id: MessageId): Int =
    entries.indexOfLast { it is ChatEntry.Message && it.id == id }

private fun ChatContent.message(id: MessageId): ChatEntry.Message? =
    entries.getOrNull(indexOf(id)) as? ChatEntry.Message
