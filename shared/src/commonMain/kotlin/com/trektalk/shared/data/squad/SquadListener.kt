package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.storage.OutboxMessage

/** The features that use the squad: voice, map and SOS. */
interface SquadListener {
    /** Called once for each message, inside the database transaction that remembers it. Must not block for long. */
    fun received(roomId: String, message: ReceivedMessage, live: Boolean)

    /** A message from the outbox is stored on the server. */
    fun sent(message: OutboxMessage)

    /** The server will never take this message. */
    fun notSent(type: MessageType)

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
    override fun notSent(type: MessageType) = all.forEach { it.notSent(type) }
    override suspend fun leaving(roomId: String): Boolean = all.map { it.leaving(roomId) }.all { it }
}
