package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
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

/** Tells the others what was read on this phone, but not too often. */
internal class ReadNotes(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    private val isServerOld: StateFlow<Boolean>,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val now: () -> Long,
) {
    private val dao = database.chatDao()
    private val noteTimes = ArrayDeque<Long>()

    suspend fun run() {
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
                        tell(roomId)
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

    private suspend fun tell(roomId: String) {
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
    fun readUpTo(roomId: String): ChatRow? = database.inTransaction {
        val unread = dao.firstUnread(roomId)
        if (unread == null) {
            dao.lastReadUpTo(roomId, Long.MAX_VALUE, 0, 0)
        } else {
            dao.lastReadUpTo(roomId, unread.time, unread.id.session, unread.id.seq)
        }
    }
}
