package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import kotlinx.coroutines.flow.Flow

/** Somebody else's talk. [time] is when it was spoken, in Unix seconds. */
@Entity(tableName = "voice_messages", primaryKeys = ["roomId", "senderId", "talkId"])
class VoiceMessage(
    val roomId: String,
    val senderId: Long,
    val talkId: Long,
    val name: String?,
    val time: Long,
    val lengthMillis: Int,
    val sound: ByteArray,
    val state: RecordingState,
)

@Dao
interface VoiceDao {
    @Query(
        "SELECT roomId, senderId, talkId, name, time, lengthMillis, state FROM voice_messages " +
            "WHERE roomId = :roomId AND state IN ('New', 'Played') ORDER BY time DESC, talkId",
    )
    fun observeMissed(roomId: String): Flow<List<MissedTalk>>

    @Query(
        "SELECT roomId, senderId, talkId, name, time, lengthMillis, state FROM voice_messages " +
            "WHERE state IN ('New', 'Played') ORDER BY time DESC, talkId",
    )
    fun observeAllMissed(): Flow<List<MissedTalk>>

    @Query(
        "SELECT roomId, senderId, talkId, name, time, lengthMillis, state FROM voice_messages " +
            "WHERE state IN ('New', 'Played')",
    )
    fun missed(): List<MissedTalk>

    /** Does nothing if the talk is already known. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(message: VoiceMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun replace(message: VoiceMessage)

    @Query("SELECT sound FROM voice_messages WHERE roomId = :roomId AND senderId = :senderId AND talkId = :talkId")
    fun sound(roomId: String, senderId: Long, talkId: Long): ByteArray?

    @Query(
        "UPDATE voice_messages SET state = :to WHERE roomId = :roomId AND senderId = :senderId " +
            "AND talkId = :talkId AND state = :from",
    )
    fun change(roomId: String, senderId: Long, talkId: Long, from: RecordingState, to: RecordingState)

    @Query("SELECT state FROM voice_messages WHERE roomId = :roomId AND senderId = :senderId AND talkId = :talkId")
    fun state(roomId: String, senderId: Long, talkId: Long): RecordingState?

    @Query("DELETE FROM voice_messages WHERE roomId = :roomId AND senderId = :senderId AND talkId = :talkId")
    fun delete(roomId: String, senderId: Long, talkId: Long)

    /** After the app was closed in the middle of a talk. */
    @Query("UPDATE voice_messages SET state = 'New' WHERE state = 'Arriving'")
    fun listInterrupted()

    @Query("DELETE FROM voice_messages WHERE time < :time")
    fun deleteBefore(time: Long)

    @Query("DELETE FROM voice_messages WHERE roomId = :roomId")
    fun deleteAll(roomId: String)
}
