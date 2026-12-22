package com.trektalk.app.squad

import com.trektalk.app.data.Member
import com.trektalk.app.data.OutboxMessage
import com.trektalk.app.data.Role
import com.trektalk.app.data.StoredAcceptedMessages
import com.trektalk.app.data.TrekDatabase
import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.crypto.createSquadKey
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.Link
import com.trektalk.shared.domain.message.MessageReceiver
import com.trektalk.shared.domain.message.MessageSender
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceiveResult
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.voice.MAX_TALK_WAIT_SECONDS
import java.io.IOException
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

const val REPORT_SECONDS = 30L

/** Three missed reports. */
const val ONLINE_SECONDS = 90L

/** While the Squad tab is open. Otherwise the phone looks for changes as often as it reports. */
const val WATCHING_SECONDS = 5L

/**
 * After a new squad key arrives, live messages with an older one are still accepted for this long, because other
 * members may not have the new key yet. After that, a removed person cannot send anything that is believed.
 */
private const val OLD_KEY_SECONDS = 2 * 60L

/** Enough to read everything the server still keeps for phones that were offline. */
private const val KEPT_KEYS = 10

/** The features that use the squad: voice, map and SOS. */
interface SquadListener {
    /** Called once for each message, inside the database transaction that remembers it. Must not block for long. */
    fun received(roomId: String, message: ReceivedMessage, live: Boolean)

    /** A message from the outbox is stored on the server. */
    fun sent(message: OutboxMessage)

    /** The server will never take this message. */
    fun notSent(type: MessageType)
}

class SquadListeners(private vararg val all: SquadListener) : SquadListener {
    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) =
        all.forEach { it.received(roomId, message, live) }

    override fun sent(message: OutboxMessage) = all.forEach { it.sent(message) }
    override fun notSent(type: MessageType) = all.forEach { it.notSent(type) }
}

enum class LinkState { Connecting, Connected, NoConnection, SquadGone, Removed }

/** Someone who asks to join. The person must be able to name the same [checkNumber]. */
class JoinRequest(val id: String, val card: MemberCard) {
    val name: String get() = card.name
    val checkNumber: String get() = card.checkNumber
}

/** Keeps one squad connected while [run] is running. Use one object for as long as the phone is in the squad. */
class SquadSession(
    private var squad: Squad,
    private val server: SquadServer,
    private val transport: Transport,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val io: CoroutineContext,
    private val batteryPercent: () -> Int?,
    private val watching: StateFlow<Boolean>,
    private val listener: SquadListener,
    private val now: () -> Long,
) {
    /** What was made from one version of the squad key. */
    private inner class Keyed(val version: Int, val squadKey: ByteArray) {
        val crypto = MessageCrypto(squadKey)
        val sender = MessageSender(crypto, squad.senderId, session = SecureRandom().nextInt())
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
    private var keys = squad.squadKeys.entries.sortedByDescending { it.key }.map { Keyed(it.key, it.value) }

    @Volatile
    private var oldKeysUntil = 0L
    private var lastRefresh = 0L
    private var connection: Connection? = null

    /** Reports from people who joined so recently that this phone does not know them yet. */
    private val heardFromUnknown = ConcurrentHashMap<Long, Heard>()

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
            } catch (_: SquadGoneException) {
                mutableState.value = LinkState.SquadGone
                return
            } catch (_: NotAMemberException) {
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
            fetchMissed(connection)
            withContext(io) { accepted.forgetOld(now()) }
            mutableState.value = LinkState.Connected
            while (true) {
                sendPresence(connection)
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
                if (watching.value && role.value.isInCharge) WATCHING_SECONDS else REPORT_SECONDS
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
        lastRefresh = now()
        if (state.keyVersion > (keys.firstOrNull()?.version ?: 0)) {
            val key = lock.openSquadKey(state.lockedKey, state.keyVersion, squad.phoneKeys)
                ?: throw IOException("Could not open the squad key")
            withContext(io) { useKey(state.keyVersion, key) }
        }
        withContext(io) { saveMembers(state) }
        mutableRole.value = state.members.find { it.userId == state.ownUserId }?.role ?: Role.Member
        val opened = state.requests.map { (id, card) -> id to lock.openCard(card) }
        mutableRequests.value = opened.mapNotNull { (id, card) -> card?.let { JoinRequest(id, it) } }
        // Nobody can tell who sent an unreadable request, and it would use up one of the waiting places.
        for ((id, card) in opened) if (card == null) declineUnreadable(id)
    }

    private suspend fun declineUnreadable(requestId: String) {
        try {
            server.decline(roomId, requestId)
        } catch (_: AlreadyAnsweredException) {
            // Another phone was faster.
        } catch (_: NotAllowedException) {
            // This phone is no longer an admin.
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
        squad = Squad(squad.invite, squad.phoneKeys, squad.senderId, keys.associate { it.version to it.squadKey })
        store.save(squad)
    }

    private fun saveMembers(state: SquadState) = database.runInTransaction {
        val members = database.memberDao()
        val known = members.all(roomId).associateBy { it.userId }
        val others = state.members.filter { it.userId != state.ownUserId }.mapNotNull { member ->
            known[member.userId]?.copy(role = member.role) ?: lock.openCard(member.card)?.let { card ->
                val heard = heardFromUnknown.remove(card.senderId)
                Member(
                    roomId, member.userId, card.senderId, heard?.presence?.name ?: card.name, member.role,
                    heard?.presence?.batteryPercent, heard?.time,
                )
            }
        }
        members.save(others)
        members.deleteOthers(roomId, others.map { it.userId })
        heardFromUnknown.clear()
    }

    private suspend fun fetchMissed(connection: Connection) {
        // The overlap covers messages that were being stored during the last sync. Copies are ignored.
        val since = store.syncedUntil?.let { OffsetDateTime.parse(it).minusMinutes(1).toString() }
        var offset = 0
        while (true) {
            val page = connection.fetchStored(since, offset)
            if (page.isEmpty()) return
            // Only members can store messages, so older keys are fine here.
            withContext(io) { for (stored in page) stored.message?.let { open(it, keys, live = false) } }
            store.syncedUntil = page.last().storedAt
            offset += page.size
        }
    }

    private suspend fun sendWaiting(connection: Connection, urgent: Boolean) {
        val messages = database.messageDao()
        withContext(io) {
            // Old talk confuses people.
            val dropped = messages.dropFromOutbox(MessageType.VoiceClip.code, now() - MAX_TALK_WAIT_SECONDS)
            if (dropped > 0) listener.notSent(MessageType.VoiceClip)
        }
        while (true) {
            val waiting = withContext(io) { messages.nextInOutbox(roomId, urgent) } ?: return
            val type = MessageType.of(waiting.type)
            try {
                // The ID follows from the content, so sending again after a lost reply cannot store it twice.
                connection.store(UUID.nameUUIDFromBytes(waiting.message), waiting.message)
                connection.send(waiting.message)
            } catch (_: MessageRefusedException) {
                withContext(io) {
                    messages.removeFromOutbox(waiting.id)
                    type?.let(listener::notSent)
                }
                continue
            } catch (_: TooManyMessagesException) {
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

    /** Keeps the message until it is stored on the server. Returns its ID, or null if this phone has no squad key yet. */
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
        val presence = Content.Presence(store.name, batteryPercent(), setOf(Link.Internet))
        connection.send(keys.first().sender.seal(presence, now()))
    }

    private class Received(val result: ReceiveResult, val cameOnline: Boolean, val isUnknown: Boolean)

    private suspend fun receiveLive(connection: Connection, message: ByteArray) {
        val received = withContext(io) { open(message, if (now() < oldKeysUntil) keys else keys.take(1), live = true) }
        // Somebody joined, or uses a key this phone does not have yet.
        val isBehind = received.result == ReceiveResult.NotGenuine && now() - lastRefresh >= WATCHING_SECONDS
        if (received.isUnknown || isBehind) refresh()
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
            return null
        }
        val senderId = message.id.senderId
        val senders = database.memberDao().all(roomId).filter { it.senderId == senderId }
        if (senders.isEmpty()) {
            heardFromUnknown[senderId] = Heard(presence, now())
            return UNKNOWN_SENDER
        }
        database.memberDao().save(
            senders.map { it.copy(name = presence.name, batteryPercent = presence.batteryPercent, lastSeen = now()) },
        )
        return senders.first().lastSeen ?: 0
    }

    suspend fun accept(request: JoinRequest) = change {
        val key = keys.firstOrNull() ?: throw SquadChangedException()
        val lockedKey = lock.sealSquadKey(key.squadKey, key.version, request.card.publicKey)
        server.accept(roomId, request.id, key.version, lockedKey)
    }

    suspend fun decline(request: JoinRequest) = change { server.decline(roomId, request.id) }

    suspend fun setAdmin(userId: String, isAdmin: Boolean) = change { server.setAdmin(roomId, userId, isAdmin) }

    /** Everyone else gets a new squad key, so the removed person cannot read what is sent from now on. */
    suspend fun remove(userId: String) = change {
        val state = server.state(roomId)
        val key = createSquadKey()
        val lockedKeys = state.members.filter { it.userId != userId }.associate { member ->
            val card = lock.openCard(member.card) ?: throw IOException("Could not open a card")
            member.userId to lock.sealSquadKey(key, state.keyVersion + 1, card.publicKey)
        }
        server.remove(roomId, userId, state.keyVersion, lockedKeys)
    }

    private suspend fun change(action: suspend () -> Unit) {
        repeat(3) {
            try {
                action()
                updateEveryone()
                return
            } catch (_: SquadChangedException) {
                refresh()
            } catch (e: AlreadyAnsweredException) {
                updateEveryone()
                throw e
            }
        }
        throw IOException("The squad kept changing")
    }

    /** The change itself is already made. If this fails, every phone still finds out within 30 seconds. */
    private suspend fun updateEveryone() {
        try {
            refresh()
            connection?.announceChange()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val UNKNOWN_SENDER = -1L
        val URGENT = setOf(MessageType.Sos, MessageType.SosAck, MessageType.SosClear)
    }
}
