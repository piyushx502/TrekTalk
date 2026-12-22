package com.trektalk.app.squad

import com.trektalk.app.data.Role
import com.trektalk.shared.domain.crypto.Invite
import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** The squad was deleted, or the invite is not valid for it. */
class SquadGoneException : Exception()

/** The squad exists, but this phone is not in it. */
class NotAMemberException : Exception()
class NotAllowedException : Exception()
class SquadFullException : Exception()
class TooManyWaitingException : Exception()
class TooManyRequestsException : Exception()

/** The request was answered, or the person has left, before this. */
class AlreadyAnsweredException : Exception()

/** The server will never take this message, for example because it is too large. */
class MessageRefusedException : Exception()

/** This person has stored as much as the server allows in an hour. The message can be stored later. */
class TooManyMessagesException : Exception()

/** Members or the key changed in the meantime. Get the new state and try again. */
class SquadChangedException : Exception()

enum class RequestState { Waiting, Accepted, None }

/** What the server knows about a squad. Cards and keys are locked. */
class SquadState(
    val ownUserId: String,
    val keyVersion: Int,
    val lockedKey: ByteArray,
    /** Includes this phone. */
    val members: List<SquadMember>,
    /** Request IDs with their cards. Empty for people who may not answer them. */
    val requests: Map<String, ByteArray>,
)

class SquadMember(val userId: String, val role: Role, val card: ByteArray)

/** Who is in the squad. The server enforces the rules. Everything here needs the internet and throws if it fails. */
interface SquadServer {
    suspend fun create(invite: Invite, card: ByteArray, lockedKey: ByteArray)

    /** Replaces an earlier request from this phone. */
    suspend fun ask(invite: Invite, card: ByteArray)
    suspend fun requestState(invite: Invite): RequestState

    /** Also takes back a request. */
    suspend fun leave(roomId: String)
    suspend fun state(roomId: String): SquadState
    suspend fun accept(roomId: String, requestId: String, keyVersion: Int, lockedKey: ByteArray)
    suspend fun decline(roomId: String, requestId: String)

    /** [lockedKeys] holds the new squad key for each remaining member, by user ID. */
    suspend fun remove(roomId: String, userId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>)
    suspend fun setAdmin(roomId: String, userId: String, isAdmin: Boolean)
}

/** A way to reach the squad. It carries locked messages and cannot read them. Radio will be a second one. */
interface Transport {
    /** Returns once messages can be sent and received. Throws if that fails. */
    suspend fun connect(roomId: String): Connection
}

interface Connection {
    /** Ends when the connection is lost. Collect it only once. */
    val incoming: Flow<ByteArray>

    /** Another phone changed who is in the squad. Collect it only once. */
    val changes: Flow<Unit>

    /** Reaches only the phones that are connected now. */
    suspend fun send(message: ByteArray)

    /** Tells the connected phones to ask the server who is in the squad. */
    suspend fun announceChange()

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
