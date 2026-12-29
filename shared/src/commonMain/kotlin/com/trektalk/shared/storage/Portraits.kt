package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import com.trektalk.shared.domain.squad.Portrait
import kotlinx.coroutines.flow.Flow

/** The pictures of the other members. An empty [picture] is one that could not be opened, so it is not loaded again. */
@Entity(tableName = "portraits", primaryKeys = ["roomId", "userId"])
class PortraitEntity(val roomId: String, val userId: String, val version: Long, val picture: ByteArray) {
    fun toPortrait() = picture.takeIf { it.isNotEmpty() }?.let { Portrait(version, it) }
}

@Dao
interface PortraitDao {
    @Query("SELECT * FROM portraits")
    fun observeAll(): Flow<List<PortraitEntity>>

    @Query("SELECT * FROM portraits WHERE roomId = :roomId")
    fun all(roomId: String): List<PortraitEntity>

    @Upsert
    fun save(portrait: PortraitEntity)

    @Query("DELETE FROM portraits WHERE roomId = :roomId AND userId = :userId")
    fun delete(roomId: String, userId: String)

    @Query("DELETE FROM portraits WHERE roomId = :roomId")
    fun deleteAll(roomId: String)
}
