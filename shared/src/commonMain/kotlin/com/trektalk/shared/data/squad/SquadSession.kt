package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.crypto.createSquadKey
import com.trektalk.shared.domain.crypto.randomInt
import com.trektalk.shared.domain.crypto.storedMessageId
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.Link
import com.trektalk.shared.domain.message.MessageId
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
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.MemberEntity
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.SquadCard
import com.trektalk.shared.storage.StoredAcceptedMessages
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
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

/** Far more changes than a squad has in the 15 days that messages are kept. */
private const val KEPT_KEYS = 200

/** How long the server keeps messages as long as chat.sql was not run. */
private const val OLD_SERVER_KEEPS_SECONDS = 24 * 60 * 60L

private const val REMEMBER_SECONDS = 10 * 60L

/** After so many failed checks in a row, a new connection is worth a try. */
private const val MOST_FAILED_CHECKS = 5

/** A message on its way: where it waits, and its ID in the squad. */
class Queued(val outboxId: Long, val id: MessageId)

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
    private val urgency: Urgency,
    ownPicture: StateFlow<ByteArray?>,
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
    private val catchUp = CatchUp(
        roomId, store, io, urgency, now,
        isQuiet = { pace().check >= QUIET_SECONDS },
        knowsChat = { knowsChat == true },
        knowsPhotos = ::knowsPhotos,
        open = ::openStored,
        onCaughtUp = {
            isCaughtUp = true
            mayLoadPhotos.value = true
            withContext(io) { rememberConnected() }
        },
        // One squad in trouble must not keep the photos of all others away.
        onStuck = { mayLoadPhotos.value = true },
    )
    private val looks = LookKeeper(roomId, server, lock, database, io, urgency, now, store, ownPicture)
    val hasNoPictures: StateFlow<Boolean> get() = looks.hasNoPictures
    val photos = StoredPhotos(
        transport.stored(roomId), io, urgency, refresh = ::refresh,
        unlock = { message -> keys.firstNotNullOfOrNull { it.crypto.open(message) } },
    )
    private val refreshLock = Mutex()

    /** Keeps a new squad key from arriving between locking a message and saving it. Never held during network use. */
    private val keyLock = Mutex()

    /** Something was added to the outbox. Each lane has its own way out, so that text never waits for a long voice. */
    private val waiting = Lane.entries.associateWith { Channel<Unit>(Channel.CONFLATED) }

    /** False until everything that the server stored during the absence was read. */
    @Volatile
    private var isCaughtUp = false
    private val mayLoadPhotos = MutableStateFlow<Boolean?>(null)

    /** False while something more urgent is being read. Null without a connection. */
    val isReadyForPhotos: StateFlow<Boolean?> = mayLoadPhotos.asStateFlow()

    private val turns = SendingTurns(now)

    /** Null until the server has answered. */
    @Volatile
    private var knowsChat: Boolean? = null

    @Volatile
    private var seenPhotos: Boolean? = null
    private val knowsPhotos: Boolean get() = seenPhotos ?: store.sawPhotoServer(roomId)

    /** Newest first. Empty until the phone has received the squad key. */
    @Volatile
    private var keys = squad.squadKeys.entries.sortedByDescending {
        it.key
    }.map { Keyed(it.key, it.value) }

    @Volatile
    private var oldKeysUntil = 0L

    @Volatile
    private var lastRefresh = 0L

    /** In a row, while connected. */
    @Volatile
    private var failedChecks = 0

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

    /** Null until the server was asked. After a start of the app nobody knows yet whether a request was answered. */
    private val mutableKnownRequests = MutableStateFlow<List<JoinRequest>?>(null)
    val state: StateFlow<LinkState> = mutableState.asStateFlow()
    val role: StateFlow<Role> = mutableRole.asStateFlow()
    val requests: StateFlow<List<JoinRequest>> = mutableRequests.asStateFlow()

    val knownRequests: StateFlow<List<JoinRequest>?> = mutableKnownRequests.asStateFlow()

    /** Something of the server could not be opened with any key of this phone. */
    @Volatile
    private var hasUnreadable = false

    /** Connects, and reconnects with growing pauses. Ends only when cancelled or when the phone is not in a squad. */
    suspend fun run() {
        mutableState.value = LinkState.Connecting
        var pause = 1L
        while (true) {
            try {
                refresh()
                val connection = transport.connect(roomId)
                this.connection = connection
                val since = now()
                try {
                    // Not earlier, or a squad whose SOS messages cannot be read would connect each second.
                    stayConnected(connection, onSosRead = { pause = 1 })
                } finally {
                    this.connection = null
                    isCaughtUp = false
                    mayLoadPhotos.value = null
                    withContext(NonCancellable) { connection.close() }
                    if (now() - since !in 0 until LONGEST_PAUSE) pause = 1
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
            pause = (pause * 2).coerceAtMost(LONGEST_PAUSE)
        }
    }

    /**
     * Asks the server once, without a live connection. The [lanes] are read one after the other, so an SOS belongs to
     * the front. Returns false if something could not be opened. Throws if the server cannot be reached.
     */
    suspend fun fetchOnce(lanes: List<Lane>, asksForRequests: Boolean): Boolean {
        val hadKey = keys.isNotEmpty()
        val sawChat = store.sawChatServer(roomId)
        // Without a key nothing can be opened, and an unknown server may not know the lanes.
        val isServerUnknown = knowsChat == null && !sawChat
        // Photos among the voice messages would all be loaded.
        val mayGetPhotos = Lane.Voice in lanes && seenPhotos == null && !knowsPhotos
        val isUnknown = isServerUnknown || mayGetPhotos
        if (asksForRequests || !hadKey || isUnknown) refresh()
        hasUnreadable = false
        val stored = transport.stored(roomId)
        val hasLanes = knowsChat ?: sawChat
        for (lane in if (hasLanes) lanes - Lane.Photo else listOf(null).filter { lanes.isNotEmpty() }) {
            catchUp.fetchMissed(stored, lane, isRoutine = true)
        }
        return !hasUnreadable
    }

    /** Returns when the connection is lost. */
    private suspend fun stayConnected(connection: Connection, onSosRead: () -> Unit) = coroutineScope {
        suspend fun sosRead() {
            onSosRead()
            withContext(io) { accepted.forgetOld(now()) }
            mutableState.value = LinkState.Connected
            mayLoadPhotos.value = false
        }
        val reporting = launch {
            if (hasNewsForOthers) {
                connection.announceChange()
                hasNewsForOthers = false
            }
            withContext(io) { noticeGap() }
            // An SOS must not wait for days of chat, nor should this phone count as offline for as long.
            val isRead = catchUp.isSosRead(connection)
            // This phone is heard and hears the others, but does not count as up to date until that was read.
            if (isRead) sosRead() else mutableState.value = LinkState.NoConnection
            launch { looks.loadPictures(connection::announceChange) }
            launch {
                if (!isRead) {
                    catchUp.repeatSos(connection)
                    sosRead()
                }
                catchUp.run(connection)
            }
            var lastReport: Long? = null
            while (true) {
                val time = now()
                if (lastReport == null || time - lastReport !in 0 until pace().report) {
                    sendPresence(connection)
                    lastReport = time
                }
                delay(REPORT_SECONDS * 1000)
                connection.keepAlive()
                if (isCaughtUp) withContext(io) { rememberConnected() }
            }
        }
        val sending = waiting.map { (lane, added) ->
            launch {
                while (true) {
                    sendWaiting(connection, lane)
                    added.receive()
                }
            }
        }
        val checking = launch {
            fun nextCheck(): Long {
                val usual = pace().check.coerceAtLeast(if (role.value.isInCharge) WATCHING_SECONDS else REPORT_SECONDS)
                // What was missed can be a new squad key, so a quiet squad does not wait for minutes.
                return lastRefresh + if (failedChecks > 0) usual.coerceAtMost(REPORT_SECONDS) else usual
            }
            while (true) {
                // Short waits, to notice when the Squad tab is opened.
                delay((nextCheck() - now()).coerceIn(1, WATCHING_SECONDS) * 1000)
                // Also true if the phone's clock was set back.
                if (now() !in lastRefresh until nextCheck()) refreshConnected()
            }
        }
        val listening = launch {
            connection.changes.collect {
                refreshConnected()
                catchUp.voiceStored()
            }
        }
        connection.incoming.collect { message -> receiveLive(connection, message) }
        (sending + reporting + checking + listening).forEach { it.cancel() }
    }

    /** Asks the server who is in the squad, who wants to join, and for the newest squad key. */
    private suspend fun refresh() = refreshLock.withLock {
        val state = server.state(roomId)
        update(state)
        failedChecks = 0
        if (state.isKeyDue && mutableRole.value.isInCharge && renewKey(state)) {
            update(server.state(roomId))
            connection?.announceChange() ?: run { hasNewsForOthers = true }
        }
    }

    /**
     * Like [refresh], for a live connection. That one goes on if the server does not answer, because positions, live
     * talk and an SOS may still get through. If it is dead, the [Transport] notices by itself.
     */
    private suspend fun refreshConnected() {
        try {
            refresh()
        } catch (e: CancellationException) {
            throw e
        } catch (e: AppError) {
            // Otherwise the server would be asked again each second.
            lastRefresh = now()
            if (endsConnection(e) || ++failedChecks >= MOST_FAILED_CHECKS) throw e
        }
    }

    /** Returns false if another phone was faster, or if it cannot be done now. It is tried again with each refresh. */
    private suspend fun renewKey(state: SquadInfo): Boolean {
        val lockedKeys = lock.lockNewKey(state.keyVersion + 1, state.members) ?: return false
        return try {
            server.renewKey(roomId, state.keyVersion, lockedKeys)
            true
        } catch (_: AppError.Conflict) {
            false
        } catch (_: AppError.Forbidden.NotAllowed) {
            false
        }
    }

    private suspend fun update(state: SquadInfo) {
        lastRefresh = now()
        if (state.keyVersion > (keys.firstOrNull()?.version ?: 0)) {
            val key = lock.openSquadKey(state.lockedKey, state.keyVersion, squad.phoneKeys)
                ?: throw AppError.Unknown("Could not open the squad key")
            keyLock.withLock { withContext(io) { useKey(state.keyVersion, key) } }
            listener.keyReceived(roomId)
        }
        val older = state.olderKeys.orEmpty().filterKeys { version -> keys.none { it.version == version } }
            .mapNotNull { (version, locked) ->
                // One that cannot be opened now never can be.
                lock.openSquadKey(locked, version, squad.phoneKeys)?.let { Keyed(version, it) }
            }
        if (older.isNotEmpty()) keyLock.withLock { withContext(io) { saveKeys(keys + older) } }
        val isLaneNew = seenPhotos != state.knowsPhotos || knowsChat != (state.olderKeys != null)
        knowsChat = state.olderKeys != null
        seenPhotos = state.knowsPhotos
        if (store.sawPhotoServer(roomId) != state.knowsPhotos) {
            withContext(io) { store.setSawPhotoServer(roomId, state.knowsPhotos) }
        }
        // Notes of photos and places have changed their lane, and there are other allowances.
        if (isLaneNew) {
            tryNow()
            waiting.values.forEach { it.trySend(Unit) }
        }
        listener.serverSeen(state.olderKeys != null, state.knowsPhotos)
        withContext(io) { saveMembers(state) }
        looks.update(state)
        mutableRole.value = state.members.find { it.userId == state.ownUserId }?.role ?: Role.Member
        val opened = state.requests.map { (id, card) -> id to lock.openCard(card) }
        withContext(io) { notice(opened.filter { it.second != null }.map { it.first }.toSet()) }
        mutableRequests.value = opened.mapNotNull { (id, card) ->
            card?.let { JoinRequest(id, it) }
        }
        mutableKnownRequests.value = mutableRequests.value
        // Nobody can tell who sent an unreadable request, and it would use up one of the waiting places.
        for ((id, card) in opened) if (card == null) server.declineUnreadable(roomId, id)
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

    private fun useKey(version: Int, key: ByteArray) {
        val new = Keyed(version, key)
        for (waiting in database.messageDao().outbox(roomId)) {
            keys.firstNotNullOfOrNull { new.crypto.relock(waiting.message, it.crypto) }
                ?.let { database.messageDao().replaceInOutbox(waiting.id, it) }
        }
        oldKeysUntil = now() + OLD_KEY_SECONDS
        saveKeys(keys + new)
    }

    private fun saveKeys(all: List<Keyed>) {
        keys = all.sortedByDescending { it.version }.take(KEPT_KEYS)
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
            // Saving the same again would make everything that shows people read them again.
            val changed = others.filter { it != known[it.userId] }
            if (changed.isNotEmpty()) members.save(changed)
            members.deleteOthers(roomId, others.map { it.userId })
            listener.membersSaved(roomId, known.values.toList(), others)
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

    /** After a long time without a connection, the server has deleted messages that this phone never got. */
    private fun noticeGap() {
        val last = store.connectedUntil(roomId) ?: return
        val away = now() - last
        val wasOld = !store.sawChatServer(roomId)
        val keeps = if (knowsChat == true && !wasOld) KEEP_CHAT_SECONDS else OLD_SERVER_KEEPS_SECONDS
        // If chat.sql was run during the absence, nobody knows when. What is missing is then right after the last time.
        if (away > keeps) listener.missed(roomId, last, if (knowsChat == true && wasOld) away else keeps)
    }

    /** Not each time, because it is only compared with a day or more. */
    private fun rememberConnected() {
        val known = store.connectedUntil(roomId)
        if (known == null || now() - known !in 0 until REMEMBER_SECONDS) store.setConnectedUntil(roomId, now())
        val seesChat = knowsChat == true
        if (store.sawChatServer(roomId) != seesChat) store.setSawChatServer(roomId, seesChat)
    }

    /**
     * Returns the last message that need not be read again. Null if there is none, because the clock of this phone is
     * so wrong that it takes all of them for too old.
     */
    private suspend fun openStored(page: List<StoredMessage>): StoredMessage? {
        val results = withContext(io) { page.associateWith(::open) }
        val locked = page.filter { results[it] == ReceiveResult.NotGenuine }
        if (locked.isNotEmpty()) {
            // The key may have changed since the last look. If this fails, the same page is read again later.
            refresh()
            val again = withContext(io) { locked.map(::open) }
            if (ReceiveResult.NotGenuine in again) hasUnreadable = true
        }
        return page.lastOrNull { results[it] != ReceiveResult.TooOld || !isClockWrong(it, now()) }
    }

    /** Only members can store messages, so older keys are fine here. */
    private fun open(stored: StoredMessage): ReceiveResult = stored.message?.let {
        open(it, keys, live = false, Instant.parseOrNull(stored.storedAt)?.epochSeconds).result
    } ?: ReceiveResult.Malformed

    /** See [SendingTurns.tryNow]. */
    fun tryNow() = turns.tryNow()

    private suspend fun sendWaiting(connection: Connection, lane: Lane) {
        val messages = database.messageDao()
        turns.added(lane)
        if (lane == Lane.Voice) {
            withContext(io) {
                // Old talk confuses people.
                val dropped = messages.dropFromOutbox(MessageType.VoiceClip.code, now() - MAX_TALK_WAIT_SECONDS)
                if (dropped > 0 && messages.countInOutbox(MessageType.VoiceClip.code, roomId) == 0) {
                    listener.notSent(MessageType.VoiceClip)
                }
            }
        }
        var pause = 1L
        while (true) {
            turns.untilDue(lane)
            val waiting = withContext(io) { messages.takeFromOutbox(roomId, lane, knowsPhotos) }
            turns.looked(lane, isFound = waiting != null)
            if (waiting == null) return
            val storedId = storedMessageId(waiting.message)
            try {
                val send = suspend {
                    // The ID follows from the content, so sending again after a lost reply cannot store it twice.
                    connection.store(storedId, waiting.message)
                    when (waiting.type) {
                        // Live it would hold up an SOS behind it, here and on the way to the others. They fetch it.
                        MessageType.ChatVoice.code -> connection.announceChange()

                        // The note that follows it tells the others.
                        MessageType.ChatPhotoData.code -> Unit

                        else -> connection.send(waiting.message)
                    }
                }
                urgency.send(lane, send)
            } catch (e: CancellationException) {
                throw e
            } catch (_: AppError.Validation) {
                finish(waiting, listener::refused)
                continue
            } catch (_: AppError.RateLimited.TooManyMessages) {
                // Keep the connection, because positions, live voice and SOS still work.
                withContext(io) { messages.setTried(waiting.id, false) }
                listener.allowance(roomId, lane, isUsedUp = true)
                turns.refused(lane)
                continue
            } catch (e: Exception) {
                if (lane == Lane.Urgent || endsConnection(e)) throw e
                // A large message can be too much for a signal that still carries an SOS and positions.
                delay(pause * 1000)
                pause = (pause * 2).coerceAtMost(60)
                continue
            }
            pause = 1
            turns.stored(lane)
            if (waiting.type == MessageType.ChatPhotoData.code) {
                photoStored(waiting, storedId)
            } else {
                finish(waiting, listener::sent)
            }
            listener.allowance(roomId, lane, isUsedUp = false)
        }
    }

    /** Together, so that closing the app cannot leave a sent message without its tick. */
    private suspend fun finish(message: OutboxMessage, tell: (OutboxMessage) -> Unit) = withContext(io) {
        database.inTransaction {
            database.messageDao().removeFromOutbox(message.id)
            tell(message)
        }
    }

    /**
     * The note of the photo is locked and put into the outbox in the same step in which the photo leaves it. [storedId]
     * belongs to the bytes that were really stored, also if the photo was locked anew for a new squad key meanwhile.
     */
    private suspend fun photoStored(photo: OutboxMessage, storedId: String) {
        keyLock.withLock {
            val key = keys.firstOrNull() ?: return
            withContext(io) {
                database.inTransaction {
                    database.messageDao().removeFromOutbox(photo.id)
                    listener.sent(photo)
                    val next = listener.followUp(photo, storedId) ?: return@inTransaction
                    addToOutbox(key.sender.sealAgain(next.id, next.content, next.capturedAt), next.content, now())
                        .also { listener.queued(roomId, ReceivedMessage(next.id, next.capturedAt, next.content), it) }
                }
            }
        }
        wake(MessageType.ChatPhoto)
    }

    private fun addToOutbox(message: ByteArray, content: Content, createdAt: Long): Long =
        database.messageDao().addToOutbox(
            OutboxMessage(squadId = roomId, type = content.type.code, message = message, createdAt = createdAt),
        )

    private fun wake(type: MessageType) {
        val lane = Lane.of(type.code, knowsPhotos)
        turns.added(lane)
        waiting.getValue(lane).trySend(Unit)
    }

    /** Reaches the phones that are connected now. Returns false if this phone is not. */
    suspend fun sendLive(content: Content): Boolean {
        val connection = connection ?: return false
        val key = keys.firstOrNull() ?: return false
        if (content is Content.VoiceChunk) urgency.talk()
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
     * Keeps the message until it is stored on the server. One that already has an [id] keeps it. Returns null if this
     * phone has no squad key yet. [onQueued] gets its place in the outbox, inside the same transaction.
     */
    suspend fun queue(
        content: Content, capturedAt: Long, id: MessageId? = null, onQueued: (Long) -> Unit = {},
    ): Queued? = keyLock.withLock {
        val key = keys.firstOrNull() ?: return null
        val queued = withContext(io) {
            val message = if (id == null) {
                key.sender.seal(content, capturedAt)
            } else {
                key.sender.sealAgain(id, content, capturedAt)
            }
            val messageId = checkNotNull(Header.read(message)).id
            database.inTransaction {
                val outboxId = addToOutbox(message, content, createdAt = if (id == null) capturedAt else now())
                listener.queued(roomId, ReceivedMessage(messageId, capturedAt, content), outboxId)
                onQueued(outboxId)
                if (content.type in SHOWN || content is Content.ChatPhotoData) happened(capturedAt)
                Queued(outboxId, messageId)
            }
        }
        wake(content.type)
        queued
    }

    private suspend fun sendPresence(connection: Connection) {
        val key = keys.firstOrNull() ?: return
        val presence = Content.Presence(store.name, batteryPercent(), setOf(Link.Internet))
        connection.send(key.sender.seal(presence, now()))
    }

    private class Received(val result: ReceiveResult, val cameOnline: Boolean, val isUnknown: Boolean)

    private suspend fun receiveLive(connection: Connection, message: ByteArray) {
        suspend fun open() = withContext(io) {
            open(message, if (now() < oldKeysUntil) keys else keys.take(1), live = true)
        }
        var received = open()
        // Somebody joined, or uses a key this phone does not have yet.
        val isBehind = received.result == ReceiveResult.NotGenuine && now() - lastRefresh >= WATCHING_SECONDS
        if (received.isUnknown || isBehind) {
            refreshConnected()
            // Otherwise the first message with a new key would be lost.
            if (received.result == ReceiveResult.NotGenuine) received = open()
        }
        if (received.result == ReceiveResult.NotGenuine) catchUp.missedSome()
        // Someone who just came online should hear from this phone right away.
        if (received.cameOnline) sendPresence(connection)
    }

    private fun open(message: ByteArray, keys: List<Keyed>, live: Boolean, storedAt: Long? = null): Received {
        var cameOnline = false
        var isUnknown = false
        var result = ReceiveResult.NotGenuine
        for (key in keys) {
            result = key.receiver.receive(message, now(), storedAt) { received ->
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
            if (live && message.content is Content.VoiceChunk) urgency.talk()
            listener.received(roomId, message, live)
            if (message.content.type in SHOWN) happened(message.time)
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
        val lockedKeys = lock.lockNewKey(state.keyVersion + 1, state.members.filter { it.userId != userId })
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

        /** These move the squad up in the list. */
        val SHOWN = setOf(
            MessageType.VoiceClip, MessageType.ChatText, MessageType.ChatVoice, MessageType.ChatTrek,
            MessageType.ChatPhoto, MessageType.ChatPlace, MessageType.TrekStart,
        )
    }
}

private suspend fun SquadServer.declineUnreadable(roomId: String, requestId: String) {
    try {
        decline(roomId, requestId)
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

/** A new squad key, locked for each of the [members]. Null if one of their cards cannot be opened or is invalid. */
private fun InviteLock.lockNewKey(version: Int, members: List<SquadMember>): Map<String, ByteArray>? {
    val key = createSquadKey()
    return members.associate { member ->
        val card = openCard(member.card) ?: return null
        val sealed = try {
            sealSquadKey(key, version, card.publicKey)
        } catch (_: IllegalArgumentException) {
            return null
        }
        member.userId to sealed
    }
}

/** The server would have deleted this message long ago if this phone's time were right. */
private fun isClockWrong(stored: StoredMessage, now: Long): Boolean {
    val storedAt = Instant.parseOrNull(stored.storedAt)?.epochSeconds ?: return false
    return now - storedAt > KEEP_CHAT_SECONDS + OLD_SERVER_KEEPS_SECONDS
}
