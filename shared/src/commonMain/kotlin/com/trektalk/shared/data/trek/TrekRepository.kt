package com.trektalk.shared.data.trek

import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.*
import com.trektalk.shared.storage.*
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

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
        val isDeleted = change { dao.deleteFinishedTrek(trekId) > 0 } ?: false
        if (isDeleted) known.update { it - trekId }
        return isDeleted
    }

    /** If it fails, the trek stays interrupted and can be finished later. */
    suspend fun finishInterrupted() {
        change {
            saveWaiting()
            dao.finish(nowMillis(), interrupted = true)
        } ?: return
        onTrekOver()
    }

    /** Gives what [action] gives, or null if nothing could be saved because the storage is full. */
    private suspend fun <T> change(action: () -> T): T? = try {
        withContext(io) { action() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: RuntimeException) {
        null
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
