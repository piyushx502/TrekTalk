package com.trektalk.shared.data.trek

import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.measured
import com.trektalk.shared.domain.trek.statsOf
import com.trektalk.shared.domain.trek.trekSummary
import com.trektalk.shared.domain.trek.usablePoints
import com.trektalk.shared.storage.TrackPointEntity
import com.trektalk.shared.storage.TrekDao
import com.trektalk.shared.storage.TrekEntity
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** A place from GPS is preferred unless another one is this much newer, because GPS is far more exact. */
private const val GPS_PREFERRED_MILLIS = 120_000

/** The saved treks, and where this phone is. */
@OptIn(ExperimentalCoroutinesApi::class)
class TrekRepository(
    private val dao: TrekDao,
    private val phone: PhoneStatus,
    private val io: CoroutineContext,
    private val background: CoroutineContext,
    private val onTrekOver: () -> Unit = {},
    /** Saves the points that the recorder still keeps in memory, or fails. */
    private val saveWaiting: () -> Unit = {},
    private val nowMillis: () -> Long = ::millisNow,
) {
    /** The trek being recorded, or one that was interrupted. */
    val unfinished: Flow<TrekView?> = dao.observeUnfinished().withPoints()

    /** A finished trek never changes, so what was worked out once is kept. */
    private val known = MutableStateFlow<Map<Long, FinishedTrek>>(emptyMap())

    /** The newest first. They are there at once, and get their summaries one after the other. */
    val finished: Flow<List<FinishedTrek>> = dao.observeFinished().transformLatest { saved ->
        val treks = saved.map { it.toTrek() }
        fun now() = treks.map { known.value[it.id] ?: FinishedTrek(it) }
        emit(now())
        for (trek in treks) {
            if (trek.id in known.value) continue
            val points = withContext(io) { dao.points(trek.id) }.map { it.toPoint() }
            known.update { it + (trek.id to FinishedTrek(trek, trekSummary(points))) }
            emit(now())
        }
    }.conflate().flowOn(background)

    /** What the list already knew about a trek. */
    fun known(trekId: Long): FinishedTrek? = known.value[trekId]

    fun trek(trekId: Long): Flow<TrekView?> = dao.observeTrek(trekId).withPoints()

    /** False if it could not be deleted, or is not over yet. */
    suspend fun delete(trekId: Long): Boolean {
        val isDeleted = try {
            withContext(io) { dao.deleteFinishedTrek(trekId) > 0 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            false // The storage is full. The trek stays.
        }
        if (isDeleted) known.update { it - trekId }
        return isDeleted
    }

    suspend fun finishInterrupted() {
        try {
            withContext(io) {
                saveWaiting()
                dao.finish(nowMillis(), interrupted = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            return // The storage is full. The trek stays interrupted, and can be finished later.
        }
        onTrekOver()
    }

    private fun Flow<TrekEntity?>.withPoints(): Flow<TrekView?> = distinctUntilChanged().flatMapLatest { trek ->
        when {
            trek == null -> flowOf(null)

            // Nothing is added to it any more, but each point of the next trek would make a Flow read it again.
            trek.endedAt != null -> flowOf(view(trek, withContext(io) { dao.points(trek.id) }))

            else -> dao.observePoints(trek.id).conflate().map { view(trek, it) }
        }
    }.flowOn(background)

    private fun view(trek: TrekEntity, saved: List<TrackPointEntity>): TrekView {
        val usable = usablePoints(saved.map { it.toPoint() })
        return TrekView(trek.toTrek(), usable, statsOf(usable))
    }

    /** The trek that has not ended, read once. Blocks. */
    fun unfinishedNow(): TrekView? = dao.findUnfinished()?.let { view(it, dao.points(it.id)) }

    /** Measured for an SOS without a trek. Only kept in memory, and only the newest one. */
    private val sosPosition = MutableStateFlow<TrackPoint?>(null)

    fun setSosPosition(point: TrackPoint?) {
        sosPosition.value = point
    }

    /** The newest place this phone knows, where it was measured. An SOS sends it. Blocks. */
    fun lastPosition(): TrackPoint? {
        val known = phone.knownPlaces()
        val own = listOfNotNull(dao.newestPoint()?.toPoint()?.measured(), sosPosition.value)
        val gps = (own + listOfNotNull(known.gps)).maxByOrNull { it.time }
        val other = known.other
        return if (gps != null && (other == null || other.time - gps.time < GPS_PREFERRED_MILLIS)) gps else other
    }
}
