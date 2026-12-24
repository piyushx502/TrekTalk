package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.network.AppError
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

private val START = Instant.parse("2026-12-22T00:00:00Z")

/**
 * Stands in for Supabase, with the rules of join-approval.sql and leaving-and-new-members.sql.
 * Signal can be lost at any moment.
 */
class FakeServer(private val clock: () -> Long) {
    class MemberRow(var role: Role, val card: ByteArray, var key: ByteArray)
    class RequestRow(val userId: String, val card: ByteArray, val time: Long)
    class Room(val secret: String) {
        var keyVersion = 1
        var isKeyDue = false
        var look: ByteArray? = null
        var picture: ByteArray? = null
        var pictureVersion = 0
        val joinedAt = mutableMapOf<String, Long>()
        val members = linkedMapOf<String, MemberRow>()
        val requests = linkedMapOf<String, RequestRow>()
    }

    var signal = true
    val rooms = mutableMapOf<String, Room>()
    val stored = mutableListOf<Triple<String, String, StoredMessage>>()

    /** Everything that any phone handed to the server. */
    val sent = mutableListOf<ByteArray>()
    val messages = mutableListOf<ByteArray>()
    val live = mutableListOf<Phone.Line>()
    val attempts = mutableListOf<Long>()
    var failStoreReplies = 0

    /** Like a server on which squad-looks.sql was not run yet. */
    var knowsLooks = true
    var picturesRead = 0

    /** Squads for which the server answers nothing but errors. */
    val broken = mutableSetOf<String>()

    /** Like storage-limits.sql: how many messages other than SOS each person may store. */
    var storeLimit = Int.MAX_VALUE
    private val storedBy = mutableMapOf<String, Int>()

    /** Runs once, just before the next change by an admin, to let another phone be faster. */
    var beforeChange: (suspend () -> Unit)? = null

    private fun check() {
        if (!signal) throw AppError.Offline()
    }

    fun loseSignal() {
        signal = false
        live.toList().forEach { it.queue.close() }
    }

    inner class Phone(val userId: String) : SquadServer, Transport {
        private var online = true

        // Hides the one of the server, so that a single phone can lose its signal.
        private fun check() {
            this@FakeServer.check()
            if (!online) throw AppError.Offline()
        }

        fun goOffline() {
            online = false
            live.filter { it.userId() == userId }.forEach { it.queue.close() }
        }

        fun goOnline() {
            online = true
        }

        private fun room(invite: Invite): Room {
            check()
            return rooms[invite.roomId]?.takeIf {
                it.secret == invite.joinSecretText
            } ?: throw AppError.NotFound()
        }

        private fun roomAs(roomId: String, vararg roles: Role): Room {
            check()
            if (roomId in broken) throw AppError.Server(500)
            val room = rooms[roomId] ?: throw AppError.NotFound()
            val role = room.members[userId]?.role ?: throw AppError.Forbidden.NotAMember()
            if (roles.isNotEmpty() && role !in roles) throw AppError.Forbidden.NotAllowed()
            return room
        }

        override suspend fun create(invite: Invite, card: ByteArray, lockedKey: ByteArray) {
            check()
            sent += listOf(card, lockedKey)
            rooms[invite.roomId] = Room(invite.joinSecretText)
                .also { it.members[userId] = MemberRow(Role.Creator, card, lockedKey) }
        }

        override suspend fun ask(invite: Invite, card: ByteArray) {
            room(invite)
            sent += card
            leave(invite.roomId)
            val requests = rooms[invite.roomId]?.requests ?: return
            requests.values.removeAll { isOld(it) }
            if (requests.size >= 10) throw AppError.RateLimited.TooManyWaiting()
            requests[UUID.randomUUID().toString()] = RequestRow(userId, card, clock())
        }

        private fun isOld(request: RequestRow) = clock() - request.time >= 24 * 60 * 60

        override suspend fun requestState(invite: Invite): RequestState {
            val room = room(invite)
            return when {
                userId in room.members -> RequestState.Accepted
                room.requests.values.any {
                    it.userId == userId && !isOld(it)
                } -> RequestState.Waiting
                else -> RequestState.None
            }
        }

        override suspend fun leave(roomId: String) {
            check()
            val room = rooms[roomId] ?: return
            room.requests.values.removeAll { it.userId == userId }
            val left = room.members.remove(userId) ?: return
            val next = room.members.values.firstOrNull {
                it.role == Role.Admin
            } ?: room.members.values.firstOrNull()
            room.isKeyDue = true
            if (next == null) {
                rooms -= roomId
            } else if (left.role == Role.Creator) {
                next.role = Role.Creator
            }
        }

        override suspend fun state(roomId: String): SquadInfo {
            attempts += clock()
            val room = roomAs(roomId)
            val own = room.members.getValue(userId)
            return SquadInfo(
                userId, room.keyVersion, own.key,
                room.members.map { (id, row) ->
                    SquadMember(id, row.role, row.card)
                },
                if (own.role == Role.Member) {
                    emptyMap()
                } else {
                    room.requests.filterValues {
                        !isOld(it)
                    }.mapValues { it.value.card }
                },
                room.isKeyDue,
                room.look, if (room.picture == null) 0 else room.pictureVersion,
            )
        }

        private suspend fun change(roomId: String, vararg roles: Role): Room {
            beforeChange?.let { action ->
                beforeChange = null
                action()
            }
            return roomAs(roomId, *roles)
        }

        override suspend fun accept(roomId: String, requestId: String, keyVersion: Int, lockedKey: ByteArray) {
            val room = change(roomId, Role.Creator, Role.Admin)
            sent += lockedKey
            val request = room.requests[requestId]?.takeIf {
                !isOld(it)
            } ?: throw AppError.Conflict.AlreadyAnswered()
            if (keyVersion != room.keyVersion) throw AppError.Conflict.SquadChanged()
            if (room.members.size >= 12) throw AppError.Conflict.SquadFull()
            room.members[request.userId] = MemberRow(Role.Member, request.card, lockedKey)
            room.joinedAt[request.userId] = clock()
            room.requests -= requestId
        }

        override suspend fun decline(roomId: String, requestId: String) {
            change(roomId, Role.Creator, Role.Admin).requests.remove(requestId)
                ?: throw AppError.Conflict.AlreadyAnswered()
        }

        override suspend fun remove(
            roomId: String, userId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>,
        ) {
            val room = change(roomId, Role.Creator, Role.Admin)
            sent += lockedKeys.values
            when (room.members[userId]?.role ?: throw AppError.Conflict.AlreadyAnswered()) {
                Role.Creator -> throw AppError.Forbidden.NotAllowed()
                Role.Admin -> roomAs(roomId, Role.Creator)
                Role.Member -> Unit
            }
            if (keyVersion != room.keyVersion || lockedKeys.keys != room.members.keys - userId) {
                throw AppError.Conflict.SquadChanged()
            }
            room.members -= userId
            changeKey(room, lockedKeys)
        }

        private fun changeKey(room: Room, lockedKeys: Map<String, ByteArray>) {
            room.keyVersion++
            room.isKeyDue = false
            for ((id, row) in room.members) row.key = lockedKeys.getValue(id)
        }

        override suspend fun renewKey(roomId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>) {
            val room = change(roomId, Role.Creator, Role.Admin)
            sent += lockedKeys.values
            if (!room.isKeyDue) throw AppError.Conflict.AlreadyAnswered()
            if (keyVersion != room.keyVersion || lockedKeys.keys != room.members.keys) {
                throw AppError.Conflict.SquadChanged()
            }
            changeKey(room, lockedKeys)
        }

        override suspend fun setAdmin(roomId: String, userId: String, isAdmin: Boolean) {
            val row = change(roomId, Role.Creator).members[userId]?.takeIf {
                it.role != Role.Creator
            }
                ?: throw AppError.Conflict.AlreadyAnswered()
            row.role = if (isAdmin) Role.Admin else Role.Member
        }

        override suspend fun setLook(roomId: String, look: ByteArray, picture: ByteArray?) {
            val room = change(roomId, Role.Creator, Role.Admin)
            if (!knowsLooks) throw AppError.Unknown()
            sent += listOfNotNull(look, picture)
            room.look = look
            if (picture == null) return
            room.picture = picture.takeIf { it.isNotEmpty() }
            room.pictureVersion++
        }

        override suspend fun picture(roomId: String): LockedPicture? {
            val room = roomAs(roomId)
            picturesRead++
            return room.picture?.let { LockedPicture(room.pictureVersion, it) }
        }

        override suspend fun connect(roomId: String): Connection {
            roomAs(roomId)
            return Line(roomId).also { live += it }
        }

        inner class Line(private val roomId: String) : Connection {
            private val changed = Channel<Unit>(Channel.CONFLATED)
            val queue = Channel<ByteArray>(Channel.UNLIMITED)
            override val incoming = queue.receiveAsFlow()
            override val changes = changed.receiveAsFlow()

            private fun others() = live.filter { it !== this && it.roomId() == roomId }
            fun roomId() = roomId
            fun userId() = userId

            // Like Supabase, this does not check membership again while a connection stays open.
            override suspend fun send(message: ByteArray) {
                check()
                sent += message
                messages += message
                others().forEach { it.queue.trySend(message) }
            }

            override suspend fun announceChange() {
                check()
                others().forEach { it.changed().trySend(Unit) }
            }

            fun changed() = changed

            override suspend fun store(id: String, message: ByteArray) {
                roomAs(roomId)
                if (stored.none { it.second == id } && message[1] !in 5..7) {
                    val count = storedBy[userId] ?: 0
                    if (count >= storeLimit) throw AppError.RateLimited.TooManyMessages()
                    storedBy[userId] = count + 1
                }
                sent += message
                if (stored.none { it.second == id }) {
                    val time = (START + clock().seconds).toString()
                    stored += Triple(roomId, id, StoredMessage(time, message))
                }
                if (failStoreReplies-- > 0) throw AppError.Offline()
            }

            override suspend fun fetchStored(since: String?, offset: Int): List<StoredMessage> {
                roomAs(roomId)
                val joined = START + (rooms.getValue(roomId).joinedAt[userId] ?: 0).seconds
                return stored.filter { it.first == roomId }.map { it.third }
                    .filter { Instant.parse(it.storedAt) >= joined }
                    .filter { since == null || Instant.parse(it.storedAt) >= Instant.parse(since) }
                    .drop(offset).take(2)
            }

            override suspend fun keepAlive() = check()
            override suspend fun close() {
                live -= this
            }
        }
    }
}
