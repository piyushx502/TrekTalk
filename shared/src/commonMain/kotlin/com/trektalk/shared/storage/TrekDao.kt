package com.trektalk.shared.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.trektalk.shared.domain.trek.TrackingMode
import kotlinx.coroutines.flow.Flow

/** Functions that do not return a Flow block, and are called from the tracking thread. */
@Dao
interface TrekDao {
    @Query("SELECT * FROM treks WHERE endedAt IS NULL ORDER BY id DESC LIMIT 1")
    fun observeUnfinished(): Flow<TrekEntity?>

    @Query("SELECT * FROM treks WHERE endedAt IS NOT NULL ORDER BY startedAt DESC")
    fun observeFinished(): Flow<List<TrekEntity>>

    @Query("SELECT * FROM treks WHERE id = :trekId")
    fun observeTrek(trekId: Long): Flow<TrekEntity?>

    @Query("SELECT * FROM track_points WHERE trekId = :trekId ORDER BY id")
    fun observePoints(trekId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE trekId = :trekId ORDER BY id")
    fun points(trekId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM treks WHERE endedAt IS NULL ORDER BY id DESC LIMIT 1")
    fun findUnfinished(): TrekEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM treks WHERE endedAt IS NULL)")
    suspend fun hasUnfinished(): Boolean

    @Query("SELECT * FROM track_points ORDER BY id DESC LIMIT 1")
    fun newestPoint(): TrackPointEntity?

    @Insert
    fun insertTrek(trek: TrekEntity): Long

    @Insert
    fun insertPoint(point: TrackPointEntity)

    @Query("SELECT MAX(time) FROM track_points WHERE trekId = :trekId")
    fun lastPointTime(trekId: Long): Long?

    @Query("UPDATE treks SET endedAt = :endedAt WHERE id = :trekId")
    fun setEnded(trekId: Long, endedAt: Long)

    @Query("DELETE FROM treks WHERE id = :trekId")
    fun deleteTrek(trekId: Long)

    /** Returns the unfinished trek if there is one, so a second start can never split a trek. */
    @Transaction
    fun resumeOrStart(now: Long, mode: TrackingMode): TrekEntity =
        findUnfinished() ?: TrekEntity(startedAt = now, mode = mode).let {
            it.copy(id = insertTrek(it))
        }

    /**
     * Finishes the unfinished trek. An interrupted trek ends at its last saved point, not now.
     * A trek without any point has nothing to show and is removed.
     */
    @Transaction
    fun finish(now: Long, interrupted: Boolean) {
        val trek = findUnfinished() ?: return
        val lastPoint = lastPointTime(trek.id)
        when {
            lastPoint == null -> deleteTrek(trek.id)
            interrupted -> setEnded(trek.id, maxOf(lastPoint, trek.startedAt))
            else -> setEnded(trek.id, maxOf(now, trek.startedAt))
        }
    }
}
