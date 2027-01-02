package com.trektalk.shared.data.squad

import com.trektalk.shared.data.push.PushServer
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.message.MessageType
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
 * Stands in for Supabase, with the rules of join-approval.sql, leaving-and-new-members.sql, chat.sql and photos.sql.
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
        val portraits = mutableMapOf<String, LockedPortrait>()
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

    /** So many requests to join are stored, but the phone never hears of it. */
    var failAskReplies = 0

    /** How many of the next questions about a squad get no useful answer. Everything else goes on. */
    var failStates = 0

    /** One kind of message that the server cannot give in one squad. */
    var brokenLane: Pair<String, Lane>? = null
    var brokenBy: () -> AppError = { AppError.Server(500) }

    /** Type and size of everything that was uploaded, also if the server then refused it. */
    val offered = mutableListOf<Pair<Byte, Int>>()

    /** How long the server needs to look for SOS messages, and how often each phone is waiting for that now. */
    var urgentDelayMillis = 0L
    private val readingUrgent = mutableMapOf<String, Int>()

    /** How many photos are on their way from and to each phone now. */
    private val movingPhotos = mutableMapOf<String, Int>()

    fun isReadingUrgent(phone: Phone) = (readingUrgent[phone.userId] ?: 0) > 0
    fun movesPhoto(phone: Phone) = (movingPhotos[phone.userId] ?: 0) > 0

    private suspend fun MutableMap<String, Int>.during(userId: String, action: suspend () -> Unit) {
        this[userId] = (this[userId] ?: 0) + 1
        try {
            action()
        } finally {
            this[userId] = getValue(userId) - 1
        }
    }

    /** Like a phone that has just changed its network: what it stores arrives, but nobody hears it live. */
    var losesLive = false

    /** Like a server on which squad-looks.sql was not run yet. */
    var knowsLooks = true
    var picturesRead = 0
    var knowsPortraits = true
    private var portraitVersion = 0L

    /** How long a picture is on its way. */
    var pictureDelayMillis = 0L

    /** Squads for which the server answers nothing but errors. */
    val broken = mutableSetOf<String>()

    /** Like a server on which chat.sql was not run yet, if false. */
    var knowsChat = true

    /** Like a server on which photos.sql was not run yet, if false. */
    var knowsPhotos = true

    /** The group in which each message was counted when it was stored, by its ID. */
    private val lanes = mutableMapOf<String, Lane>()

    /** The photos that were loaded one by one, in order, and those that the server cannot give at the moment. */
    val photosRead = mutableListOf<String>()
    val brokenPhotos = mutableSetOf<String>()

    /** How many messages other than SOS each person may ever store. */
    var storeLimit = Int.MAX_VALUE
    private val storedBy = mutableMapOf<String, Int>()

    private class Counted(val userId: String, val roomId: String, val lane: Lane, val time: Long, val bytes: Long)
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

    /** Only what was stored after photos.sql was run is a photo or a written note. */
    private fun groupOf(type: Byte): Lane {
        val lane = Lane.of(type, knowsPhotos)
        return when (lane) {
            Lane.Urgent -> lane
            Lane.Photo -> if (knowsChat && knowsPhotos) lane else Lane.Voice
            else -> if (knowsChat) lane else Lane.Voice
        }
    }

    private fun checkAllowance(userId: String, roomId: String, group: Lane, size: Int) {
        val most = when (group) {
            Lane.Urgent -> 300
            Lane.Written -> 200
            Lane.Voice -> 60
            Lane.Photo -> 40
        }
        val count = counted.count { it.userId == userId && it.lane == group && it.time > clock() - 3600 }
        if (count >= most) throw AppError.RateLimited.TooManyMessages()
        val bytes = (size + 2) / 3 * 4L * 21 / 20 + 400
        if (group == Lane.Photo) {
            val kept = counted.filter { it.lane == group && it.time > clock() - keepSeconds }
            val own = kept.filter { it.userId == userId }.sumOf { it.bytes }
            val squad = kept.filter { it.roomId == roomId }.sumOf { it.bytes }
            if (own + bytes > 12_000_000 || squad + bytes > 30_000_000) throw AppError.RateLimited.TooManyMessages()
        }
        counted += Counted(userId, roomId, group, clock(), bytes)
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

    /** How long the server needs to save one. */
    var addressDelayMillis = 0L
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
            delay(addressDelayMillis)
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
            if (failAskReplies > 0) {
                failAskReplies--
                throw AppError.Offline()
            }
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
            room.portraits -= userId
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
            if (failStates > 0) {
                failStates--
                throw AppError.Server(500)
            }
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
                knowsPhotos,
                if (knowsPortraits) room.portraits.mapValues { it.value.version } else null,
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
            room.portraits -= userId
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

        override suspend fun setMyPicture(roomId: String, picture: ByteArray): Long {
            val room = roomAs(roomId)
            sent += picture
            if (picture.isEmpty()) {
                room.portraits -= userId
                return 0
            }
            room.portraits[userId] = LockedPortrait(++portraitVersion, picture)
            return portraitVersion
        }

        override suspend fun memberPicture(roomId: String, userId: String): LockedPortrait? {
            delay(pictureDelayMillis)
            picturesRead++
            return roomAs(roomId).portraits[userId]
        }

        override suspend fun picture(roomId: String): LockedPicture? {
            delay(pictureDelayMillis)
            val room = roomAs(roomId)
            picturesRead++
            return room.picture?.let { LockedPicture(room.pictureVersion, it) }
        }

        override suspend fun connect(roomId: String): Connection {
            roomAs(roomId)
            return Line(roomId).also { live += it }
        }

        override fun stored(roomId: String) = object : StoredMessages {
            override suspend fun fetchStored(
                after: StoredPlace?, lane: Lane?, limit: Int, skipsPhotos: Boolean,
            ): List<StoredMessage> {
                delay(storedDelayMillis)
                return Line(roomId).fetchStored(after, lane, limit, skipsPhotos)
            }

            override suspend fun fetchOne(id: String): StoredMessage? {
                delay(storedDelayMillis)
                return Line(roomId).fetchOne(id)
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
                offered += message[1] to message.size
                if (stored.none { it.second == id } && message[1] !in 5..7) {
                    val count = storedBy[userId] ?: 0
                    if (count >= storeLimit) throw AppError.RateLimited.TooManyMessages()
                    storedBy[userId] = count + 1
                }
                if (message[1] == MessageType.ChatPhotoData.code) {
                    movingPhotos.during(userId) { carry(message.size) }
                } else {
                    carry(message.size)
                }
                roomAs(roomId)
                if (message.size > if (knowsChat) 150_000 else 75_000) throw AppError.Validation()
                if (stored.none { it.second == id }) {
                    val group = groupOf(message[1])
                    checkAllowance(userId, roomId, group, message.size)
                    lanes[id] = group
                }
                sent += message
                if (stored.none { it.second == id }) {
                    val time = (START + clock().seconds).toString()
                    stored += Triple(roomId, id, StoredMessage(time, message, id))
                }
                if (failStoreReplies-- > 0) throw AppError.Offline()
            }

            /** Like Supabase, this shows nothing to somebody who is not a member, instead of refusing. */
            override suspend fun fetchOne(id: String): StoredMessage? {
                check()
                if (id in brokenPhotos) throw AppError.Server(500)
                cleanUp()
                val joined = START + (rooms[roomId]?.joinedAt?.get(userId) ?: 0).seconds
                val row = stored.find { it.first == roomId && it.second == id }?.third
                    ?.takeIf { rooms[roomId]?.members?.containsKey(userId) == true }
                    ?.takeIf { Instant.parse(it.storedAt) >= joined }
                movingPhotos.during(userId) { carry(row?.message?.size ?: 0) }
                check()
                if (row != null) photosRead += id
                return row
            }

            override suspend fun fetchStored(
                after: StoredPlace?, lane: Lane?, limit: Int, skipsPhotos: Boolean,
            ): List<StoredMessage> {
                roomAs(roomId)
                if (brokenLane == roomId to lane) {
                    delay(urgentDelayMillis)
                    throw brokenBy()
                }
                if (lane != null && !knowsChat) throw AppError.Unknown("no such column")
                if (skipsPhotos && !knowsPhotos) throw AppError.Unknown("no such column")
                require(lane != Lane.Photo) { "Photos are never read together" }
                if (lane == Lane.Urgent) readingUrgent.during(userId) { delay(urgentDelayMillis) }
                cleanUp()
                val joined = START + (rooms.getValue(roomId).joinedAt[userId] ?: 0).seconds
                val rows = stored.filter { it.first == roomId }.map { it.third }
                    .filter { Instant.parse(it.storedAt) >= joined }
                    .filter { row ->
                        val group = lanes[row.id] ?: groupOf(checkNotNull(row.message)[1])
                        when (lane) {
                            null -> true
                            Lane.Voice -> group == Lane.Voice || (group == Lane.Photo && !skipsPhotos)
                            else -> group == lane
                        }
                    }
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
