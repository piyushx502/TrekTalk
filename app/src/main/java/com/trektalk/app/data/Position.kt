package com.trektalk.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import com.trektalk.shared.domain.message.Moment
import kotlinx.coroutines.flow.Flow

/**
 * The last known place of another member. [time] is when they were there and [sentAt] when they sent it, both in
 * Unix seconds.
 */
@Entity(tableName = "positions", primaryKeys = ["roomId", "senderId"])
data class Position(
    val roomId: String,
    val senderId: Long,
    val session: Int,
    val seq: Int,
    val sentAt: Long,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val bearing: Float?,
    val batteryPercent: Int?,
) {
    val moment: Moment get() = Moment(session, seq, sentAt)
}

@Dao
interface PositionDao {
    @Query("SELECT * FROM positions WHERE roomId = :roomId")
    fun observe(roomId: String): Flow<List<Position>>

    @Query("SELECT * FROM positions WHERE roomId = :roomId AND senderId = :senderId")
    fun find(roomId: String, senderId: Long): Position?

    @Upsert
    fun save(position: Position)

    @Query("DELETE FROM positions WHERE roomId = :roomId")
    fun deleteAll(roomId: String)
}
