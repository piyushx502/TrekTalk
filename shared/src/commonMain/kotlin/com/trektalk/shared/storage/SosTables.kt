package com.trektalk.shared.storage

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "own_sos")
data class OwnSosEntity(
    @PrimaryKey val sosId: Long,
    val startedAt: Long,
    /** This and the next were used until version 0.8.0, when there was one squad. See [OwnSosSquadEntity]. */
    val sentAt: Long? = null,
    val sentRoomId: String? = null,
    val endedAt: Long? = null,
    /** Every squad has been told that it is over. Used until version 0.8.0. */
    val endTold: Boolean = false,
    /** Started on a trek with "Only me". No squad gets it. */
    @ColumnInfo(defaultValue = "0") val onlyContact: Boolean = false,
)

/** One squad that gets this phone's own SOS, and how far it got there. */
@Entity(tableName = "own_sos_squads", primaryKeys = ["sosId", "roomId"])
data class OwnSosSquadEntity(
    val sosId: Long,
    val roomId: String,
    /** When it was last stored on the server. */
    val sentAt: Long? = null,
    /**
     * The squad has been told that it is over, or the message for that is waiting to be sent. Also true for a squad
     * that the user left during the SOS.
     */
    val endTold: Boolean = false,
    /** This phone is not in the squad any more. Kept, so that the SOS does not look for new squads. */
    val left: Boolean = false,
)

@Entity(tableName = "sos_answers", primaryKeys = ["sosId", "senderId"])
data class SosAnswerEntity(
    val sosId: Long,
    val senderId: Long,
    val name: String?,
    /** Empty for answers from version 0.8.0 and earlier. */
    @ColumnInfo(defaultValue = "") val roomId: String = "",
    val userId: String? = null,
) {
    fun toAnswer() = SosAnswer(sosId, senderId, name, userId)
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
    /** The same person in every squad. */
    val userId: String? = null,
    /** When the oldest message about it was made. 0 for one that version 0.9 or earlier saved. */
    @ColumnInfo(defaultValue = "0") val startedAt: Long = time,
) {
    fun toAlert() = SosAlert(
        roomId, senderId, sosId, name, time, alarmUntil, latitude, longitude, positionTime, batteryPercent,
        seen, endedAt, userId,
    )
}

/**
 * What the chat of a squad says about one SOS. It is made from what is saved about the SOS, and stays when that is
 * deleted. [senderId] is 0 for the own SOS.
 */
@Entity(tableName = "sos_lines", primaryKeys = ["roomId", "senderId", "sosId"])
data class SosLineRow(
    val roomId: String,
    val senderId: Long,
    val sosId: Long,
    val isMine: Boolean,
    val name: String?,
    val startedAt: Long,
    /** The time of the newest message about it. */
    val lastAt: Long,
    /** Null until "I am safe" has arrived. */
    val endedAt: Long? = null,
)

/** With [canOpen], the SOS itself is still there and goes on. */
data class SosLine(@Embedded val row: SosLineRow, val canOpen: Boolean)

/** The lines about SOS in the chats. Functions that do not return a Flow block. */
@Dao
interface SosLineDao {
    /**
     * If only the end of an SOS arrived, there is nothing to tell. Then it is closed, and its two times are the same.
     */
    @Query(
        "INSERT OR IGNORE INTO sos_lines (roomId, senderId, sosId, isMine, name, startedAt, lastAt, endedAt) " +
            "SELECT roomId, senderId, sosId, 0, name, CASE startedAt WHEN 0 THEN time ELSE startedAt END, time, " +
            "endedAt FROM sos_alerts WHERE roomId IN (:rooms) AND time > :after " +
            "AND NOT (closed = 1 AND alarmUntil = 0 AND endedAt IS NOT NULL AND endedAt = time)",
    )
    fun addOthers(rooms: List<String>, after: Long)

    /** Only for the squads that have got it. */
    @Query(
        "INSERT OR IGNORE INTO sos_lines (roomId, senderId, sosId, isMine, name, startedAt, lastAt, endedAt) " +
            "SELECT s.roomId, 0, s.sosId, 1, NULL, o.startedAt, s.sentAt, o.endedAt " +
            "FROM own_sos_squads s JOIN own_sos o ON o.sosId = s.sosId " +
            "WHERE s.roomId IN (:rooms) AND s.sentAt IS NOT NULL AND s.`left` = 0 AND o.startedAt > :after",
    )
    fun addOwn(rooms: List<String>, after: Long)

    /** Leaves out what stays the same, because every row that is written makes the open chat read all its messages. */
    @Query(
        "UPDATE sos_lines SET (name, lastAt, endedAt) = (SELECT COALESCE(a.name, sos_lines.name), a.time, " +
            "COALESCE(sos_lines.endedAt, a.endedAt) FROM sos_alerts a WHERE $SAME_ALERT) " +
            "WHERE isMine = 0 AND EXISTS (SELECT 1 FROM sos_alerts a WHERE $SAME_ALERT " +
            "AND (a.time != lastAt OR (a.name IS NOT NULL AND a.name IS NOT sos_lines.name) " +
            "OR (a.endedAt IS NOT NULL AND sos_lines.endedAt IS NULL)))",
    )
    fun updateOthers()

    /** An own SOS is over as soon as this phone does not send it any more. */
    @Query(
        "UPDATE sos_lines SET endedAt = " +
            "COALESCE((SELECT o.endedAt FROM own_sos o WHERE o.sosId = sos_lines.sosId), :now) " +
            "WHERE isMine = 1 AND endedAt IS NULL " +
            "AND sosId NOT IN (SELECT o.sosId FROM own_sos o WHERE o.endedAt IS NULL)",
    )
    fun endOwn(now: Long)

    @Transaction
    fun refresh(rooms: List<String>, after: Long, now: Long) {
        addOthers(rooms, after)
        addOwn(rooms, after)
        updateOthers()
        endOwn(now)
    }

    @Query(
        "SELECT l.*, l.endedAt IS NULL AND CASE l.isMine WHEN 1 " +
            "THEN EXISTS (SELECT 1 FROM own_sos o WHERE o.sosId = l.sosId AND o.endedAt IS NULL) " +
            "ELSE EXISTS (SELECT 1 FROM sos_alerts a WHERE a.roomId = l.roomId AND a.senderId = l.senderId " +
            "AND a.sosId = l.sosId AND a.endedAt IS NULL) END AS canOpen " +
            "FROM sos_lines l WHERE l.roomId = :roomId AND l.startedAt > :after ORDER BY l.startedAt",
    )
    fun lines(roomId: String, after: Long): List<SosLine>

    @Query("DELETE FROM sos_lines WHERE startedAt <= :time")
    fun deleteOld(time: Long)

    /** Made while a clock was fast. They would stay too long. */
    @Query("UPDATE sos_lines SET startedAt = :now WHERE startedAt > :latest")
    fun bringBack(latest: Long, now: Long)
}

private const val SAME_ALERT =
    "a.roomId = sos_lines.roomId AND a.senderId = sos_lines.senderId AND a.sosId = sos_lines.sosId"

/** Functions that do not return a Flow block. */
@Dao
interface SosDao {
    @Query("SELECT * FROM own_sos WHERE endedAt IS NULL LIMIT 1")
    fun observeOwn(): Flow<OwnSosEntity?>

    @Query("SELECT * FROM own_sos WHERE endedAt IS NULL LIMIT 1")
    fun own(): OwnSosEntity?

    @Query("SELECT * FROM own_sos_squads WHERE sosId = :sosId AND `left` = 0 ORDER BY rowid")
    fun observeSquads(sosId: Long): Flow<List<OwnSosSquadEntity>>

    /** Also the squads this phone has left. */
    @Query("SELECT COUNT(*) FROM own_sos_squads WHERE sosId = :sosId")
    fun countSquads(sosId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addSquads(squads: List<OwnSosSquadEntity>)

    @Query(
        "SELECT s.* FROM own_sos_squads s JOIN own_sos o ON o.sosId = s.sosId " +
            "WHERE o.endedAt IS NOT NULL AND s.endTold = 0 AND s.`left` = 0",
    )
    fun observeUntoldEnds(): Flow<List<OwnSosSquadEntity>>

    /** Saved by version 0.8.0 or earlier. Its end was not told to the one squad of that time. */
    @Query(
        "SELECT * FROM own_sos WHERE endedAt IS NOT NULL AND endTold = 0 AND onlyContact = 0 " +
            "AND sosId NOT IN (SELECT sosId FROM own_sos_squads)",
    )
    fun endsWithoutSquads(): List<OwnSosEntity>

    @Insert
    fun addOwn(sos: OwnSosEntity)

    @Query(
        "DELETE FROM own_sos WHERE endedAt IS NOT NULL " +
            "AND sosId NOT IN (SELECT sosId FROM own_sos_squads WHERE endTold = 0 AND `left` = 0)",
    )
    fun deleteFinished()

    @Query("DELETE FROM own_sos_squads WHERE sosId NOT IN (SELECT sosId FROM own_sos)")
    fun deleteOldSquads()

    @Query("DELETE FROM sos_answers WHERE sosId NOT IN (SELECT sosId FROM own_sos)")
    fun deleteOldAnswers()

    /** Pressing the button again while an SOS is active changes nothing. Then this returns false. */
    @Transaction
    fun startOwn(sos: OwnSosEntity, roomIds: List<String>): Boolean {
        if (own() != null) return false
        deleteFinished()
        deleteOldAnswers()
        deleteOldSquads()
        addOwn(sos)
        addSquads(roomIds.map { OwnSosSquadEntity(sos.sosId, it) })
        return true
    }

    /** An SOS that only the emergency contact should get is now also for these squads. */
    @Transaction
    fun addSquadsToOwn(roomIds: List<String>) {
        val sos = own() ?: return
        addSquads(roomIds.map { OwnSosSquadEntity(sos.sosId, it) })
        comeBack(sos.sosId, roomIds)
        setForSquads(sos.sosId)
    }

    @Query(
        "SELECT COUNT(*) FROM own_sos_squads " +
            "WHERE sosId = :sosId AND roomId IN (:roomIds) AND `left` = 1 AND endTold = 1",
    )
    fun countTold(sosId: Long, roomIds: List<String>): Int

    /** The user left one of these squads during the SOS and is in it again. For the others there, this SOS is over. */
    @Transaction
    fun needsNewId(sosId: Long, roomIds: List<String>): Boolean =
        countActiveSquads(sosId) == 0 && countTold(sosId, roomIds) > 0

    @Query("UPDATE own_sos SET sosId = :newId WHERE sosId = :sosId")
    fun renumber(sosId: Long, newId: Long)

    /** Like [addSquadsToOwn], but as an SOS that nobody knows yet. */
    @Transaction
    fun tellAnew(sosId: Long, newId: Long, roomIds: List<String>) {
        if (own()?.sosId != sosId) return
        renumber(sosId, newId)
        deleteOldAnswers()
        deleteOldSquads()
        addSquadsToOwn(roomIds)
    }

    /** If no squad is left that gets the active SOS, these do. */
    @Transaction
    fun passOn(roomIds: List<String>) {
        val sos = own() ?: return
        if (!sos.onlyContact && countActiveSquads(sos.sosId) == 0) {
            addSquads(roomIds.map { OwnSosSquadEntity(sos.sosId, it) })
            comeBack(sos.sosId, roomIds)
        }
    }

    /** This phone was removed from these squads during the SOS and is in them again. */
    @Query(
        "UPDATE own_sos_squads SET `left` = 0, sentAt = NULL " +
            "WHERE sosId = :sosId AND roomId IN (:roomIds) AND `left` = 1 AND endTold = 0",
    )
    fun comeBack(sosId: Long, roomIds: List<String>)

    @Query("SELECT COUNT(*) FROM own_sos_squads WHERE sosId = :sosId AND `left` = 0")
    fun countActiveSquads(sosId: Long): Int

    @Query("UPDATE own_sos SET onlyContact = 0 WHERE sosId = :sosId")
    fun setForSquads(sosId: Long)

    @Query("UPDATE own_sos_squads SET sentAt = :time WHERE sosId = :sosId AND roomId = :roomId")
    fun setSent(sosId: Long, time: Long, roomId: String)

    @Query("UPDATE own_sos_squads SET `left` = 1 WHERE roomId = :roomId")
    fun setLeft(roomId: String)

    /** This phone hears nothing more from the squad. Copies that also came through another squad continue there. */
    @Query(
        "UPDATE sos_alerts SET closed = 1 WHERE roomId = :roomId AND EXISTS (SELECT 1 FROM sos_alerts other " +
            "WHERE other.userId = sos_alerts.userId AND other.sosId = sos_alerts.sosId " +
            "AND other.roomId != :roomId AND other.closed = 0)",
    )
    fun closeCopies(roomId: String)

    @Query(
        "SELECT s.* FROM own_sos_squads s JOIN own_sos o ON o.sosId = s.sosId " +
            "WHERE o.endedAt IS NULL AND s.roomId = :roomId AND s.`left` = 0",
    )
    fun activeIn(roomId: String): OwnSosSquadEntity?

    @Query("UPDATE own_sos SET endedAt = :time WHERE endedAt IS NULL")
    fun endOwn(time: Long)

    @Query("UPDATE own_sos_squads SET endTold = 1 WHERE sosId = :sosId AND roomId = :roomId")
    fun setEndTold(sosId: Long, roomId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addAnswer(answer: SosAnswerEntity)

    @Query("SELECT * FROM sos_answers WHERE sosId = :sosId ORDER BY rowid")
    fun observeAnswers(sosId: Long): Flow<List<SosAnswerEntity>>

    /** Answers without a squad are from version 0.8.0 and earlier. */
    @Query("SELECT COUNT(*) FROM sos_answers WHERE sosId = :sosId AND roomId IN (:roomId, '')")
    fun countAnswers(sosId: Long, roomId: String): Int

    @Query("SELECT * FROM sos_alerts WHERE closed = 0 ORDER BY time DESC")
    fun observeAlerts(): Flow<List<SosAlertEntity>>

    @Query("SELECT * FROM sos_alerts")
    fun allAlerts(): List<SosAlertEntity>

    @Query("SELECT * FROM sos_alerts WHERE seen = 1 AND answered = 0")
    fun observeUnanswered(): Flow<List<SosAlertEntity>>

    @Query("SELECT * FROM sos_alerts WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun alert(roomId: String, senderId: Long, sosId: Long): SosAlertEntity?

    /** Every copy of one SOS, if the person shares several squads with this phone. */
    @Query("SELECT * FROM sos_alerts WHERE userId = :userId AND sosId = :sosId")
    fun copies(userId: String, sosId: Long): List<SosAlertEntity>

    @Upsert
    fun save(alert: SosAlertEntity)

    @Query("UPDATE sos_alerts SET seen = 1 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun setSeen(roomId: String, senderId: Long, sosId: Long)

    @Query("UPDATE sos_alerts SET answered = 1 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun setAnswered(roomId: String, senderId: Long, sosId: Long)

    @Query("UPDATE sos_alerts SET closed = 1 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun close(roomId: String, senderId: Long, sosId: Long)

    /** It is shown again, because the user wants to see it. */
    @Query("UPDATE sos_alerts SET closed = 0 WHERE roomId = :roomId AND senderId = :senderId AND sosId = :sosId")
    fun reopen(roomId: String, senderId: Long, sosId: Long)

    /** A person has one SOS at a time. A new one replaces an older one that was never ended. */
    @Query(
        "UPDATE sos_alerts SET closed = 1 " +
            "WHERE roomId = :roomId AND senderId = :senderId AND sosId != :sosId AND time <= :time",
    )
    fun closeEarlier(roomId: String, senderId: Long, sosId: Long, time: Long)

    @Query("DELETE FROM sos_alerts WHERE time < :time")
    fun deleteAlertsBefore(time: Long)
}
