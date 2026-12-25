package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.MemberEntity
import com.trektalk.shared.storage.OutboxMessage

/** Goes into the outbox after something else, with the identity that it has already. */
class FollowUp(val content: Content, val capturedAt: Long, val id: MessageId)

/** The features that use the squad: voice, map, SOS and chat. */
interface SquadListener {
    /** Called once for each message, inside the database transaction that remembers it. Must not block for long. */
    fun received(roomId: String, message: ReceivedMessage, live: Boolean)

    /** This phone's own [message] is waiting to be sent. Called inside the transaction that adds it to the outbox. */
    fun queued(roomId: String, message: ReceivedMessage, outboxId: Long) = Unit

    /** A message from the outbox is stored on the server. Called inside the transaction that removes it. */
    fun sent(message: OutboxMessage)

    /**
     * What may be sent only after this [message], which the server keeps under [storedId]. Called after [sent] and in
     * the same transaction, so that closing the app cannot separate the two.
     */
    fun followUp(message: OutboxMessage, storedId: String): FollowUp? = null

    /** The server will never take this message. */
    fun notSent(type: MessageType)

    /** Like [notSent], for those who need to know which message. Called inside the transaction that removes it. */
    fun refused(message: OutboxMessage) {
        MessageType.of(message.type)?.let(::notSent)
    }

    /** The server takes no more messages of this kind for now, or takes them again. */
    fun allowance(roomId: String, lane: Lane, isUsedUp: Boolean) = Unit

    /** Called inside the transaction that saves who is in the squad, without this phone. */
    fun membersSaved(roomId: String, before: List<MemberEntity>, after: List<MemberEntity>) = Unit

    /** This phone can lock messages for the squad now. */
    fun keyReceived(roomId: String) = Unit

    /** The phone was last connected at [last], and the server has deleted what is older than [keepSeconds] since. */
    fun missed(roomId: String, last: Long, keepSeconds: Long) = Unit

    /** Whether the server keeps messages for 15 days and has an own allowance for writing, and one for photos. */
    fun serverSeen(knowsChat: Boolean, knowsPhotos: Boolean) = Unit

    /**
     * The user leaves this squad, but messages can still be sent to it. Returns false if something that the squad
     * should know could not be told.
     */
    suspend fun leaving(roomId: String): Boolean = true
}

class SquadListeners(private vararg val all: SquadListener) : SquadListener {
    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) =
        all.forEach { it.received(roomId, message, live) }

    override fun sent(message: OutboxMessage) = all.forEach { it.sent(message) }
    override fun followUp(message: OutboxMessage, storedId: String): FollowUp? =
        all.firstNotNullOfOrNull { it.followUp(message, storedId) }

    override fun notSent(type: MessageType) = all.forEach { it.notSent(type) }
    override fun queued(roomId: String, message: ReceivedMessage, outboxId: Long) =
        all.forEach { it.queued(roomId, message, outboxId) }

    override fun refused(message: OutboxMessage) = all.forEach { it.refused(message) }
    override fun allowance(roomId: String, lane: Lane, isUsedUp: Boolean) =
        all.forEach { it.allowance(roomId, lane, isUsedUp) }

    override fun membersSaved(roomId: String, before: List<MemberEntity>, after: List<MemberEntity>) =
        all.forEach { it.membersSaved(roomId, before, after) }

    override fun keyReceived(roomId: String) = all.forEach { it.keyReceived(roomId) }
    override fun missed(roomId: String, last: Long, keepSeconds: Long) =
        all.forEach { it.missed(roomId, last, keepSeconds) }

    override fun serverSeen(knowsChat: Boolean, knowsPhotos: Boolean) =
        all.forEach { it.serverSeen(knowsChat, knowsPhotos) }

    override suspend fun leaving(roomId: String): Boolean = all.map { it.leaving(roomId) }.all { it }
}
