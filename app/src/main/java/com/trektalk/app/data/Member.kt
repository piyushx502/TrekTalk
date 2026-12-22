package com.trektalk.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Another member of the squad. [lastSeen] is when this phone last heard from them, in Unix seconds. */
@Entity(tableName = "members", primaryKeys = ["roomId", "senderId"])
data class Member(
    val roomId: String,
    val senderId: Long,
    val name: String,
    val batteryPercent: Int?,
    val lastSeen: Long,
)

@Dao
interface MemberDao {
    @Query("SELECT * FROM members WHERE roomId = :roomId ORDER BY name COLLATE NOCASE, senderId")
    fun observe(roomId: String): Flow<List<Member>>

    @Query("SELECT lastSeen FROM members WHERE roomId = :roomId AND senderId = :senderId")
    fun lastSeen(roomId: String, senderId: Long): Long?

    @Upsert
    fun save(member: Member)

    @Query("DELETE FROM members WHERE roomId = :roomId")
    fun deleteAll(roomId: String)
}
