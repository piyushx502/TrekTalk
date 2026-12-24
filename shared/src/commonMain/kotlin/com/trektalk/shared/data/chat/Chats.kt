package com.trektalk.shared.data.chat

import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
}
