package com.trektalk.shared.data.squad

import com.trektalk.shared.data.push.PushServer
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.Lane
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/** The clock of the server when a test begins. Phones have the same unless a test changes it. */
val START = Instant.fromEpochSeconds(1_800_000_000)

/**
 * Stands in for Supabase, with the rules of join-approval.sql, leaving-and-new-members.sql and chat.sql.
 * Signal can be lost at any moment.
 */
class FakeServer(private val clock: () -> Long) {
    class MemberRow(var role: Role, val card: ByteArray, var key: ByteArray)
    class OldKey(val version: Int, val key: ByteArray, val replacedAt: Long)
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
        val oldKeys = mutableMapOf<String, List<OldKey>>()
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

    /** Like a phone that has just changed its network: what it stores arrives, but nobody hears it live. */
    var losesLive = false

    /** Like a server on which squad-looks.sql was not run yet. */
    var knowsLooks = true
    var picturesRead = 0

    /** Squads for which the server answers nothing but errors. */
    val broken = mutableSetOf<String>()

    /** Like a server on which chat.sql was not run yet, if false. */
    var knowsChat = true

    /** How many messages other than SOS each person may ever store. */
    var storeLimit = Int.MAX_VALUE
    private val storedBy = mutableMapOf<String, Int>()

    private class Counted(val userId: String, val lane: Lane, val time: Long)
    private val counted = mutableListOf<Counted>()

    /** A weak signal: how many bytes get through in a second, up or down. */
    var bytesPerSecond: Int? = null

    /** What each kind of request loaded, in order. */
    val fetched = mutableListOf<Pair<Lane?, Int>>()
    var rowsInPage = 2

    private suspend fun carry(bytes: Int) {
        bytesPerSecond?.let { delay(bytes * 1000L / it) }
    }

    private val keepSeconds get() = (if (knowsChat) 15 else 1) * 24 * 60 * 60L

    /** The hourly clean-up. */
    fun cleanUp() {
        stored.removeAll { Instant.parse(it.third.storedAt) < START + (clock() - keepSeconds).seconds }
    }

    private fun checkAllowance(userId: String, lane: Lane) {
        val group = if (knowsChat || lane == Lane.Urgent) lane else Lane.Voice
        val most = when (group) {
            Lane.Urgent -> 300
            Lane.Written -> 200
            Lane.Voice -> 60
        }
        val count = counted.count { it.userId == userId && it.lane == group && it.time > clock() - 3600 }
        if (count >= most) throw AppError.RateLimited.TooManyMessages()
        counted += Counted(userId, group, clock())
    }

    /** Runs once, just before the next change by an admin, to let another phone be faster. */
    var beforeChange: (suspend () -> Unit)? = null

    private fun check() {
        if (!signal) throw AppError.Offline()
    }

    fun loseSignal() {
        signal = false
        live.toList().forEach { it.queue.close() }
    }

    /** How long the server takes to answer a phone that is not connected. */
    var storedDelayMillis = 0L

    /** Like a server on which the file for notifications was not run yet, if false. */
    var knowsPush = true

    /** The address of each phone and the squads it has muted. */
    val addresses = mutableMapOf<String, Pair<String, List<String>>>()
    var addressesSet = 0
    var testAlarms = 0

    inner class Phone(val userId: String) : SquadServer, Transport, PushServer {
        private var online = true
        override val newUsers = MutableStateFlow(0)

        private fun checkPush() {
            check()
            if (!knowsPush) throw AppError.NotOnServer()
        }

        override suspend fun setPushAddress(address: String, muted: List<String>) {
            checkPush()
            addressesSet++
            addresses[userId] = address to muted
        }

        override suspend fun deletePushAddress() {
            checkPush()
            addresses -= userId
        }

        override suspend fun sendTestAlarm() {
            checkPush()
            if (userId !in addresses) throw AppError.NoAddress()
            if (++testAlarms > 5) throw AppError.RateLimited.TooManyTests()
        }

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
            room.oldKeys -= userId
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
                if (!knowsChat) {
                    null
                } else {
                    room.oldKeys[userId].orEmpty().filter { it.replacedAt > clock() - keepSeconds }
                        .associate { it.version to it.key }
                },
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
            room.oldKeys -= userId
            changeKey(room, lockedKeys)
        }

        private fun changeKey(room: Room, lockedKeys: Map<String, ByteArray>) {
            for ((id, row) in room.members) {
                room.oldKeys[id] = room.oldKeys[id].orEmpty() + OldKey(room.keyVersion, row.key, clock())
            }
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

        override fun stored(roomId: String) = object : StoredMessages {
            override suspend fun fetchStored(after: StoredPlace?, lane: Lane?, limit: Int): List<StoredMessage> {
                delay(storedDelayMillis)
                return Line(roomId).fetchStored(after, lane, limit)
            }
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
                if (losesLive) return
                others().forEach { it.queue.trySend(message) }
            }

            override suspend fun announceChange() {
                check()
                if (losesLive) return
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
                carry(message.size)
                roomAs(roomId)
                if (message.size > if (knowsChat) 150_000 else 75_000) throw AppError.Validation()
                if (stored.none { it.second == id }) checkAllowance(userId, Lane.of(message[1]))
                sent += message
                if (stored.none { it.second == id }) {
                    val time = (START + clock().seconds).toString()
                    stored += Triple(roomId, id, StoredMessage(time, message, id))
                }
                if (failStoreReplies-- > 0) throw AppError.Offline()
            }

            override suspend fun fetchStored(after: StoredPlace?, lane: Lane?, limit: Int): List<StoredMessage> {
                roomAs(roomId)
                if (lane != null && !knowsChat) throw AppError.Unknown("no such column")
                cleanUp()
                val joined = START + (rooms.getValue(roomId).joinedAt[userId] ?: 0).seconds
                val rows = stored.filter { it.first == roomId }.map { it.third }
                    .filter { Instant.parse(it.storedAt) >= joined }
                    .filter { lane == null || Lane.of(checkNotNull(it.message)[1]) == lane }
                    .sortedWith(compareBy({ Instant.parse(it.storedAt) }, { it.id }))
                    .filter { row ->
                        val time = after?.let { Instant.parse(it.storedAt) }
                        val at = Instant.parse(row.storedAt)
                        time == null || at > time || (at == time && after.id?.let { row.id > it } != false)
                    }
                    .take(minOf(limit, rowsInPage))
                carry(rows.sumOf { it.message?.size ?: 0 })
                roomAs(roomId)
                fetched += lane to rows.size
                return rows
            }

            override suspend fun keepAlive() = check()
            override suspend fun close() {
                live -= this
            }
        }
    }
}
