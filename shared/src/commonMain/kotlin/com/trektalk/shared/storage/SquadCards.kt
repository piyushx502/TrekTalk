package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadPicture
import com.trektalk.shared.domain.squad.usualColor
import kotlinx.coroutines.flow.Flow

/** How a squad looks in the list. [isPinned] and [isMuted] are only this phone's. */
@Entity(tableName = "squad_cards")
class SquadCard(
    @PrimaryKey val roomId: String,
    /** When something last happened, in Unix seconds. */
    val lastEvent: Long,
    val name: String = "",
    val color: Int? = null,
    val pictureVersion: Int = 0,
    val picture: ByteArray? = null,
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
) {
    fun toLook() = SquadLook(name, color ?: usualColor(roomId), picture?.let { SquadPicture(pictureVersion, it) })
}

/** Every change needs [add] before it, because a squad of an older version has no card yet. */
@Dao
interface SquadCardDao {
    @Query("SELECT * FROM squad_cards")
    fun observeAll(): Flow<List<SquadCard>>

    @Query("SELECT * FROM squad_cards WHERE roomId = :roomId")
    fun find(roomId: String): SquadCard?

    /** Does nothing if the squad has a card. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun add(card: SquadCard)

    @Query("UPDATE squad_cards SET name = :name, color = :color WHERE roomId = :roomId")
    fun setLook(roomId: String, name: String, color: Int)

    @Query("UPDATE squad_cards SET pictureVersion = :version, picture = :picture WHERE roomId = :roomId")
    fun setPicture(roomId: String, version: Int, picture: ByteArray?)

    @Query("UPDATE squad_cards SET isPinned = :isPinned WHERE roomId = :roomId")
    fun setPinned(roomId: String, isPinned: Boolean)

    @Query("UPDATE squad_cards SET isMuted = :isMuted WHERE roomId = :roomId")
    fun setMuted(roomId: String, isMuted: Boolean)

    @Query("UPDATE squad_cards SET lastEvent = :time WHERE roomId = :roomId AND lastEvent < :time")
    fun happened(roomId: String, time: Long)

    @Query("DELETE FROM squad_cards WHERE roomId = :roomId")
    fun delete(roomId: String)
}
