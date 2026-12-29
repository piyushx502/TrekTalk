package com.trektalk.shared.storage

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import com.trektalk.shared.domain.message.AcceptedMessages
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageType
import kotlinx.coroutines.flow.Flow

/** A locked message waiting to be sent. [createdAt] is in Unix seconds. */
@Entity(tableName = "outbox", indices = [Index("squadId")])
class OutboxMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val squadId: String,
    /** The code of a [MessageType]. */
    val type: Byte,
    val createdAt: Long,
    val message: ByteArray,
    /** The server may have it: sending it has begun, and it was not refused. */
    @ColumnInfo(defaultValue = "0") val tried: Boolean = false,
)

/**
 * Each waits only for itself. [Written], [Voice] and [Photo] are the groups that the server counts separately. What is
 * in [Photo] is never read together, but one by one when it is wanted.
 */
enum class Lane {
    Urgent,
    Written,
    Voice,
    Photo,
    ;

    companion object {
        /** Without photos.sql, the server counts the note of a photo and a place as voice. */
        fun of(type: Byte, knowsPhotos: Boolean = true): Lane = when (MessageType.of(type)) {
            MessageType.Sos, MessageType.SosAck, MessageType.SosClear -> Urgent

            MessageType.ChatText, MessageType.ChatReaction, MessageType.ChatRead, MessageType.ChatDelete,
            MessageType.ChatTrek, MessageType.TrekStart, MessageType.TrekNote,
            -> Written

            MessageType.ChatPhoto, MessageType.ChatPlace -> if (knowsPhotos) Written else Voice

            MessageType.ChatPhotoData -> Photo

            else -> Voice
        }
    }
}

/** [time] is the sender's own time in Unix seconds, even if it is in the future. */
@Entity(
    tableName = "accepted_messages",
    primaryKeys = ["senderId", "session", "seq"],
    indices = [Index("time")],
)
data class AcceptedMessage(
    val senderId: Long,
    val session: Int,
    val seq: Int,
    val time: Long,
    /** Positions come so often that their IDs must be forgotten sooner than those of chat messages. */
    @ColumnInfo(defaultValue = "1296000") val keepSeconds: Long,
)

/** These functions block. Do not call them from the main thread. */
@Dao
interface MessageDao {
    @Insert
    fun addToOutbox(message: OutboxMessage): Long

    @Query("SELECT * FROM outbox WHERE squadId = :squadId ORDER BY id")
    fun outbox(squadId: String): List<OutboxMessage>

    /** The oldest message in this [Lane]. The numbers are the same as in [Lane.of]. */
    @Query(
        "SELECT * FROM outbox WHERE squadId = :squadId AND " +
            "CASE WHEN type BETWEEN 5 AND 7 THEN 'Urgent' WHEN type IN (9, 11, 12, 13, 14, 18, 19) THEN 'Written' " +
            "WHEN type IN (15, 16) AND :knowsPhotos THEN 'Written' WHEN type = 17 THEN 'Photo' " +
            "ELSE 'Voice' END = :lane ORDER BY id LIMIT 1",
    )
    fun nextInOutbox(squadId: String, lane: Lane, knowsPhotos: Boolean = true): OutboxMessage?

    /** Like [nextInOutbox], for sending it now. Nobody can take it back unnoticed after this. */
    @Transaction
    fun takeFromOutbox(squadId: String, lane: Lane, knowsPhotos: Boolean = true): OutboxMessage? =
        nextInOutbox(squadId, lane, knowsPhotos)?.also { setTried(it.id, true) }

    @Query("UPDATE outbox SET tried = :tried WHERE id = :id")
    fun setTried(id: Long, tried: Boolean)

    @Query("SELECT tried FROM outbox WHERE id = :id")
    fun wasTried(id: Long): Boolean?

    /** Only the newest of these messages matters. */
    @Query("DELETE FROM outbox WHERE type = :type AND squadId = :squadId AND id != :id")
    fun dropOthers(type: Byte, squadId: String, id: Long)

    /** Chat messages that are deleted everywhere by now. */
    @Query("DELETE FROM outbox WHERE type BETWEEN 9 AND 19 AND createdAt < :time")
    fun dropOldChat(time: Long)

    @Query("DELETE FROM outbox WHERE type = :type")
    fun dropFromOutbox(type: Byte)

    @Query("DELETE FROM outbox WHERE type = :type AND squadId = :squadId")
    fun dropFromOutbox(type: Byte, squadId: String)

    @Query("DELETE FROM outbox WHERE squadId = :squadId")
    fun clearOutbox(squadId: String)

    @Query("UPDATE outbox SET message = :message WHERE id = :id")
    fun replaceInOutbox(id: Long, message: ByteArray)

    @Query("SELECT COUNT(*) FROM outbox WHERE type = :type")
    fun countInOutbox(type: Byte): Int

    @Query("SELECT COUNT(*) FROM outbox WHERE type = :type AND squadId = :squadId")
    fun countInOutbox(type: Byte, squadId: String): Int

    /** The ID of the newest waiting message about an SOS, which is [Lane.Urgent]. Null if there is none. */
    @Query("SELECT MAX(id) FROM outbox WHERE type BETWEEN 5 AND 7")
    fun newestUrgent(): Flow<Long?>

    /** The ID of the newest waiting answer or other note about a trek of the squad. Null if there is none. */
    @Query("SELECT MAX(id) FROM outbox WHERE type = 19")
    fun newestTrekNote(): Flow<Long?>

    /** Returns how many were deleted. */
    @Query("DELETE FROM outbox WHERE type = :type AND createdAt < :time")
    fun dropFromOutbox(type: Byte, time: Long): Int

    @Query("DELETE FROM outbox WHERE id = :id")
    fun removeFromOutbox(id: Long)

    /** Returns -1 if the message was accepted before. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addAccepted(message: AcceptedMessage): Long

    @Query("DELETE FROM accepted_messages WHERE time < :now AND time + keepSeconds < :now")
    fun forgetAccepted(now: Long)
}

class StoredAcceptedMessages(private val database: TrekDatabase) : AcceptedMessages {
    override fun ifNew(id: MessageId, time: Long, keepSeconds: Long, action: () -> Unit): Boolean =
        database.inTransaction {
            val isNew = database.messageDao()
                .addAccepted(AcceptedMessage(id.senderId, id.session, id.seq, time, keepSeconds)) != -1L
            if (isNew) action()
            isNew
        }

    /** Messages this old are refused anyway, so a copy cannot get in after its ID is forgotten. */
    fun forgetOld(now: Long) = database.messageDao().forgetAccepted(now)
}
