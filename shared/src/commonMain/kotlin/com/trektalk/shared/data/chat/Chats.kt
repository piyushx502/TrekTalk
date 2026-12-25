package com.trektalk.shared.data.chat

import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotoToSave
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf

/** The chats of all squads on this phone. Nothing here needs a signal: what cannot be sent waits. */
interface Chats {
    /** By roomId. */
    val previews: StateFlow<Map<String, ChatPreview>>

    /** The server file for the chat was not run. Messages stay only 24 hours, and share the allowance with talk. */
    val isServerOld: StateFlow<Boolean> get() = MutableStateFlow(false)

    fun content(roomId: String): Flow<ChatContent>
    fun readBy(roomId: String, id: MessageId): Flow<ReadBy>

    suspend fun send(roomId: String, text: String, replyTo: MessageId? = null)
    suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId? = null)

    /** Also for one that waits for the allowance. The server is then asked at once. */
    suspend fun tryAgain(roomId: String, id: MessageId)

    /** Null takes the own reaction away. */
    suspend fun react(roomId: String, id: MessageId, reaction: Reaction?)
    suspend fun deleteForMe(roomId: String, id: MessageId)
    suspend fun deleteForAll(roomId: String, id: MessageId)

    /** Everything up to [id] was visible on the screen. */
    suspend fun seen(roomId: String, id: MessageId)
    suspend fun saveDraft(roomId: String, text: String)
    suspend fun search(words: String): List<ChatHit>

    /** The sound of a voice message or live talk. Null if this phone does not have it. */
    suspend fun sound(roomId: String, id: MessageId): List<OpusPacket>?
    suspend fun played(roomId: String, id: MessageId)

    // Photos and places

    /**
     * At most MAX_PHOTOS_AT_ONCE, each as a message of its own. [text] and [replyTo] go with the first one that is
     * sent. [draft] is an ID that the screen makes for what the user puts together. A photo of the same draft is sent
     * only once, however often this is called, also after a restart, and then counts as sent. Those that were refused
     * can be replaced and sent again with the same draft.
     */
    suspend fun sendPhotos(
        roomId: String, photos: List<OutgoingPhoto>, text: String, replyTo: MessageId?, draft: String,
    ): PhotosSent = PhotosSent(emptyList())

    /** One [draft] sends one place, however often this is called. */
    suspend fun sendPlace(
        roomId: String, place: FoundPlace, text: String, replyTo: MessageId?, draft: String,
    ): PlaceSent = PlaceSent.Sent

    /** The JPEG. Null if it is not on this phone. */
    suspend fun photo(roomId: String, id: MessageId): ByteArray? = null

    /** The user has tapped it, so the setting for loading does not count. Returns once it is here or has failed. */
    suspend fun loadPhoto(roomId: String, id: MessageId) = Unit

    /** All photos of a chat that were not saved yet, without the own ones from the gallery. The oldest first. */
    suspend fun photosToSave(roomId: String): List<PhotoToSave> = emptyList()

    /** [saved] is what PhotoAlbums.save returned. */
    suspend fun photoSaved(roomId: String, id: MessageId, saved: String) = Unit

    /** What PhotoAlbums.save returned for this photo earlier. */
    suspend fun savedPhoto(roomId: String, id: MessageId): String? = null

    /**
     * Squads with unsaved photos that are deleted today or tomorrow, by the time zone of the phone. A warning that
     * comes once a day at 9:00 is then never too late for a photo that is deleted at 9:05.
     */
    val expiringPhotos: Flow<List<ExpiringPhotos>> get() = flowOf(emptyList())

    /** Squads that have removed this phone, while photos in their chat are not saved. */
    val leftChats: Flow<List<LeftChat>> get() = flowOf(emptyList())

    /** The user has chosen, so this chat is deleted now. */
    suspend fun forgetLeftChat(roomId: String) = Unit
}
