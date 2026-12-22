package com.trektalk.app.squad

import com.trektalk.app.data.Role
import com.trektalk.shared.domain.crypto.Invite
import java.io.IOException
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Stands in for Supabase, with the rules of join-approval.sql. Signal can be lost at any moment. */
class FakeServer(private val clock: () -> Long) {
    class MemberRow(var role: Role, val card: ByteArray, var key: ByteArray)
    class RequestRow(val userId: String, val card: ByteArray, val time: Long)
    class Room(val secret: String) {
        var keyVersion = 1
        val members = linkedMapOf<String, MemberRow>()
        val requests = linkedMapOf<String, RequestRow>()
    }

    var signal = true
    val rooms = mutableMapOf<String, Room>()
    val stored = mutableListOf<Triple<String, UUID, StoredMessage>>()

    /** Everything that any phone handed to the server. */
    val sent = mutableListOf<ByteArray>()
    val messages = mutableListOf<ByteArray>()
    val live = mutableListOf<Phone.Line>()
    val attempts = mutableListOf<Long>()
    var failStoreReplies = 0

    /** Like storage-limits.sql: how many messages other than SOS each person may store. */
    var storeLimit = Int.MAX_VALUE
    private val storedBy = mutableMapOf<String, Int>()

    /** Runs once, just before the next change by an admin, to let another phone be faster. */
    var beforeChange: (suspend () -> Unit)? = null

    private fun check() { if (!signal) throw IOException("no signal") }

    fun loseSignal() {
        signal = false
        live.toList().forEach { it.queue.close() }
    }

    inner class Phone(val userId: String) : SquadServer, Transport {
        private var online = true

        // Hides the one of the server, so that a single phone can lose its signal.
        private fun check() {
            this@FakeServer.check()
            if (!online) throw IOException("no signal")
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
            return rooms[invite.roomId]?.takeIf { it.secret == invite.joinSecretText } ?: throw SquadGoneException()
        }

        private fun roomAs(roomId: String, vararg roles: Role): Room {
            check()
            val room = rooms[roomId] ?: throw SquadGoneException()
            val role = room.members[userId]?.role ?: throw NotAMemberException()
            if (roles.isNotEmpty() && role !in roles) throw NotAllowedException()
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
            if (requests.size >= 10) throw TooManyWaitingException()
            requests[UUID.randomUUID().toString()] = RequestRow(userId, card, clock())
        }

        private fun isOld(request: RequestRow) = clock() - request.time >= 24 * 60 * 60

        override suspend fun requestState(invite: Invite): RequestState {
            val room = room(invite)
            return when {
                userId in room.members -> RequestState.Accepted
                room.requests.values.any { it.userId == userId && !isOld(it) } -> RequestState.Waiting
                else -> RequestState.None
            }
        }

        override suspend fun leave(roomId: String) {
            check()
            val room = rooms[roomId] ?: return
            room.requests.values.removeAll { it.userId == userId }
            val left = room.members.remove(userId) ?: return
            val next = room.members.values.firstOrNull { it.role == Role.Admin } ?: room.members.values.firstOrNull()
            if (next == null) rooms -= roomId else if (left.role == Role.Creator) next.role = Role.Creator
        }

        override suspend fun state(roomId: String): SquadState {
            attempts += clock()
            val room = roomAs(roomId)
            val own = room.members.getValue(userId)
            return SquadState(
                userId, room.keyVersion, own.key, room.members.map { (id, row) -> SquadMember(id, row.role, row.card) },
                if (own.role == Role.Member) emptyMap() else room.requests.filterValues { !isOld(it) }.mapValues { it.value.card },
            )
        }

        private suspend fun change(roomId: String, vararg roles: Role): Room {
            beforeChange?.let { action -> beforeChange = null; action() }
            return roomAs(roomId, *roles)
        }

        override suspend fun accept(roomId: String, requestId: String, keyVersion: Int, lockedKey: ByteArray) {
            val room = change(roomId, Role.Creator, Role.Admin)
            sent += lockedKey
            val request = room.requests[requestId]?.takeIf { !isOld(it) } ?: throw AlreadyAnsweredException()
            if (keyVersion != room.keyVersion) throw SquadChangedException()
            if (room.members.size >= 12) throw SquadFullException()
            room.members[request.userId] = MemberRow(Role.Member, request.card, lockedKey)
            room.requests -= requestId
        }

        override suspend fun decline(roomId: String, requestId: String) {
            change(roomId, Role.Creator, Role.Admin).requests.remove(requestId) ?: throw AlreadyAnsweredException()
        }

        override suspend fun remove(roomId: String, userId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>) {
            val room = change(roomId, Role.Creator, Role.Admin)
            sent += lockedKeys.values
            when (room.members[userId]?.role ?: throw AlreadyAnsweredException()) {
                Role.Creator -> throw NotAllowedException()
                Role.Admin -> roomAs(roomId, Role.Creator)
                Role.Member -> Unit
            }
            if (keyVersion != room.keyVersion || lockedKeys.keys != room.members.keys - userId) {
                throw SquadChangedException()
            }
            room.members -= userId
            room.keyVersion++
            for ((id, row) in room.members) row.key = lockedKeys.getValue(id)
        }

        override suspend fun setAdmin(roomId: String, userId: String, isAdmin: Boolean) {
            val row = change(roomId, Role.Creator).members[userId]?.takeIf { it.role != Role.Creator }
                ?: throw AlreadyAnsweredException()
            row.role = if (isAdmin) Role.Admin else Role.Member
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

            override suspend fun store(id: UUID, message: ByteArray) {
                roomAs(roomId)
                if (stored.none { it.second == id } && message[1] !in 5..7) {
                    val count = storedBy[userId] ?: 0
                    if (count >= storeLimit) throw TooManyMessagesException()
                    storedBy[userId] = count + 1
                }
                sent += message
                if (stored.none { it.second == id }) {
                    val time = OffsetDateTime.parse("2026-12-22T00:00:00Z").plusSeconds(clock()).toString()
                    stored += Triple(roomId, id, StoredMessage(time, message))
                }
                if (failStoreReplies-- > 0) throw IOException("reply lost")
            }

            override suspend fun fetchStored(since: String?, offset: Int): List<StoredMessage> {
                roomAs(roomId)
                return stored.filter { it.first == roomId }.map { it.third }
                    .filter { since == null || OffsetDateTime.parse(it.storedAt) >= OffsetDateTime.parse(since) }
                    .drop(offset).take(2)
            }

            override suspend fun keepAlive() = check()
            override suspend fun close() { live -= this }
        }
    }
}
