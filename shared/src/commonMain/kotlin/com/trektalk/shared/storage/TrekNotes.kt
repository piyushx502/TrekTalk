package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.squad.TrekWord
import com.trektalk.shared.domain.squad.TrekWordKind
import kotlinx.coroutines.flow.Flow

/** What somebody said about a trek of the squad. Never a position. See [TrekWord]. */
@Entity(tableName = "trek_notes", primaryKeys = ["roomId", "senderId", "session", "seq"])
data class TrekNoteRow(
    val roomId: String,
    @Embedded val id: MessageId,
    val kind: TrekWordKind,
    val time: Long,
    val starterId: Long = 0,
    val startedAt: Long = 0,
    val since: Long = 0,
    /** The sender IDs with commas between them. */
    val asked: String = "",
    /** Only for this phone's own. */
    val outboxId: Long? = null,
) {
    fun toWord() = TrekWord(
        id, kind, time, starterId, startedAt, since, asked.split(',').mapNotNull { it.toLongOrNull() }.toSet(),
    )
}

/** Functions that do not return a Flow block. */
@Dao
interface TrekNoteDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(note: TrekNoteRow)

    @Query("SELECT * FROM trek_notes")
    fun observeAll(): Flow<List<TrekNoteRow>>

    @Query("SELECT * FROM trek_notes WHERE roomId = :roomId")
    fun all(roomId: String): List<TrekNoteRow>

    @Query("SELECT MAX(time) FROM trek_notes WHERE roomId = :roomId AND senderId = :senderId")
    fun lastSign(roomId: String, senderId: Long): Long?

    /** Only the newest one of each person matters. */
    @Query(
        "DELETE FROM trek_notes WHERE roomId = :roomId AND senderId = :senderId AND kind = 'StillHere' " +
            "AND time < (SELECT MAX(time) FROM trek_notes " +
            "WHERE roomId = :roomId AND senderId = :senderId AND kind = 'StillHere')",
    )
    fun dropOldSigns(roomId: String, senderId: Long)

    /** Those that wait although a newer one is there. */
    @Query(
        "SELECT n.outboxId FROM trek_notes n JOIN outbox o ON o.id = n.outboxId " +
            "WHERE n.roomId = :roomId AND n.kind = 'StillHere' AND o.tried = 0",
    )
    fun waitingSigns(roomId: String): List<Long>

    @Query("DELETE FROM trek_notes WHERE time <= :time")
    fun deleteOld(time: Long)

    /** Made while the clock of this phone was fast. */
    @Query(
        "UPDATE trek_notes SET time = MIN(time, :now), startedAt = MIN(startedAt, :now), since = MIN(since, :now) " +
            "WHERE time > :latest OR startedAt > :latest OR since > :latest",
    )
    fun bringBack(latest: Long, now: Long)
}
