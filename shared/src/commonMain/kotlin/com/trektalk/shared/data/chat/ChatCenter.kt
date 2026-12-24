package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.SquadListener
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.data.voice.Loudness
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.DELETE_FOR_ALL_SECONDS
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.chat.cleanChatText
import com.trektalk.shared.domain.chat.foldForSearch
import com.trektalk.shared.domain.crypto.randomInt
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.message.MAX_VOICE_MESSAGE_BYTES
import com.trektalk.shared.domain.message.MAX_VOICE_MESSAGE_PACKETS
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.Moment
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.message.opusPacketsFrom
import com.trektalk.shared.domain.message.toBytes
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.MAX_TALK_PACKETS
import com.trektalk.shared.domain.voice.OPUS_PACKET_MILLIS
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.storage.ChatDeletion
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatPersonRow
import com.trektalk.shared.storage.ChatReactionRow
import com.trektalk.shared.storage.ChatRoom
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.ChatSound
import com.trektalk.shared.storage.ChatState
import com.trektalk.shared.storage.ChatWords
import com.trektalk.shared.storage.Heard
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.MemberEntity
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The others are told what was read at most this often, because it reaches every phone and uses up the free limit. */
private const val READ_NOTE_SECONDS = 10L

/** In a lively chat they come less often, or they would use up the allowance for what this person writes. */
private const val MANY_NOTES = 40
private const val MANY_NOTES_SECONDS = 60L
private const val MOST_NOTES_SECONDS = 300L

/** Without chat.sql, everything shares an allowance of 60 an hour. */
private const val MANY_NOTES_OLD_SERVER = 10
private const val CLEAN_UP_MILLIS = 10 * 60_000L

/** Clocks of two phones may differ by this without anybody noticing. */
private const val CLOCK_SLACK_SECONDS = 10L

/** December 2026. A phone that shows an earlier time was just switched on, and must not delete by it. */
private const val EARLIEST_TIME = 1_798_000_000L

/**
 * Keeps the chats of all squads. Everything is saved before it is sent, and an own message in the same step in which it
 * is put into the outbox, so closing the app loses and doubles nothing. Never writes the words of a message to a log.
 */
class ChatCenter(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    private val store: SquadStore,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val isRecording: StateFlow<Boolean>,
    private val loudness: Loudness?,
    private val now: () -> Long = ::secondsNow,
) : SquadListener,
    Chats {
    private val dao = database.chatDao()
    private val usedUp = MutableStateFlow(emptySet<Pair<String, Lane>>())
    private val mutableIsServerOld = MutableStateFlow(false)
    private val noteTimes = ArrayDeque<Long>()
    private val reader = ChatReader(database, store, usedUp, io, now)

    override val isServerOld: StateFlow<Boolean> = mutableIsServerOld.asStateFlow()
    override val previews: StateFlow<Map<String, ChatPreview>> =
        reader.previews.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    init {
        scope.launch {
            withContext(io) {
                // Android may have closed the app while it was leaving a squad.
                val rooms = store.knownRooms
                for (gone in dao.roomIds() - rooms.toSet()) dao.deleteRoom(gone)
                takeOverMissedTalks(rooms)
            }
            for (roomId in store.knownRooms) sendWithoutKey(roomId)
            while (true) {
                withContext(io) { deleteOld() }
                delay(CLEAN_UP_MILLIS)
            }
        }
        scope.launch {
            database.invalidationTracker.createFlow("voice_messages").collect {
                withContext(io) { dao.takeOverHeard() }
            }
        }
        if (loudness != null) {
            scope.launch { database.invalidationTracker.createFlow("chat_sounds").collect { addBars(loudness) } }
        }
        scope.launch { tellWhatWasRead() }
        scope.launch { tellAboutTreks() }
    }

    // What the screens show

    override fun content(roomId: String): Flow<ChatContent> = combine(
        reader.content(roomId), dao.observeDraft(roomId),
        flow { emitAll(squads()?.rooms ?: flowOf(emptyList())) },
    ) { content, draft, rooms ->
        content.copy(draft = draft.orEmpty(), isKnown = roomId in rooms)
    }.distinctUntilChanged()

    override fun readBy(roomId: String, id: MessageId): Flow<ReadBy> = reader.readBy(roomId, id)

    override suspend fun search(words: String): List<ChatHit> = reader.search(words)

    override suspend fun sound(roomId: String, id: MessageId): List<OpusPacket>? = withContext(io) {
        dao.sound(roomId, id)?.let(::opusPacketsFrom)?.ifEmpty { null }
    }

    // What the user does

    /** Goes on if the screen that asked for it is closed. */
    private suspend fun <T> lasting(action: suspend () -> T): T = scope.async { action() }.await()

    private suspend fun saving(action: () -> Unit) = lasting { withContext(io) { database.inTransaction(action) } }

    override suspend fun send(roomId: String, text: String, replyTo: MessageId?) {
        val clean = cleanChatText(text)
        if (clean.isNotEmpty()) lasting { send(roomId, Content.ChatText(clean, ownName(), replyTo)) }
    }

    override suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId?) {
        var bytes = 0
        val fitting = packets.take(MAX_VOICE_MESSAGE_PACKETS).takeWhile {
            bytes += Short.SIZE_BYTES + it.bytes.size
            bytes <= MAX_VOICE_MESSAGE_BYTES
        }
        if (fitting.isNotEmpty()) lasting { send(roomId, Content.ChatVoice(fitting, ownName(), replyTo)) }
    }

    private suspend fun send(roomId: String, content: Content) {
        val squads = squads() ?: return
        val time = now()
        if (squads.queue(roomId, content, time) != null || roomId !in squads.roomIds) return
        // Right after joining. It is locked and sent as soon as this phone has the squad key.
        val id = MessageId(store.senderId(roomId), randomInt(), 0)
        withContext(io) {
            database.inTransaction { addMessage(roomId, ReceivedMessage(id, time, content), ChatState.NoKey, null) }
        }
        // The key may have come in this moment.
        sendWithoutKey(roomId)
    }

    private suspend fun sendWithoutKey(roomId: String) {
        val waiting = withContext(io) { dao.withoutKey(roomId) }
        for (row in waiting) sendAgain(row)
    }

    /** It keeps its identity and its time, so that replies still fit and nobody gets it twice. */
    private suspend fun sendAgain(row: ChatRow) {
        val content = withContext(io) { contentOf(row) } ?: return
        squads()?.queue(row.roomId, content, row.time, row.id)
    }

    private fun contentOf(row: ChatRow): Content? {
        if (row.kind == ChatKind.Text) return row.text?.let { Content.ChatText(it, ownName(), row.replyTo) }
        val packets = dao.sound(row.roomId, row.id)?.let(::opusPacketsFrom)?.ifEmpty { null } ?: return null
        val talkId = row.talkId ?: return Content.ChatVoice(packets, ownName(), row.replyTo)
        return Content.VoiceClip(talkId, packets)
    }

    private fun ownName(): String {
        var name = store.name
        while (name.encodeToByteArray().size > MAX_NAME_BYTES) name = name.dropLast(1)
        return name
    }

    override suspend fun tryAgain(roomId: String, id: MessageId) = lasting {
        val row = withContext(io) { dao.line(roomId, id) }
            ?.takeIf { it.row.isMine && it.row.kind.isMessage && isLost(it.row, it.isInOutbox) }?.row
        when {
            row == null -> Unit
            row.isDeleted -> squads()?.queue(roomId, Content.ChatDelete(id.session, id.seq), now())
            else -> sendAgain(row)
        }
        Unit
    }

    private fun isLost(row: ChatRow, isInOutbox: Boolean) =
        row.state == ChatState.Refused || (row.state == ChatState.Queued && !isInOutbox)

    override suspend fun react(roomId: String, id: MessageId, reaction: Reaction?) = lasting {
        val isNew = withContext(io) {
            val line = dao.line(roomId, id)
            line != null && line.row.kind.isMessage && !line.row.isDeleted && line.row.state != ChatState.NoKey &&
                !isLost(line.row, line.isInOutbox) &&
                dao.reaction(roomId, id, store.senderId(roomId))?.reaction != reaction
        }
        if (isNew) squads()?.queue(roomId, Content.ChatReaction(id, reaction), now())
        Unit
    }

    override suspend fun deleteForMe(roomId: String, id: MessageId) = lasting {
        // What still waits is not wanted by anybody any more.
        if (!takeBack(roomId, id)) {
            val row = withContext(io) { dao.find(roomId, id) }?.takeIf { it.isMine && !it.isDeleted }
            if (row?.state == ChatState.Queued) tellDeleted(roomId, id)
        }
        withContext(io) { database.inTransaction { remove(roomId, id) } }
    }

    override suspend fun deleteForAll(roomId: String, id: MessageId) = lasting {
        val row = withContext(io) { dao.find(roomId, id) }
        val isAllowed = row != null && row.isMine && row.kind.isMessage && !row.isDeleted &&
            now() - row.time < DELETE_FOR_ALL_SECONDS
        if (isAllowed && !takeBack(roomId, id)) tellDeleted(roomId, id)
    }

    private suspend fun tellDeleted(roomId: String, id: MessageId) {
        squads()?.queue(roomId, Content.ChatDelete(id.session, id.seq), now())
    }

    /** Removes an own message that has surely not left this phone. Returns false for any other. */
    private suspend fun takeBack(roomId: String, id: MessageId): Boolean = withContext(io) {
        database.inTransaction {
            val row = dao.find(roomId, id)?.takeIf { it.isMine && !it.isDeleted }
            val outboxId = row?.outboxId
            val isHere = when (row?.state) {
                ChatState.NoKey, ChatState.Refused -> true
                ChatState.Queued -> outboxId != null && database.messageDao().wasTried(outboxId) == false
                else -> false
            }
            if (isHere) {
                outboxId?.let(database.messageDao()::removeFromOutbox)
                remove(roomId, id)
            }
            isHere
        }
    }

    /** From this phone. A copy cannot come back, because its ID stays among the accepted ones. */
    private fun remove(roomId: String, id: MessageId) {
        val row = dao.find(roomId, id) ?: return
        row.talkId?.let { database.voiceDao().delete(roomId, id.senderId, it) }
        dao.deleteReactions(roomId, id.senderId, id.session, id.seq)
        dao.delete(roomId, id)
    }

    override suspend fun seen(roomId: String, id: MessageId) = saving {
        val row = dao.find(roomId, id)
        if (row != null && dao.markRead(roomId, row.time, id.session, id.seq) > 0) {
            dao.addRoom(ChatRoom(roomId))
            dao.setReadDue(roomId, true)
        }
    }

    override suspend fun saveDraft(roomId: String, text: String) = saving {
        if (roomId in store.knownRooms) {
            dao.addRoom(ChatRoom(roomId))
            dao.setDraft(roomId, text)
        }
    }

    override suspend fun played(roomId: String, id: MessageId) = saving {
        val row = dao.find(roomId, id)
        dao.setHeard(roomId, id)
        row?.talkId?.let {
            database.voiceDao().change(roomId, id.senderId, it, RecordingState.New, RecordingState.Played)
        }
    }

    // What arrives, and what this phone sends itself. Always inside a transaction.

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        // The phone has just left, and the chat is deleted.
        if (squads()?.roomIds?.contains(roomId) == false) return
        val id = message.id
        when (val content = message.content) {
            is Content.ChatText, is Content.ChatVoice -> addMessage(roomId, message, ChatState.Here, null)

            is Content.VoiceClip ->
                if (
                    content.opusPackets.size in 1..MAX_TALK_PACKETS &&
                    !dao.hasTalk(roomId, id.senderId, content.talkId)
                ) {
                    addMessage(roomId, message, ChatState.Here, null)
                }

            is Content.ChatReaction -> addReaction(roomId, message, content, isMine = false)

            is Content.ChatRead -> {
                // The place on this phone counts, because the time of a message can differ if a clock is wrong.
                val time = dao.find(roomId, content.upTo)?.time ?: content.time
                dao.addReceipts(
                    roomId, id.senderId, time, content.upTo.session, content.upTo.seq,
                    if (live) Long.MAX_VALUE else message.time + CLOCK_SLACK_SECONDS, live,
                )
            }

            is Content.ChatDelete -> deleted(roomId, MessageId(id.senderId, content.session, content.seq))

            is Content.ChatTrek -> {
                learnName(roomId, id.senderId, content.name)
                addTrek(roomId, message, content.isStarted, isMine = false)
            }

            else -> Unit
        }
    }

    override fun queued(roomId: String, message: ReceivedMessage, outboxId: Long) {
        when (val content = message.content) {
            is Content.ChatText, is Content.ChatVoice, is Content.VoiceClip ->
                if (dao.find(roomId, message.id) != null) {
                    dao.setQueued(roomId, message.id, outboxId)
                } else {
                    addMessage(roomId, message, ChatState.Queued, outboxId)
                    // Together with the message, so that the text is never in both places.
                    val draft = cleanChatText(dao.room(roomId)?.draft.orEmpty())
                    if (content is Content.ChatText && draft == content.text) {
                        dao.setDraft(roomId, "")
                    }
                }

            is Content.ChatReaction -> addReaction(roomId, message, content, isMine = true)

            is Content.ChatRead -> {
                // Something else may have been read while this was being locked.
                if (readUpTo(roomId)?.id == content.upTo) dao.setReadDue(roomId, false)
                database.messageDao().dropOthers(MessageType.ChatRead.code, roomId, outboxId)
            }

            is Content.ChatDelete -> {
                val target = MessageId(message.id.senderId, content.session, content.seq)
                dao.find(roomId, target)?.outboxId?.let(database.messageDao()::removeFromOutbox)
                deleted(roomId, target)
                // The ticks are now those of the deletion.
                dao.setQueued(roomId, target, outboxId)
            }

            is Content.ChatTrek -> {
                dao.addRoom(ChatRoom(roomId))
                dao.setOnTrek(roomId, content.isStarted)
                addTrek(roomId, message, content.isStarted, isMine = true)
            }

            else -> Unit
        }
    }

    private fun addMessage(roomId: String, message: ReceivedMessage, state: ChatState, outboxId: Long?) {
        val id = message.id
        val isMine = state != ChatState.Here
        val content = message.content
        val packets = when (content) {
            is Content.ChatVoice -> content.opusPackets
            is Content.VoiceClip -> content.opusPackets
            else -> emptyList()
        }
        val text = (content as? Content.ChatText)?.text
        val name = (content as? Content.ChatText)?.name ?: (content as? Content.ChatVoice)?.name
        if (!isMine) learnName(roomId, id.senderId, name.orEmpty())
        val row = ChatRow(
            roomId, id,
            kind = when (content) {
                is Content.ChatText -> ChatKind.Text
                is Content.VoiceClip -> ChatKind.LiveTalk
                else -> ChatKind.Voice
            },
            time = message.time, deleteAt = message.time + KEEP_CHAT_SECONDS, isMine = isMine,
            state = state, outboxId = outboxId, text = text,
            replyTo = (content as? Content.ChatText)?.replyTo ?: (content as? Content.ChatVoice)?.replyTo,
            lengthMillis = packets.size * OPUS_PACKET_MILLIS,
            talkId = (content as? Content.VoiceClip)?.talkId,
            heard = if (content is Content.VoiceClip) heard(roomId, id.senderId, content.talkId) else Heard.New,
            isRead = isMine,
        )
        if (dao.add(row) == -1L) return
        if (dao.isDeletedEarly(roomId, id)) return deleted(roomId, id)
        if (text != null) dao.add(ChatWords(roomId, id, foldForSearch(text)))
        if (packets.isNotEmpty()) dao.add(ChatSound(roomId, id, packets.toBytes()))
    }

    /** What was heard live is not new. Voice has already saved it, because it gets each message first. */
    private fun heard(roomId: String, senderId: Long, talkId: Long): Heard =
        when (database.voiceDao().state(roomId, senderId, talkId)) {
            RecordingState.Heard, RecordingState.Played -> Heard.Heard
            RecordingState.Arriving -> Heard.Playing
            RecordingState.New, null -> Heard.New
        }

    /** For somebody this phone has never met, because they left again while it was offline. */
    private fun learnName(roomId: String, senderId: Long, name: String) {
        if (name.isEmpty() || database.memberDao().all(roomId).any { it.senderId == senderId }) return
        dao.setName(roomId, senderId, name)
    }

    private fun addReaction(
        roomId: String, message: ReceivedMessage, content: Content.ChatReaction, isMine: Boolean,
    ) {
        val id = message.id
        val known = dao.reaction(roomId, content.target, id.senderId)
        if (known != null && !message.moment.isNewerThan(Moment(known.ownSession, known.ownSeq, known.time))) return
        dao.save(
            ChatReactionRow(
                roomId, content.target, id.senderId, isMine, content.reaction, id.session, id.seq, message.time, now(),
            ),
        )
    }

    /** Only the sender of a message can have asked for this. */
    private fun deleted(roomId: String, id: MessageId) {
        val row = dao.find(roomId, id)
        if (row == null) {
            dao.add(ChatDeletion(roomId, id, now()))
        } else if (row.kind.isMessage) {
            row.talkId?.let { database.voiceDao().delete(roomId, id.senderId, it) }
            dao.empty(roomId, id)
        }
    }

    private fun addTrek(roomId: String, message: ReceivedMessage, isStarted: Boolean, isMine: Boolean) {
        val kind = if (isStarted) ChatKind.TrekStarted else ChatKind.TrekEnded
        dao.add(ChatRow(roomId, message.id, kind, message.time, message.time + KEEP_CHAT_SECONDS, isMine))
    }

    override fun sent(message: OutboxMessage) =
        dao.setSent(message.squadId, message.id, ChatState.Stored, now())

    override fun refused(message: OutboxMessage) = dao.setSent(message.squadId, message.id, ChatState.Refused, null)

    override fun notSent(type: MessageType) = Unit // A message that is not in the outbox any more shows it by itself.

    override fun allowance(roomId: String, lane: Lane, isUsedUp: Boolean) =
        usedUp.update { if (isUsedUp) it + (roomId to lane) else it - (roomId to lane) }

    override fun serverSeen(knowsChat: Boolean) {
        mutableIsServerOld.value = !knowsChat
    }

    override fun keyReceived(roomId: String) {
        scope.launch { sendWithoutKey(roomId) }
    }

    override fun membersSaved(roomId: String, before: List<MemberEntity>, after: List<MemberEntity>) {
        dao.addRoom(ChatRoom(roomId))
        // Whoever was in the squad before this phone has not joined just now.
        val isFirst = dao.room(roomId)?.knowsMembers != true
        if (isFirst) dao.setKnowsMembers(roomId)
        val known = before.map { it.userId }.toSet()
        val present = after.map { it.userId }.toSet()
        for (member in after) {
            if (member.userId in known) continue
            val joinedAt = if (isFirst) 0 else now()
            dao.save(ChatPersonRow(roomId, member.senderId, member.name, joinedAt))
            if (!isFirst) addEvent(roomId, ChatKind.Joined, member)
        }
        for (member in before) {
            if (member.userId in present) continue
            dao.setName(roomId, member.senderId, member.name)
            addEvent(roomId, ChatKind.Left, member)
        }
    }

    private fun addEvent(roomId: String, kind: ChatKind, member: MemberEntity) {
        val id = MessageId(member.senderId, randomInt(), randomInt())
        dao.add(ChatRow(roomId, id, kind, now(), now() + KEEP_CHAT_SECONDS, text = member.name))
    }

    override fun missed(roomId: String, last: Long, keepSeconds: Long) = database.inTransaction {
        // The same absence always has the same line, also if the connection breaks off and this is called again.
        val id = MessageId(0, last.toInt(), 0)
        dao.delete(roomId, id)
        val time = now() - keepSeconds
        dao.add(ChatRow(roomId, id, ChatKind.Gap, time, now() + KEEP_CHAT_SECONDS))
        Unit
    }

    // What happens by itself

    private fun deleteOld() = database.inTransaction {
        val time = now()
        if (time < EARLIEST_TIME) return@inTransaction
        val latest = time + 60
        // A second apart, so that they stay in order.
        dao.after(latest).forEachIndexed { i, row ->
            dao.setTime(row.roomId, row.id, time - i, time - i + KEEP_CHAT_SECONDS)
        }
        dao.bringBackReactions(latest, time)
        dao.bringBackDeletions(latest, time)
        dao.deleteOld(time)
        dao.deleteOldReactions(time - KEEP_CHAT_SECONDS)
        dao.deleteOldDeletions(time - KEEP_CHAT_SECONDS)
        database.messageDao().dropOldChat(time - KEEP_CHAT_SECONDS)
    }

    /** Once, after the update from a version that showed missed talks in the details of a squad. */
    private fun takeOverMissedTalks(rooms: List<String>) {
        if (store.talksAreInChat) return
        database.inTransaction {
            for (talk in database.voiceDao().missed()) {
                if (talk.roomId !in rooms || dao.hasTalk(talk.roomId, talk.senderId, talk.talkId)) continue
                val sound = database.voiceDao().sound(talk.roomId, talk.senderId, talk.talkId) ?: continue
                // It was never kept which message it came in, so nothing sent later can refer to it.
                val id = MessageId(talk.senderId, (talk.talkId ushr Int.SIZE_BITS).toInt(), talk.talkId.toInt())
                val isPlayed = talk.state == RecordingState.Played
                learnName(talk.roomId, talk.senderId, talk.name.orEmpty())
                dao.add(
                    ChatRow(
                        talk.roomId, id, ChatKind.LiveTalk, talk.time, talk.time + KEEP_CHAT_SECONDS,
                        lengthMillis = talk.lengthMillis, talkId = talk.talkId,
                        heard = if (isPlayed) Heard.Heard else Heard.New, isRead = isPlayed,
                    ),
                )
                dao.add(ChatSound(talk.roomId, id, sound))
            }
        }
        store.talksAreInChat = true
    }

    private suspend fun addBars(loudness: Loudness) {
        while (true) {
            val row = withContext(io) { dao.withoutBars() } ?: return
            val packets = withContext(io) { dao.sound(row.roomId, row.id) }?.let(::opusPacketsFrom).orEmpty()
            val bars = try {
                if (packets.isEmpty()) emptyList() else loudness.bars(packets)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList() // Damaged sound. The message is shown without its wave.
            }
            val bytes = ByteArray(bars.size) { (bars[it].coerceIn(0f, 1f) * 255).toInt().toByte() }
            withContext(io) { dao.setBars(row.roomId, row.id, bytes) }
        }
    }

    private suspend fun tellWhatWasRead() {
        val lastTold = mutableMapOf<String, Long>()
        val waiting = mutableSetOf<String>()
        dao.observeReadDue().distinctUntilChanged().collect { rooms ->
            for (roomId in rooms) {
                if (roomId in waiting) continue
                scope.launch {
                    while (waiting.add(roomId)) {
                        val pause = noteSeconds()
                        val since = lastTold[roomId]?.let { now() - it } ?: pause
                        // A clock that was set back must not hold it up for long.
                        delay((pause - since).coerceIn(0, pause) * 1000)
                        lastTold[roomId] = now()
                        noteTimes += now()
                        tellWhatWasRead(roomId)
                        // Before it looks again, so that nothing read at this moment is forgotten.
                        waiting -= roomId
                        if (withContext(io) { dao.room(roomId) }?.isReadDue != true) break
                    }
                }
            }
        }
    }

    private fun noteSeconds(): Long {
        noteTimes.removeAll { now() - it !in 0 until 3600 }
        val many = if (isServerOld.value) MANY_NOTES_OLD_SERVER else MANY_NOTES
        return when {
            noteTimes.size < many -> READ_NOTE_SECONDS
            noteTimes.size < 2 * many && !isServerOld.value -> MANY_NOTES_SECONDS
            else -> MOST_NOTES_SECONDS
        }
    }

    private suspend fun tellWhatWasRead(roomId: String) {
        val upTo = withContext(io) { readUpTo(roomId) }
        if (upTo == null) {
            withContext(io) { dao.setReadDue(roomId, false) }
        } else {
            squads()?.queue(roomId, Content.ChatRead(upTo.id, upTo.time), now())
        }
    }

    /**
     * The newest message of somebody else before the first unread one. An older message that arrived late is still
     * unread, and nobody may think otherwise.
     */
    private fun readUpTo(roomId: String): ChatRow? = database.inTransaction {
        val unread = dao.firstUnread(roomId)
        if (unread == null) {
            dao.lastReadUpTo(roomId, Long.MAX_VALUE, 0, 0)
        } else {
            dao.lastReadUpTo(roomId, unread.time, unread.id.session, unread.id.seq)
        }
    }

    /** Tells a squad that a trek with it has started or ended, also if the app was closed in between. */
    private suspend fun tellAboutTreks() {
        val squads = squads() ?: return
        combine(isRecording, squads.trekCompany, squads.rooms, ::Triple).collect { (isRecording, company, rooms) ->
            val told = withContext(io) { dao.roomsOnTrek() }
            for (roomId in told) {
                if (company != TrekCompany.OneSquad(roomId)) {
                    squads.queue(roomId, Content.ChatTrek(false, ownName()), now())
                }
            }
            val roomId = (company as? TrekCompany.OneSquad)?.roomId?.takeIf { it in rooms && it !in told }
            if (isRecording && roomId != null) {
                squads.queue(roomId, Content.ChatTrek(true, ownName()), now())
            }
        }
    }
}
