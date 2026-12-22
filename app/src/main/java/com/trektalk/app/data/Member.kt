package com.trektalk.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The names are also used by the server. */
enum class Role {
    Creator,
    Admin,
    Member,
    ;

    /** May accept and decline requests and remove members. */
    val isInCharge: Boolean get() = this != Member

    companion object {
        /** An unknown role gets no extra buttons. */
        fun of(name: String): Role = entries.find { it.name.equals(name, ignoreCase = true) } ?: Member
    }
}

/**
 * Another member of the squad. [userId] is the server's ID and [senderId] the one in messages.
 * [lastSeen] is when this phone last heard from them, in Unix seconds. Null means never.
 */
@Entity(tableName = "members", primaryKeys = ["roomId", "userId"])
data class Member(
    val roomId: String,
    val userId: String,
    val senderId: Long,
    val name: String,
    val role: Role,
    val batteryPercent: Int? = null,
    val lastSeen: Long? = null,
)

@Dao
interface MemberDao {
    @Query("SELECT * FROM members WHERE roomId = :roomId ORDER BY name COLLATE NOCASE, userId")
    fun observe(roomId: String): Flow<List<Member>>

    @Query("SELECT * FROM members WHERE roomId = :roomId")
    fun all(roomId: String): List<Member>

    @Upsert
    fun save(members: List<Member>)

    @Query("DELETE FROM members WHERE roomId = :roomId AND userId NOT IN (:userIds)")
    fun deleteOthers(roomId: String, userIds: List<String>)

    @Query("DELETE FROM members WHERE roomId = :roomId")
    fun deleteAll(roomId: String)
}
