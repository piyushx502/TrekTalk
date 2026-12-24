package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.crypto.createSquadKey
import com.trektalk.shared.domain.crypto.randomInt
import com.trektalk.shared.domain.crypto.storedMessageId
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.Link
import com.trektalk.shared.domain.message.MessageReceiver
import com.trektalk.shared.domain.message.MessageSender
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceiveResult
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.ONLINE_SECONDS
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.voice.MAX_TALK_WAIT_SECONDS
import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.MemberEntity
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.SquadCard
import com.trektalk.shared.storage.StoredAcceptedMessages
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val REPORT_SECONDS = 30L

/** While the Squad tab is open. Otherwise the phone looks for changes as often as it reports. */
const val WATCHING_SECONDS = 5L

/** For squads that are neither on the trek nor on screen, to save the free limit. An SOS still arrives at once. */
const val QUIET_SECONDS = 5 * 60L

/** How often a phone reports to a squad, and how often it asks the server about it. Both in seconds. */
data class Pace(val report: Long = REPORT_SECONDS, val check: Long = REPORT_SECONDS)

/**
 * After a new squad key arrives, live messages with an older one are still accepted for this long, because other
 * members may not have the new key yet: in a quiet squad they look only every few minutes. After that, a removed
 * person cannot send anything that is believed.
 */
private const val OLD_KEY_SECONDS = QUIET_SECONDS + 60L

/** Enough to read everything the server still keeps for phones that were offline. */
private const val KEPT_KEYS = 10

/** Keeps one squad connected while [run] is running. Use one object for as long as the phone is in the squad. */
class SquadSession(
    private var squad: Squad,
    private val server: SquadServer,
    private val transport: Transport,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val io: CoroutineContext,
    private val batteryPercent: () -> Int?,
    private val listener: SquadListener,
    private val now: () -> Long,
    private val pace: () -> Pace,
) {
    /** What was made from one version of the squad key. */
    private inner class Keyed(val version: Int, val squadKey: ByteArray) {
        val crypto = MessageCrypto(squadKey)
        val sender = MessageSender(crypto, squad.senderId, session = randomInt())
        val receiver = MessageReceiver(crypto, squad.senderId, accepted)
    }

    private class Heard(val presence: Content.Presence, val time: Long)

    private val roomId = squad.roomId
    private val lock = InviteLock(squad.invite)
    private val accepted = StoredAcceptedMessages(database)
    private val refreshLock = Mutex()

    /** Something was added to the outbox. An SOS has its own way out, so it never waits for a long voice message. */
    private val waiting = Channel<Unit>(Channel.CONFLATED)
    private val urgentWaiting = Channel<Unit>(Channel.CONFLATED)

    /** Newest first. Empty until the phone has received the squad key. */
    @Volatile
    private var keys = squad.squadKeys.entries.sortedByDescending {
        it.key
    }.map { Keyed(it.key, it.value) }

    @Volatile
    private var oldKeysUntil = 0L

    @Volatile
    private var lastRefresh = 0L

    @Volatile
    private var connection: Connection? = null

    /** This phone made a new squad key before it was connected, so the others were not told yet. */
    @Volatile
    private var hasNewsForOthers = false

    /** Reports from people who joined so recently that this phone does not know them yet. */
    private val heardFromUnknown = MutableStateFlow(emptyMap<Long, Heard>())

    private val mutableState = MutableStateFlow(LinkState.Connecting)
    private val mutableRole = MutableStateFlow(Role.Member)
    private val mutableRequests = MutableStateFlow(emptyList<JoinRequest>())
    val state: StateFlow<LinkState> = mutableState.asStateFlow()
    val role: StateFlow<Role> = mutableRole.asStateFlow()
    val requests: StateFlow<List<JoinRequest>> = mutableRequests.asStateFlow()

    /** Connects, and reconnects with growing pauses. Ends only when cancelled or when the phone is not in a squad. */
    suspend fun run() {
        mutableState.value = LinkState.Connecting
        var pause = 1L
        while (true) {
            try {
                refresh()
                val connection = transport.connect(roomId)
                this.connection = connection
                try {
                    pause = 1
                    stayConnected(connection)
                } finally {
                    this.connection = null
                    withContext(NonCancellable) { connection.close() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: AppError.NotFound) {
                mutableState.value = LinkState.SquadGone
                return
            } catch (_: AppError.Forbidden.NotAMember) {
                mutableState.value = LinkState.Removed
                return
            } catch (_: Exception) {
                // No signal, or a server problem. Try again after the pause.
            }
            mutableState.value = LinkState.NoConnection
            delay(pause * 1000)
            pause = (pause * 2).coerceAtMost(16)
        }
    }

    /** Returns when the connection is lost. */
    private suspend fun stayConnected(connection: Connection) = coroutineScope {
        val reporting = launch {
            if (hasNewsForOthers) {
                connection.announceChange()
                hasNewsForOthers = false
            }
            fetchMissed(connection)
            withContext(io) { accepted.forgetOld(now()) }
            mutableState.value = LinkState.Connected
            var lastReport: Long? = null
            while (true) {
                val time = now()
                if (lastReport == null || time - lastReport !in 0 until pace().report) {
                    sendPresence(connection)
                    lastReport = time
                }
                delay(REPORT_SECONDS * 1000)
                connection.keepAlive()
            }
        }
        val sending = launch {
            while (true) {
                sendWaiting(connection, urgent = false)
                waiting.receive()
            }
        }
        val sendingUrgent = launch {
            while (true) {
                sendWaiting(connection, urgent = true)
                urgentWaiting.receive()
            }
        }
        val checking = launch {
            fun nextCheck() = lastRefresh +
                pace().check.coerceAtLeast(if (role.value.isInCharge) WATCHING_SECONDS else REPORT_SECONDS)
            while (true) {
                // Short waits, to notice when the Squad tab is opened.
                delay((nextCheck() - now()).coerceIn(1, WATCHING_SECONDS) * 1000)
                // Also true if the phone's clock was set back.
                if (now() !in lastRefresh until nextCheck()) refresh()
            }
        }
        val listening = launch { connection.changes.collect { refresh() } }
        connection.incoming.collect { message -> receiveLive(connection, message) }
        listOf(reporting, sending, sendingUrgent, checking, listening).forEach { it.cancel() }
    }

    /** Asks the server who is in the squad, who wants to join, and for the newest squad key. */
    private suspend fun refresh() = refreshLock.withLock {
        val state = server.state(roomId)
        update(state)
        if (state.isKeyDue && mutableRole.value.isInCharge && renewKey(state)) {
            update(server.state(roomId))
            connection?.announceChange() ?: run { hasNewsForOthers = true }
        }
    }

    /** Returns false if another phone was faster, or if it cannot be done now. It is tried again with each refresh. */
    private suspend fun renewKey(state: SquadInfo): Boolean {
        val lockedKeys = lockNewKey(state.keyVersion + 1, state.members) ?: return false
        return try {
            server.renewKey(roomId, state.keyVersion, lockedKeys)
            true
        } catch (_: AppError.Conflict) {
            false
        } catch (_: AppError.Forbidden.NotAllowed) {
            false
        }
    }

    /** A new squad key, locked for each of the [members]. Null if one of their cards cannot be opened or is invalid. */
    private fun lockNewKey(version: Int, members: List<SquadMember>): Map<String, ByteArray>? {
        val key = createSquadKey()
        return members.associate { member ->
            val card = lock.openCard(member.card) ?: return null
            val sealed = try {
                lock.sealSquadKey(key, version, card.publicKey)
            } catch (_: IllegalArgumentException) {
                return null
            }
            member.userId to sealed
        }
    }

    private suspend fun update(state: SquadInfo) {
        lastRefresh = now()
        if (state.keyVersion > (keys.firstOrNull()?.version ?: 0)) {
            val key = lock.openSquadKey(state.lockedKey, state.keyVersion, squad.phoneKeys)
                ?: throw AppError.Unknown("Could not open the squad key")
            withContext(io) { useKey(state.keyVersion, key) }
        }
        withContext(io) { saveMembers(state) }
        updateLook(state)
        mutableRole.value = state.members.find { it.userId == state.ownUserId }?.role ?: Role.Member
        val opened = state.requests.map { (id, card) -> id to lock.openCard(card) }
        withContext(io) { notice(opened.filter { it.second != null }.map { it.first }.toSet()) }
        mutableRequests.value = opened.mapNotNull { (id, card) ->
            card?.let { JoinRequest(id, it) }
        }
        // Nobody can tell who sent an unreadable request, and it would use up one of the waiting places.
        for ((id, card) in opened) if (card == null) declineUnreadable(id)
    }

    /** Only a new request moves the squad up in the list, not one that was there before the app was closed. */
    private fun notice(requests: Set<String>) {
        val seen = store.seenRequests(roomId)
        if (requests == seen) return
        if ((requests - seen).isNotEmpty()) happened(now())
        store.setSeenRequests(roomId, requests)
    }

    private fun happened(time: Long) {
        val cards = database.squadCardDao()
        cards.add(SquadCard(roomId, time))
        cards.happened(roomId, time)
    }

    private suspend fun updateLook(state: SquadInfo) {
        val cards = database.squadCardDao()
        val card = withContext(io) {
            cards.add(SquadCard(roomId, now()))
            state.look?.let(lock::openLook)?.let { cards.setLook(roomId, it.name, it.color) }
            cards.find(roomId)
        }
        if (card == null || card.pictureVersion == state.pictureVersion) return
        val locked = try {
            if (state.pictureVersion == 0) null else server.picture(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return // The squad works without its picture. The next check tries again.
        }
        withContext(io) { cards.setPicture(roomId, locked?.version ?: 0, locked?.let { lock.openPicture(it.picture) }) }
    }

    private suspend fun declineUnreadable(requestId: String) {
        try {
            server.decline(roomId, requestId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: AppError.Conflict.AlreadyAnswered) {
            // Another phone was faster.
        } catch (_: AppError.Forbidden.NotAllowed) {
            // This phone is no longer an admin.
        } catch (_: AppError.Offline) {
            // Transient failure; keep the live connection and retry on the next refresh.
        } catch (_: AppError.Server) {
            // Transient failure; keep the live connection and retry on the next refresh.
        } catch (_: AppError.RateLimited) {
            // Transient failure; keep the live connection and retry on the next refresh.
        } catch (_: AppError.Unknown) {
            // Do not tear down a healthy connection for one unreadable request.
        }
    }

    private fun useKey(version: Int, key: ByteArray) {
        val new = Keyed(version, key)
        for (waiting in database.messageDao().outbox(roomId)) {
            keys.firstNotNullOfOrNull { new.crypto.relock(waiting.message, it.crypto) }
                ?.let { database.messageDao().replaceInOutbox(waiting.id, it) }
        }
        oldKeysUntil = now() + OLD_KEY_SECONDS
        keys = (listOf(new) + keys).take(KEPT_KEYS)
        squad = Squad(
            squad.invite, squad.phoneKeys, squad.senderId,
            keys.associate {
                it.version to it.squadKey
            },
        )
        store.save(squad)
    }

    private fun saveMembers(state: SquadInfo) {
        val consumed = mutableSetOf<Long>()
        database.inTransaction {
            val members = database.memberDao()
            val known = members.all(roomId).associateBy { it.userId }
            val others = state.members.filter { it.userId != state.ownUserId }.mapNotNull { member ->
                known[member.userId]?.copy(role = member.role) ?: newMember(member, consumed)
            }
            members.save(others)
            members.deleteOthers(roomId, others.map { it.userId })
        }
        if (consumed.isNotEmpty()) heardFromUnknown.update { it - consumed }
    }

    /** Null if the card cannot be opened. */
    private fun newMember(member: SquadMember, consumed: MutableSet<Long>): MemberEntity? {
        val card = lock.openCard(member.card) ?: return null
        val heard = heardFromUnknown.value[card.senderId]?.also { consumed += card.senderId }
        return MemberEntity(
            roomId,
            member.userId,
            card.senderId,
            heard?.presence?.name ?: card.name,
            member.role,
            heard?.presence?.batteryPercent,
            heard?.time,
        )
    }

    private suspend fun fetchMissed(connection: Connection) {
        // The overlap covers messages that were being stored during the last sync. Copies are ignored.
        // If the time cannot be read, everything is fetched again.
        val since = store.syncedUntil(roomId)?.let(Instant::parseOrNull)?.minus(1.minutes)?.toString()
        var offset = 0
        while (true) {
            val page = connection.fetchStored(since, offset)
            if (page.isEmpty()) return
            // Only members can store messages, so older keys are fine here.
            withContext(io) {
                for (stored in page) stored.message?.let { open(it, keys, live = false) }
            }
            withContext(io) { store.setSyncedUntil(roomId, page.last().storedAt) }
            offset += page.size
        }
    }

    private suspend fun sendWaiting(connection: Connection, urgent: Boolean) {
        val messages = database.messageDao()
        if (!urgent) {
            withContext(io) {
                // Old talk confuses people.
                val dropped = messages.dropFromOutbox(MessageType.VoiceClip.code, now() - MAX_TALK_WAIT_SECONDS)
                if (dropped > 0 && messages.countInOutbox(MessageType.VoiceClip.code, roomId) == 0) {
                    listener.notSent(MessageType.VoiceClip)
                }
            }
        }
        while (true) {
            val waiting = withContext(io) { messages.nextInOutbox(roomId, urgent) } ?: return
            val type = MessageType.of(waiting.type)
            try {
                // The ID follows from the content, so sending again after a lost reply cannot store it twice.
                connection.store(storedMessageId(waiting.message), waiting.message)
                connection.send(waiting.message)
            } catch (_: AppError.Validation) {
                withContext(io) {
                    messages.removeFromOutbox(waiting.id)
                    type?.let(listener::notSent)
                }
                continue
            } catch (_: AppError.RateLimited.TooManyMessages) {
                // Keep the connection, because positions, live voice and SOS still work.
                delay(if (urgent) 10_000 else 60_000)
                continue
            }
            withContext(io) {
                messages.removeFromOutbox(waiting.id)
                listener.sent(waiting)
            }
        }
    }

    /** Reaches the phones that are connected now. Returns false if this phone is not. */
    suspend fun sendLive(content: Content): Boolean {
        val connection = connection ?: return false
        val key = keys.firstOrNull() ?: return false
        return try {
            connection.send(key.sender.seal(content, now()))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Keeps the message until it is stored on the server. Returns its ID, or null if this phone has no squad key yet.
     */
    suspend fun queue(content: Content, capturedAt: Long): Long? = refreshLock.withLock {
        // The lock keeps a new squad key from arriving between locking the message and saving it.
        val key = keys.firstOrNull() ?: return null
        val id = withContext(io) {
            val message = key.sender.seal(content, capturedAt)
            database.messageDao().addToOutbox(
                OutboxMessage(squadId = roomId, type = content.type.code, createdAt = capturedAt, message = message),
            )
        }
        (if (content.type in URGENT) urgentWaiting else waiting).trySend(Unit)
        id
    }

    private suspend fun sendPresence(connection: Connection) {
        val key = keys.firstOrNull() ?: return
        val presence = Content.Presence(store.name, batteryPercent(), setOf(Link.Internet))
        connection.send(key.sender.seal(presence, now()))
    }

    private class Received(val result: ReceiveResult, val cameOnline: Boolean, val isUnknown: Boolean)

    private suspend fun receiveLive(connection: Connection, message: ByteArray) {
        val received = withContext(io) {
            open(message, if (now() < oldKeysUntil) keys else keys.take(1), live = true)
        }
        // Somebody joined, or uses a key this phone does not have yet.
        val isBehind = received.result == ReceiveResult.NotGenuine && now() - lastRefresh >= WATCHING_SECONDS
        if (received.isUnknown || isBehind) {
            try {
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppError.NotFound) {
                throw e
            } catch (e: AppError.Forbidden.NotAMember) {
                throw e
            } catch (_: AppError) {
                // Periodic checking retries; do not drop a live connection on a transient refresh error.
            }
        }
        // Someone who just came online should hear from this phone right away.
        if (received.cameOnline) sendPresence(connection)
    }

    private fun open(message: ByteArray, keys: List<Keyed>, live: Boolean): Received {
        var cameOnline = false
        var isUnknown = false
        var result = ReceiveResult.NotGenuine
        for (key in keys) {
            result = key.receiver.receive(message, now()) { received ->
                val lastSeen = handle(received, live)
                isUnknown = lastSeen == UNKNOWN_SENDER
                // Quiet squads report rarely. Answering each of those reports would cost more than it saves.
                cameOnline = lastSeen != null && now() - lastSeen > ONLINE_SECONDS
            }
            if (result != ReceiveResult.NotGenuine) break
        }
        return Received(result, cameOnline, isUnknown)
    }

    /** Returns when the sender was last heard from before this, or null if the message is not a report. */
    private fun handle(message: ReceivedMessage, live: Boolean): Long? {
        val presence = message.content as? Content.Presence
        if (presence == null) {
            listener.received(roomId, message, live)
            if (message.content is Content.VoiceClip) happened(message.time)
            return null
        }
        val senderId = message.id.senderId
        val senders = database.memberDao().all(roomId).filter { it.senderId == senderId }
        if (senders.isEmpty()) {
            heardFromUnknown.update { current ->
                val next = current + (senderId to Heard(presence, now()))
                if (next.size <= MAX_UNKNOWN_HEARD) {
                    next
                } else {
                    next.entries.drop(next.size - MAX_UNKNOWN_HEARD).associate { it.key to it.value }
                }
            }
            return UNKNOWN_SENDER
        }
        database.memberDao().save(
            senders.map {
                it.copy(name = presence.name, batteryPercent = presence.batteryPercent, lastSeen = now())
            },
        )
        return senders.first().lastSeen ?: 0
    }

    suspend fun accept(request: JoinRequest) = change {
        val key = keys.firstOrNull() ?: throw AppError.Conflict.SquadChanged()
        val lockedKey = lock.sealSquadKey(key.squadKey, key.version, request.card.publicKey)
        server.accept(roomId, request.id, key.version, lockedKey)
    }

    suspend fun decline(request: JoinRequest) = change { server.decline(roomId, request.id) }

    suspend fun setAdmin(userId: String, isAdmin: Boolean) = change {
        server.setAdmin(roomId, userId, isAdmin)
    }

    suspend fun setLook(name: String, color: Int, picture: PictureChange) = change {
        val locked = when (picture) {
            PictureChange.Keep -> null
            PictureChange.Remove -> ByteArray(0)
            is PictureChange.New -> lock.sealPicture(picture.bytes)
        }
        server.setLook(roomId, lock.sealLook(name, color), locked)
    }

    /** Everyone else gets a new squad key, so the removed person cannot read what is sent from now on. */
    suspend fun remove(userId: String) = change {
        val state = server.state(roomId)
        val lockedKeys = lockNewKey(state.keyVersion + 1, state.members.filter { it.userId != userId })
            ?: throw AppError.Unknown("Could not open a card")
        server.remove(roomId, userId, state.keyVersion, lockedKeys)
    }

    private suspend fun change(action: suspend () -> Unit) {
        repeat(3) { attempt ->
            try {
                action()
                updateEveryone()
                return
            } catch (e: AppError.Conflict.SquadChanged) {
                if (attempt == 2) throw e
                refresh()
            } catch (e: AppError.Conflict.AlreadyAnswered) {
                updateEveryone()
                throw e
            }
        }
    }

    /** The change itself is already made. If this fails, every phone still finds out within 30 seconds. */
    private suspend fun updateEveryone() {
        try {
            refresh()
            connection?.announceChange()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // They ask the server by themselves.
        }
    }

    private companion object {
        const val UNKNOWN_SENDER = -1L
        const val MAX_UNKNOWN_HEARD = 64
        val URGENT = setOf(MessageType.Sos, MessageType.SosAck, MessageType.SosClear)
    }
}
