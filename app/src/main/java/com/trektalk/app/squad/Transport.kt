package com.trektalk.app.squad

import com.trektalk.shared.Invite
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** The squad was deleted, or the invite is not valid for it. */
class SquadGoneException : Exception()
class SquadFullException : Exception()
class TooManyRequestsException : Exception()

/** Creates and leaves squads. Everything here needs the internet and throws if it fails. */
interface SquadServer {
    suspend fun create(invite: Invite)
    suspend fun join(invite: Invite)
    suspend fun leave(roomId: String)
}

/** A way to reach the squad. It carries locked messages and cannot read them. Radio will be a second one. */
interface Transport {
    /** Returns once messages can be sent and received. Throws if that fails. */
    suspend fun connect(invite: Invite): Connection
}

interface Connection {
    /** Ends when the connection is lost. Collect it only once. */
    val incoming: Flow<ByteArray>

    /** Reaches only the phones that are connected now. */
    suspend fun send(message: ByteArray)

    /** Keeps a message for phones that are offline. Storing the same [id] again does nothing. */
    suspend fun store(id: UUID, message: ByteArray)

    /** Messages stored since [since], oldest first, starting at [offset]. The times are the server's. */
    suspend fun fetchStored(since: String?, offset: Int): List<StoredMessage>

    /** Call regularly, so that access does not expire. */
    suspend fun keepAlive()

    suspend fun close()
}

/** [message] is null if the stored text could not be read. */
class StoredMessage(val storedAt: String, val message: ByteArray?)
