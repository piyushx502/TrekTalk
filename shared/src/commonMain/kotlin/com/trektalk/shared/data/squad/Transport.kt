package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.flow.Flow

enum class RequestState { Waiting, Accepted, None }

/** What the server knows about a squad. Cards and keys are locked. */
class SquadInfo(
    val ownUserId: String,
    val keyVersion: Int,
    val lockedKey: ByteArray,
    /** Includes this phone. */
    val members: List<SquadMember>,
    /** Request IDs with their cards. Empty for people who may not answer them. */
    val requests: Map<String, ByteArray>,
    /** Somebody left who still has the squad key, so an admin's phone should make a new one. */
    val isKeyDue: Boolean = false,
    /** Name and colour, locked. Null if nobody chose them, or if the server does not know them yet. */
    val look: ByteArray? = null,
    /** Changes with every new picture. 0 means that there is none. */
    val pictureVersion: Int = 0,
    /**
     * The squad keys before this one, by version and locked for this phone, for messages that are still stored.
     * Null if chat.sql was not run on the server yet.
     */
    val olderKeys: Map<Int, ByteArray>? = null,
    /** False if photos.sql was not run on the server yet. */
    val knowsPhotos: Boolean = false,
    /** The number of each member's picture, by user ID. Null if portraits.sql was not run on the server yet. */
    val portraits: Map<String, Long>? = null,
)

/** The picture of a squad, locked. */
class LockedPicture(val version: Int, val picture: ByteArray)

/** The picture of a member, locked. */
class LockedPortrait(val version: Long, val picture: ByteArray)

class SquadMember(val userId: String, val role: Role, val card: ByteArray)

/**
 * Who is in the squad. The server enforces the rules.
 * Everything here needs the internet and throws an [AppError] if it fails.
 */
interface SquadServer {
    suspend fun create(invite: Invite, card: ByteArray, lockedKey: ByteArray)

    /** Replaces an earlier request from this phone. */
    suspend fun ask(invite: Invite, card: ByteArray)
    suspend fun requestState(invite: Invite): RequestState

    /** Also takes back a request. */
    suspend fun leave(roomId: String)
    suspend fun state(roomId: String): SquadInfo
    suspend fun accept(roomId: String, requestId: String, keyVersion: Int, lockedKey: ByteArray)
    suspend fun decline(roomId: String, requestId: String)

    /** [lockedKeys] holds the new squad key for each remaining member, by user ID. */
    suspend fun remove(roomId: String, userId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>)

    /** Like [remove], after somebody left by themselves. */
    suspend fun renewKey(roomId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>)
    suspend fun setAdmin(roomId: String, userId: String, isAdmin: Boolean)

    /** For the creator and admins. A [picture] of null keeps the one there is, and an empty one removes it. */
    suspend fun setLook(roomId: String, look: ByteArray, picture: ByteArray?)

    /** Null if the squad has none. */
    suspend fun picture(roomId: String): LockedPicture?

    /** This phone's own picture in one squad. An empty one removes it. Returns its number, or 0 without one. */
    suspend fun setMyPicture(roomId: String, picture: ByteArray): Long

    /** Null if that member has none. */
    suspend fun memberPicture(roomId: String, userId: String): LockedPortrait?
}

/** A way to reach the squad. It carries locked messages and cannot read them. Radio will be a second one. */
interface Transport {
    /** Returns once messages can be sent and received. Throws if that fails. */
    suspend fun connect(roomId: String): Connection

    /** What the server has stored, without a live connection. For a phone that was only woken for a moment. */
    fun stored(roomId: String): StoredMessages
}

interface StoredMessages {
    /**
     * At most [limit] stored messages that follow [after], the oldest first. A place in the list would not do, because
     * the server deletes old messages meanwhile. With [lane] only messages of that kind, which needs chat.sql. Photos
     * are among the voice messages unless this [skipsPhotos], which needs photos.sql.
     */
    suspend fun fetchStored(
        after: StoredPlace?, lane: Lane? = null, limit: Int = 50, skipsPhotos: Boolean = false,
    ): List<StoredMessage>

    /** The message with this [id]. Null if the server does not have it, or does not show it to this phone. */
    suspend fun fetchOne(id: String): StoredMessage?
}

interface Connection : StoredMessages {
    /** Ends when the connection is lost. Collect it only once. */
    val incoming: Flow<ByteArray>

    /** Another phone changed who is in the squad, or stored a voice message. Collect it only once. */
    val changes: Flow<Unit>

    /** Reaches only the phones that are connected now. */
    suspend fun send(message: ByteArray)

    /** Tells the connected phones to ask the server who is in the squad, and for new voice messages. */
    suspend fun announceChange()

    /** Keeps a message for phones that are offline. Storing the same [id], a UUID, again does nothing. */
    suspend fun store(id: String, message: ByteArray)

    /** Call regularly, so that access does not expire. */
    suspend fun keepAlive()

    suspend fun close()
}

/** [message] is null if the stored text could not be read. [storedAt] is the server's time. */
class StoredMessage(val storedAt: String, val message: ByteArray?, val id: String = "") {
    val place: StoredPlace get() = StoredPlace(storedAt, id)
}

/** The last message that was read. Without an [id], everything from [storedAt] on follows. */
data class StoredPlace(val storedAt: String, val id: String? = null)
