package com.trektalk.shared.data.trek

import com.trektalk.shared.data.phone.PhoneStatus
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.trackStats
import com.trektalk.shared.domain.trek.usablePoints
import com.trektalk.shared.storage.TrekDao
import com.trektalk.shared.storage.TrekEntity
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
    private val nowMillis: () -> Long = ::millisNow,
) {
    /** The trek being recorded, or one that was interrupted. */
    val unfinished: Flow<TrekView?> = dao.observeUnfinished().withPoints()

    val finished: Flow<List<Trek>> = dao.observeFinished().map { treks ->
        treks.map { it.toTrek() }
    }

    fun trek(trekId: Long): Flow<TrekView?> = dao.observeTrek(trekId).withPoints()

    suspend fun finishInterrupted() = withContext(io) {
        dao.finish(nowMillis(), interrupted = true)
    }

    private fun Flow<TrekEntity?>.withPoints(): Flow<TrekView?> = flatMapLatest { trek ->
        if (trek == null) {
            flowOf(null)
        } else {
            dao.observePoints(trek.id).conflate().map { saved ->
                val points = saved.map { it.toPoint() }
                TrekView(trek.toTrek(), usablePoints(points), trackStats(points))
            }
        }
    }.flowOn(background)

    /** The newest place this phone knows. Blocks. */
    fun lastPosition(): TrackPoint? {
        val known = phone.knownPlaces()
        val gps = listOfNotNull(dao.newestPoint()?.toPoint(), known.gps).maxByOrNull { it.time }
        val other = listOfNotNull(known.gps, known.other).maxByOrNull { it.time }
        return if (gps != null && (other == null || other.time - gps.time < GPS_PREFERRED_MILLIS)) gps else other
    }
}
