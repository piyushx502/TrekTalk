package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "own_sos")
data class OwnSosEntity(
    @PrimaryKey val sosId: Long,
    val startedAt: Long,
    val sentAt: Long? = null,
    val sentRoomId: String? = null,
    val endedAt: Long? = null,
    /** The squad has been told that it is over, or the message for that is waiting to be sent. */
    val endTold: Boolean = false,
) {
    fun toOwnSos() = OwnSos(sosId, startedAt, sentAt, sentRoomId, endedAt)
}

@Entity(tableName = "sos_answers", primaryKeys = ["sosId", "senderId"])
data class SosAnswerEntity(val sosId: Long, val senderId: Long, val name: String?) {
    fun toAnswer() = SosAnswer(sosId, senderId, name)
}

@Entity(tableName = "sos_alerts", primaryKeys = ["roomId", "senderId", "sosId"])
data class SosAlertEntity(
    val roomId: String,
    val senderId: Long,
    val sosId: Long,
    val name: String?,
    val time: Long,
    val alarmUntil: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val positionTime: Long? = null,
    val batteryPercent: Int? = null,
    val seen: Boolean = false,
    /** The sender has been told that it was seen, or the message for that is waiting to be sent. */
    val answered: Boolean = false,
    val endedAt: Long? = null,
    /** No longer shown. Kept for a while, so that a late copy does not bring it back. */
    val closed: Boolean = false,
) {
    fun toAlert() = SosAlert(
        roomId, senderId, sosId, name, time, alarmUntil, latitude, longitude, positionTime, batteryPercent,
        seen, endedAt,
    )
}

/** Functions that do not return a Flow block. */
@Dao
interface SosDao {
    @Query("SELECT * FROM own_sos WHERE endedAt IS NULL LIMIT 1")
    fun observeOwn(): Flow<OwnSosEntity?>

    @Query("SELECT * FROM own_sos WHERE endedAt IS NULL LIMIT 1")
    fun own(): OwnSosEntity?

    @Query("SELECT * FROM own_sos WHERE endedAt IS NOT NULL AND endTold = 0")
    fun observeUntoldEnds(): Flow<List<OwnSosEntity>>

    @Insert
    fun addOwn(sos: OwnSosEntity)

    @Query("DELETE FROM own_sos WHERE endedAt IS NOT NULL AND endTold = 1")
    fun deleteFinished()

    @Query("DELETE FROM sos_answers WHERE sosId NOT IN (SELECT sosId FROM own_sos)")
    fun deleteOldAnswers()

    /** Pressing the button again while an SOS is active changes nothing. */
    @Transaction
    fun startOwn(sos: OwnSosEntity) {
        if (own() != null) return
        deleteFinished()
        deleteOldAnswers()
        addOwn(sos)
    }

    @Query("UPDATE own_sos SET sentAt = :time, sentRoomId = :roomId WHERE sosId = :sosId")
    fun setSent(sosId: Long, time: Long, roomId: String)

    @Query("UPDATE own_sos SET endedAt = :time WHERE endedAt IS NULL")
    fun endOwn(time: Long)

    @Query("UPDATE own_sos SET endTold = 1 WHERE sosId = :sosId")
    fun setEndTold(sosId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addAnswer(answer: SosAnswerEntity)

    @Query("SELECT * FROM sos_answers WHERE sosId = :sosId ORDER BY rowid")
    fun observeAnswers(sosId: Long): Flow<List<SosAnswerEntity>>

    @Query("SELECT COUNT(*) FROM sos_answers WHERE sosId = :sosId")
    fun countAnswers(sosId: Long): Int

    @Query("SELECT * FROM sos_alerts WHERE closed = 0 ORDER BY time DESC")
    fun observeAlerts(): Flow<List<SosAlertEntity>>

    @Query("SELECT * FROM sos_alerts WHERE seen = 1 AND answered = 0")
    fun observeUnanswered(): Flow<List<SosAlertEntity>>

    @Query("SELECT * FROM sos_alerts WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun alert(roomId: String, senderId: Long, sosId: Long): SosAlertEntity?

    @Upsert
    fun save(alert: SosAlertEntity)

    @Query("UPDATE sos_alerts SET seen = 1 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun setSeen(roomId: String, senderId: Long, sosId: Long)

    @Query("UPDATE sos_alerts SET answered = 1 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun setAnswered(roomId: String, senderId: Long, sosId: Long)

    @Query("UPDATE sos_alerts SET closed = 1 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun close(roomId: String, senderId: Long, sosId: Long)

    /** A person has one SOS at a time. A new one replaces an older one that was never ended. */
    @Query(
        "UPDATE sos_alerts SET closed = 1 " +
            "WHERE roomId = :roomId AND senderId = :senderId AND sosId != :sosId AND time <= :time",
    )
    fun closeEarlier(roomId: String, senderId: Long, sosId: Long, time: Long)

    @Query("DELETE FROM sos_alerts WHERE time < :time")
    fun deleteAlertsBefore(time: Long)
}
