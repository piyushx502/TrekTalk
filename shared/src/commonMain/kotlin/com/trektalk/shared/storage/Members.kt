package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "members", primaryKeys = ["roomId", "userId"])
data class MemberEntity(
    val roomId: String,
    val userId: String,
    val senderId: Long,
    val name: String,
    val role: Role,
    val batteryPercent: Int? = null,
    val lastSeen: Long? = null,
) {
    fun toMember() = Member(roomId, userId, senderId, name, role, batteryPercent, lastSeen)
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM members WHERE roomId = :roomId ORDER BY name COLLATE NOCASE, userId")
    fun observe(roomId: String): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members ORDER BY name COLLATE NOCASE, userId")
    fun observeAll(): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members WHERE roomId = :roomId")
    fun all(roomId: String): List<MemberEntity>

    @Upsert
    fun save(members: List<MemberEntity>)

    @Query("DELETE FROM members WHERE roomId = :roomId AND userId NOT IN (:userIds)")
    fun deleteOthers(roomId: String, userIds: List<String>)

    @Query("DELETE FROM members WHERE roomId = :roomId")
    fun deleteAll(roomId: String)
}
