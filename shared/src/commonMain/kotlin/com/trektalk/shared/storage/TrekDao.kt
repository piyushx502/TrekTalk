package com.trektalk.shared.storage

import androidx.room.*
import com.trektalk.shared.domain.trek.TrackingMode
import kotlinx.coroutines.flow.Flow

/** The first position can be some seconds old, which says nothing about the clock. */
private const val LEAST_CLOCK_ERROR_MILLIS = 60_000L

/** More than this is rather a wrong date from GPS than a wrong clock. */
private const val MOST_CLOCK_ERROR_MILLIS = 2 * 24 * 60 * 60 * 1000L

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

    @Query("SELECT EXISTS(SELECT 1 FROM treks WHERE id = :trekId AND endedAt IS NULL)")
    fun isUnfinished(trekId: Long): Boolean

    /** All of them or none. False if the trek is already over, because then nothing may be added to it. */
    @Transaction
    fun insertIfUnfinished(trekId: Long, points: List<TrackPointEntity>): Boolean {
        if (!isUnfinished(trekId)) return false
        points.forEach(::insertPoint)
        return true
    }

    @Query("SELECT time FROM track_points WHERE trekId = :trekId ORDER BY id LIMIT 1")
    fun firstPointTime(trekId: Long): Long?

    @Query("SELECT MAX(time) FROM track_points WHERE trekId = :trekId")
    fun lastPointTime(trekId: Long): Long?

    @Query("UPDATE treks SET startedAt = :startedAt, endedAt = :endedAt WHERE id = :trekId")
    fun setTimes(trekId: Long, startedAt: Long, endedAt: Long)

    @Query("DELETE FROM treks WHERE id = :trekId")
    fun deleteTrek(trekId: Long)

    /**
     * Deletes a trek that is over, and with it its points, all at once. A trek that is still recorded or was
     * interrupted stays. Returns the number of treks that are gone.
     */
    @Query("DELETE FROM treks WHERE id = :trekId AND endedAt IS NOT NULL")
    fun deleteFinishedTrek(trekId: Long): Int

    @Query("UPDATE treks SET mode = :mode WHERE endedAt IS NULL")
    fun setMode(mode: TrackingMode)

    /** Returns the unfinished trek if there is one, so a second start can never split a trek. */
    @Transaction
    fun resumeOrStart(now: Long, mode: TrackingMode): TrekEntity =
        findUnfinished() ?: TrekEntity(startedAt = now, mode = mode).let {
            it.copy(id = insertTrek(it))
        }

    /**
     * Finishes the unfinished trek. An interrupted trek ends at its last saved point, not now.
     * A trek without any point has nothing to show and is removed.
     *
     * The phone's clock can be wrong, but the times of the points come from GPS. So a point from before the start shows
     * that the clock was fast, and by how much. A last point from after the end shows that it was slow.
     */
    @Transaction
    fun finish(now: Long, interrupted: Boolean) {
        val trek = findUnfinished() ?: return
        val firstPoint = firstPointTime(trek.id)
        val lastPoint = lastPointTime(trek.id)
        if (firstPoint == null || lastPoint == null) {
            deleteTrek(trek.id)
            return
        }
        val fastBy = (trek.startedAt - firstPoint)
            .takeIf { it in LEAST_CLOCK_ERROR_MILLIS..MOST_CLOCK_ERROR_MILLIS } ?: 0
        // Only a trek that ends now can show it. It did not begin after its first point, whatever the clock says.
        val slowBy = (lastPoint - now)
            .takeIf { !interrupted && it in LEAST_CLOCK_ERROR_MILLIS..MOST_CLOCK_ERROR_MILLIS } ?: 0
        val startedAt = if (slowBy > 0 && fastBy == 0L) {
            (trek.startedAt + slowBy).coerceAtMost(maxOf(firstPoint, trek.startedAt))
        } else {
            trek.startedAt - fastBy
        }
        val endedAt = when {
            interrupted -> lastPoint

            // Nobody has corrected the clock on the way, so it is still fast.
            now - fastBy >= lastPoint -> now - fastBy

            else -> maxOf(now, lastPoint)
        }
        setTimes(trek.id, startedAt, maxOf(endedAt, startedAt))
    }
}
