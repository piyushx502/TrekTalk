package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.trektalk.shared.domain.message.AcceptedMessages
import com.trektalk.shared.domain.message.MAX_AGE_SECONDS
import com.trektalk.shared.domain.message.MessageId

/** A locked message waiting to be sent. [createdAt] is in Unix seconds. */
@Entity(tableName = "outbox", indices = [Index("squadId")])
class OutboxMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val squadId: String,
    /** The code of a [MessageType]. */
    val type: Byte,
    val createdAt: Long,
    val message: ByteArray,
)

/** [time] is the sender's own time in Unix seconds, even if it is in the future. */
@Entity(
    tableName = "accepted_messages",
    primaryKeys = ["senderId", "session", "seq"],
    indices = [Index("time")],
)
data class AcceptedMessage(val senderId: Long, val session: Int, val seq: Int, val time: Long)

/** These functions block. Do not call them from the main thread. */
@Dao
interface MessageDao {
    @Insert
    fun addToOutbox(message: OutboxMessage): Long

    @Query("SELECT * FROM outbox WHERE squadId = :squadId ORDER BY id")
    fun outbox(squadId: String): List<OutboxMessage>

    /** Urgent are SOS messages: types 5 to 7. */
    @Query(
        "SELECT * FROM outbox WHERE squadId = :squadId AND (type BETWEEN 5 AND 7) = :urgent ORDER BY id LIMIT 1",
    )
    fun nextInOutbox(squadId: String, urgent: Boolean): OutboxMessage?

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

    /** Returns how many were deleted. */
    @Query("DELETE FROM outbox WHERE type = :type AND createdAt < :time")
    fun dropFromOutbox(type: Byte, time: Long): Int

    @Query("DELETE FROM outbox WHERE id = :id")
    fun removeFromOutbox(id: Long)

    /** Returns -1 if the message was accepted before. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addAccepted(message: AcceptedMessage): Long

    @Query("DELETE FROM accepted_messages WHERE time < :time")
    fun forgetAcceptedBefore(time: Long)
}

class StoredAcceptedMessages(private val database: TrekDatabase) : AcceptedMessages {
    override fun ifNew(id: MessageId, time: Long, action: () -> Unit): Boolean = database.inTransaction {
        val isNew = database.messageDao()
            .addAccepted(AcceptedMessage(id.senderId, id.session, id.seq, time)) != -1L
        if (isNew) action()
        isNew
    }

    /** Messages this old are refused anyway, so a copy cannot get in after its ID is forgotten. */
    fun forgetOld(now: Long) = database.messageDao().forgetAcceptedBefore(now - MAX_AGE_SECONDS)
}
