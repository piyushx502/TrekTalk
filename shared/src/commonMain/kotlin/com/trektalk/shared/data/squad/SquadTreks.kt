package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.message.TrekStep
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.SquadTrek
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.squad.TrekHistory
import com.trektalk.shared.domain.squad.TrekStatus
import com.trektalk.shared.domain.squad.TrekWordKind
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatRoom
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.MemberEntity
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.TrekNoteRow
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** So often a phone on a trek says that it is still there. */
private const val SIGN_SECONDS = 30 * 60L
private const val MINUTE_MILLIS = 60_000L

/** The two messages about the same start or end have the same time, unless the clock of the sender is fast. */
private const val SAME_SECONDS = 5L

/** Works out from what is saved which trek is running in a squad. Blocks. */
@Suppress("FunctionNaming") // Stands in for a constructor.
internal fun TrekHistory(
    roomId: String, notes: List<TrekNoteRow>, members: List<MemberEntity>, ownId: Long, now: Long,
) = TrekHistory(
    notes.filter { it.roomId == roomId }.map { it.toWord() }, ownId,
    members.filter { it.roomId == roomId }.map { it.senderId }.toSet() + ownId, now,
    members.filter { it.roomId == roomId }.associate { it.senderId to (it.lastSeen ?: 0) },
)

/**
 * The trek that is running in each squad, by roomId. While there is one, it looks again every minute, because silence
 * is news too. Without one there is nothing to wait for: only a new word can begin a trek.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun runningTreks(
    database: TrekDatabase, store: SquadStore, now: () -> Long,
): Flow<Map<String, SquadTrek>> = combine(
    database.trekNoteDao().observeAll(), database.memberDao().observeAll(), ::Pair,
).transformLatest { (notes, members) ->
    val rooms = notes.map { it.roomId }.distinct()
    do {
        val time = now()
        val running = rooms.mapNotNull { roomId ->
            TrekHistory(roomId, notes, members, store.senderId(roomId), time).running?.let { roomId to it }
        }.toMap()
        emit(running)
        if (running.isNotEmpty()) delay(MINUTE_MILLIS)
    } while (running.isNotEmpty())
}.distinctUntilChanged()

/**
 * Tells a squad about this phone's trek, and keeps what the others say about theirs. Nothing here starts or ends a
 * recording. Everything waits behind an SOS, because it is written and not urgent.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SquadTreks(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    private val store: SquadStore,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val isRecording: StateFlow<Boolean>,
    private val now: () -> Long = ::secondsNow,
) : SquadListener {
    private val notes = database.trekNoteDao()
    private val chat = database.chatDao()
    private val looks = MutableStateFlow(0)

    /** Two at once could tell the same thing twice. */
    private val lock = Mutex()

    init {
        scope.launch { tell() }
    }

    private suspend fun tell() {
        val squads = squads() ?: return
        val minutes = isRecording.transformLatest { isRecording ->
            emit(isRecording)
            while (isRecording) {
                delay(MINUTE_MILLIS)
                emit(true)
            }
        }
        combine(minutes, squads.trekCompany, squads.rooms, looks) { _, _, _, _ -> }.conflate().collect {
            lock.withLock { tellNow(squads) }
        }
    }

    /** Also what could not be told before, because the app was closed or had no squad key yet. */
    private suspend fun tellNow(squads: SquadRepository) {
        val company = squads.trekCompany.value
        val told = withContext(io) { chat.roomsOnTrek() }
        for (roomId in told) {
            if (company != TrekCompany.OneSquad(roomId)) finish(squads, roomId)
        }
        val roomId = (company as? TrekCompany.OneSquad)?.roomId?.takeIf { it in squads.roomIds } ?: return
        if (!isRecording.value) return
        if (roomId !in told) begin(squads, roomId) else stillHere(squads, roomId)
    }

    private suspend fun begin(squads: SquadRepository, roomId: String) {
        val time = now()
        val trek = withContext(io) { history(roomId).running }
        val content = if (trek == null) {
            val everybody = withContext(io) { database.memberDao().all(roomId) }.map { it.senderId }.toSet()
            Content.TrekStart(store.trekAsked?.intersect(everybody) ?: everybody, store.sentName)
        } else {
            noteOf(TrekStep.Joined, trek, since = time)
        }
        if (squads.queue(roomId, content, time) == null) return
        store.trekAsked = null
        squads.queue(roomId, Content.ChatTrek(true, store.sentName), time)
    }

    private suspend fun finish(squads: SquadRepository, roomId: String) {
        val time = now()
        val trek = withContext(io) { history(roomId).running }
        if (squads.queue(roomId, noteOf(TrekStep.Finished, trek), time) == null) return
        squads.queue(roomId, Content.ChatTrek(false, store.sentName), time)
    }

    private suspend fun stillHere(squads: SquadRepository, roomId: String) {
        val time = now()
        val last = withContext(io) { notes.lastSign(roomId, store.senderId(roomId)) }
        // Also if the clock was put back.
        if (last != null && time - last in 0 until SIGN_SECONDS) return
        val trek = withContext(io) { history(roomId).running }
        squads.queue(roomId, noteOf(TrekStep.StillHere, trek, since = trek?.ownSince ?: time), time)
    }

    private fun noteOf(step: TrekStep, trek: SquadTrek?, since: Long = trek?.ownSince ?: 0) =
        Content.TrekNote(step, trek?.starterId ?: 0, trek?.startedAt ?: 0, since, store.sentName)

    private val SquadTrek.ownSince: Long? get() = me?.takeIf { it.status == TrekStatus.OnTrek }?.since

    /** "Not now". The person can still join later. Works without signal, and goes on if the screen is closed. */
    suspend fun notComing(roomId: String) {
        scope.async {
            lock.withLock {
                val trek = withContext(io) { history(roomId).running }
                if (trek?.isOpen == true) squads()?.queue(roomId, noteOf(TrekStep.NotComing, trek), now())
            }
        }.await()
    }

    /** Waits until the server has all that this phone said about treks. */
    suspend fun untilSent() {
        database.messageDao().newestTrekNote().first { it == null }
    }

    /** Blocks. */
    private fun history(roomId: String) =
        TrekHistory(roomId, notes.all(roomId), database.memberDao().all(roomId), store.senderId(roomId), now())

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        // The phone has just left.
        if (squads()?.roomIds?.contains(roomId) == false) return
        val name = when (val content = message.content) {
            is Content.TrekStart -> content.name
            is Content.TrekNote -> content.name
            is Content.ChatTrek -> content.name
            else -> return
        }
        // They may have left again before this phone met them.
        if (name.isNotEmpty() && database.memberDao().all(roomId).none { it.senderId == message.id.senderId }) {
            chat.setName(roomId, message.id.senderId, name)
        }
        keep(roomId, message, null)
    }

    override fun queued(roomId: String, message: ReceivedMessage, outboxId: Long) {
        val content = message.content
        val step = (content as? Content.TrekNote)?.step
        if (content !is Content.TrekStart && content !is Content.ChatTrek && step == null) return
        chat.addRoom(ChatRoom(roomId))
        when {
            content is Content.TrekStart || step == TrekStep.Joined -> chat.setOnTrek(roomId, true)
            step == TrekStep.Finished -> chat.setOnTrek(roomId, false)
            // Without signal, only the newest one has to be sent.
            step == TrekStep.StillHere -> notes.waitingSigns(roomId).forEach(database.messageDao()::removeFromOutbox)
        }
        keep(roomId, message, outboxId)
    }

    private fun keep(roomId: String, message: ReceivedMessage, outboxId: Long?) {
        val note = message.toNote(roomId)?.copy(outboxId = outboxId) ?: return
        notes.add(note)
        if (note.kind == TrekWordKind.StillHere) notes.dropOldSigns(roomId, note.id.senderId)
        addLine(note, isMine = outboxId != null)
        val silent = history(roomId).silent.map { person ->
            ChatRow(
                roomId, MessageId(person.senderId, person.since.toInt(), 0), ChatKind.TrekSilent, person.time,
                person.time + KEEP_CHAT_SECONDS, isMine = person.senderId == store.senderId(roomId),
            )
        }
        // Whoever was heard again is not silent any more.
        val known = chat.ofKind(roomId, ChatKind.TrekSilent).associateBy { it.id }
        val wanted = silent.associateBy { it.id }
        for ((id, row) in known) if (wanted[id]?.time != row.time) chat.delete(roomId, id)
        silent.forEach(chat::add)
    }

    private fun ReceivedMessage.toNote(roomId: String): TrekNoteRow? = when (val content = content) {
        is Content.TrekStart ->
            TrekNoteRow(roomId, id, TrekWordKind.Started, time, asked = content.asked.joinToString(","))

        is Content.TrekNote -> {
            val kind = when (content.step) {
                TrekStep.Joined -> TrekWordKind.Joined
                TrekStep.NotComing -> TrekWordKind.NotComing
                TrekStep.Finished -> TrekWordKind.Finished
                TrekStep.StillHere -> TrekWordKind.StillHere
            }
            // The clock of the sender may be fast, and nothing can have begun later than now.
            val latest = maxOf(time, now())
            TrekNoteRow(
                roomId, id, kind, time, content.starterId, minOf(content.startedAt, latest),
                minOf(content.since, latest),
            )
        }

        is Content.ChatTrek ->
            TrekNoteRow(roomId, id, if (content.isStarted) TrekWordKind.OldStarted else TrekWordKind.OldEnded, time)

        else -> null
    }

    /** One line for each start and end, although it comes in two messages, in any order. */
    private fun addLine(note: TrekNoteRow, isMine: Boolean) {
        val kind = when (note.kind) {
            TrekWordKind.Started -> ChatKind.TrekStarted
            TrekWordKind.Joined -> ChatKind.TrekJoined
            TrekWordKind.Finished -> ChatKind.TrekEnded
            TrekWordKind.NotComing, TrekWordKind.StillHere -> return
            TrekWordKind.OldStarted, TrekWordKind.OldEnded -> null
        }
        val isEnd = note.kind == TrekWordKind.Finished || note.kind == TrekWordKind.OldEnded
        val same = notes.all(note.roomId).filter { other ->
            other.id.senderId == note.id.senderId && other.id != note.id &&
                other.time in note.time - SAME_SECONDS..note.time + SAME_SECONDS
        }
        if (kind == null) {
            val newer = if (isEnd) {
                setOf(TrekWordKind.Finished)
            } else {
                setOf(TrekWordKind.Started, TrekWordKind.Joined)
            }
            if (same.any { it.kind in newer }) return
        } else {
            val older = if (isEnd) TrekWordKind.OldEnded else TrekWordKind.OldStarted
            same.filter { it.kind == older }.forEach { chat.delete(note.roomId, it.id) }
        }
        val shown = kind ?: if (isEnd) ChatKind.TrekEnded else ChatKind.TrekStarted
        chat.add(ChatRow(note.roomId, note.id, shown, note.time, note.time + KEEP_CHAT_SECONDS, isMine))
    }

    override fun keyReceived(roomId: String) = looks.update { it + 1 }
    override fun sent(message: OutboxMessage) = Unit
    override fun notSent(type: MessageType) = Unit
}
