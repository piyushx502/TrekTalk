package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.DELETE_FOR_ALL_SECONDS
import com.trektalk.shared.domain.chat.EventKind
import com.trektalk.shared.domain.chat.Quote
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReactionCount
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.chat.foldForSearch
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatLine
import com.trektalk.shared.storage.ChatReactionRow
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.ChatState
import com.trektalk.shared.storage.Heard
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.withContext

/** A long chat shows this many of its newest messages first, and all of them a moment later. */
private const val FIRST_LINES = 200
private const val MOST_HITS = 200

/** Nothing here changes by itself faster than this: what can still be deleted, and what is too old to be shown. */
private const val TICK_MILLIS = 10 * 60_000L

/** Turns what is saved into what the screens show. */
internal class ChatReader(
    private val database: TrekDatabase,
    private val store: SquadStore,
    /** Where messages wait because the server takes no more for now. */
    private val usedUp: StateFlow<Set<Pair<String, Lane>>>,
    private val io: CoroutineContext,
    private val now: () -> Long,
) {
    private val dao = database.chatDao()

    /** Everyone's name by squad and sender. Whoever is in the squad is called by the newest name. */
    private val names: Flow<Map<Pair<String, Long>, String>> =
        combine(dao.observePeople(), database.memberDao().observeAll()) { people, members ->
            people.associate { (it.roomId to it.senderId) to it.name } +
                members.associate { (it.roomId to it.senderId) to it.name }
        }.distinctUntilChanged()

    private val ticks = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MILLIS)
        }
    }

    /** Emits at once, and then whenever something in a chat may look different. */
    private fun changes(): Flow<Lines> {
        val tables = database.invalidationTracker.createFlow(
            "chat_messages", "chat_sounds", "chat_reactions", "chat_receipts", "chat_rooms", "outbox",
        )
        return combine(tables, names, usedUp, ticks) { _, names, usedUp, _ -> Lines(names, usedUp) }.conflate()
    }

    fun content(roomId: String): Flow<ChatContent> {
        var isFirst = true
        return changes().transform { lines ->
            if (isFirst) {
                val most = maxOf(FIRST_LINES, dao.countUnread(roomId, now()) + FIRST_LINES / 4)
                if (dao.count(roomId, now()) > most) emit(lines.content(roomId, most))
                isFirst = false
            }
            emit(lines.content(roomId, null))
        }.distinctUntilChanged().flowOn(io)
    }

    val previews: Flow<Map<String, ChatPreview>> = changes().map { lines ->
        val now = now()
        dao.roomIds().associateWith { roomId ->
            val last = dao.newestLines(roomId, now, 1).singleOrNull()
            ChatPreview(roomId, last?.let { lines.entry(it, emptyList()) }, dao.countUnread(roomId, now))
        }
    }.distinctUntilChanged().flowOn(io)

    fun readBy(roomId: String, id: MessageId): Flow<ReadBy> = combine(
        database.invalidationTracker.createFlow("chat_receipts", "chat_people", "members"), names,
    ) { _, names ->
        val lines = Lines(names, emptySet())
        val readers = dao.readers(roomId, id)
        val joined = dao.people(roomId).associate { it.senderId to it.joinedAt }
        val time = dao.find(roomId, id)?.time ?: 0
        // Whoever joined later never gets the message.
        val others = database.memberDao().all(roomId).map { it.senderId }
            .filter { it !in readers && (joined[it] ?: 0) <= time }
        fun List<Long>.people() = map { lines.person(roomId, it, isMe = false) }.sortedBy { it.name.lowercase() }
        ReadBy(readers.people(), others.people())
    }.distinctUntilChanged().flowOn(io)

    suspend fun search(words: String): List<ChatHit> = withContext(io) {
        val all = foldForSearch(words).split(' ', '\n', '\t').filter { it.isNotEmpty() }.distinct()
            .sortedByDescending { it.length }
        if (all.isEmpty()) return@withContext emptyList()
        val rest = all.drop(3)
        // More words than the question to the database has room for are compared here.
        val found = dao.search(
            all[0], all.getOrElse(1) { "" }, all.getOrElse(2) { "" }, now(),
            if (rest.isEmpty()) MOST_HITS else Int.MAX_VALUE,
        ).filter { line -> rest.isEmpty() || foldForSearch(line.row.text.orEmpty()).let { t -> rest.all { it in t } } }
        val people = found.map { it.row.roomId }.distinct().flatMap { roomId ->
            dao.people(roomId).map { (roomId to it.senderId) to it.name } +
                database.memberDao().all(roomId).map { (roomId to it.senderId) to it.name }
        }
        val lines = Lines(people.toMap(), usedUp.value)
        found.take(MOST_HITS).mapNotNull { line ->
            val id = line.row.id
            val reactions = dao.reactions(line.row.roomId, id.senderId, id.session, id.seq)
            (lines.entry(line, reactions) as? ChatEntry.Message)?.let { ChatHit(line.row.roomId, it) }
        }
    }

    private inner class Lines(
        private val names: Map<Pair<String, Long>, String>, private val usedUp: Set<Pair<String, Lane>>,
    ) {
        /** With [most], only the newest ones. */
        fun content(roomId: String, most: Int?): ChatContent = database.inTransaction {
            val now = now()
            val lines = if (most == null) dao.lines(roomId, now) else dao.newestLines(roomId, now, most).asReversed()
            val known = lines.associateBy { it.row.id }
            val reactions = dao.reactions(roomId).groupBy { it.target }
            val unread = lines.filter { !it.row.isRead }
            ChatContent(
                entries = lines.map { line ->
                    entry(line, reactions[line.row.id].orEmpty()) { known[it] ?: dao.line(roomId, it) }
                },
                firstUnread = unread.firstOrNull()?.row?.id,
                unread = unread.size,
            )
        }

        fun entry(
            line: ChatLine, reactions: List<ChatReactionRow>,
            find: (MessageId) -> ChatLine? = { dao.line(line.row.roomId, it) },
        ): ChatEntry {
            val row = line.row
            event(row)?.let { return it }
            return ChatEntry.Message(
                id = row.id,
                time = row.time,
                person = person(row.roomId, row.id.senderId, row.isMine),
                body = body(line),
                quote = row.replyTo?.let { quote(it, find(it)) },
                reactions = if (row.isDeleted) emptyList() else count(reactions),
                state = if (row.isMine) state(line) else null,
                canDeleteForAll = row.isMine && !row.isDeleted && now() - row.time < DELETE_FOR_ALL_SECONDS,
            )
        }

        /** Null for a message. The name is null if this phone's own user did it. */
        private fun event(row: ChatRow): ChatEntry.Event? {
            val kind = when (row.kind) {
                ChatKind.Text, ChatKind.Voice, ChatKind.LiveTalk -> return null
                ChatKind.Joined -> EventKind.Joined
                ChatKind.Left -> EventKind.Left
                ChatKind.TrekStarted -> EventKind.TrekStarted
                ChatKind.TrekEnded -> EventKind.TrekEnded
                ChatKind.Gap -> EventKind.Gap
            }
            val name = if (row.isMine || kind == EventKind.Gap) {
                null
            } else {
                row.text ?: names[row.roomId to row.id.senderId]
            }
            return ChatEntry.Event(row.time, kind, name)
        }

        fun person(roomId: String, senderId: Long, isMe: Boolean) =
            ChatPerson(senderId, if (isMe) store.name else names[roomId to senderId].orEmpty(), isMe)

        private fun body(line: ChatLine): ChatBody {
            val row = line.row
            return when {
                row.isDeleted -> ChatBody.Deleted

                row.kind == ChatKind.Text -> ChatBody.Text(row.text.orEmpty())

                else -> ChatBody.Voice(
                    seconds = ((row.lengthMillis + 999) / 1000),
                    bars = row.bars?.map { (it.toInt() and 0xFF) / 255f }.orEmpty(),
                    isLiveTalk = row.kind == ChatKind.LiveTalk,
                    isNew = !row.isMine && row.heard == Heard.New,
                    isMissing = !line.hasSound,
                )
            }
        }

        private fun quote(id: MessageId, original: ChatLine?): Quote {
            val row = original?.row?.takeIf { it.kind.isMessage } ?: return Quote(id, null, null)
            return Quote(id, person(row.roomId, row.id.senderId, row.isMine), body(original))
        }

        private fun count(reactions: List<ChatReactionRow>): List<ReactionCount> {
            val people = reactions.groupBy({ it.reaction }, { person(it.roomId, it.personId, it.isMine) })
            return Reaction.entries.mapNotNull { reaction -> people[reaction]?.let { ReactionCount(reaction, it) } }
        }

        private fun state(line: ChatLine): SendState = when (line.row.state) {
            ChatState.Here, ChatState.Stored -> if (line.hasReader) SendState.Read else SendState.Sent

            ChatState.NoKey -> SendState.Waiting

            ChatState.Refused -> SendState.Failed

            ChatState.Queued -> when {
                !line.isInOutbox -> SendState.Failed
                (line.row.roomId to line.row.lane) in usedUp -> SendState.WaitingForAllowance
                else -> SendState.Waiting
            }
        }
    }
}

/** Deleting is something written, whatever is deleted. */
private val ChatRow.lane: Lane get() = if (kind == ChatKind.Text || isDeleted) Lane.Written else Lane.Voice
