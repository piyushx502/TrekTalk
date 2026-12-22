package com.trektalk.shared.data.squad

import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.markers
import com.trektalk.shared.domain.trek.TrackPoint
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart

private const val POSITION_MILLIS = 3_000L

/** Where this phone and everyone else is at [now], in Unix seconds. */
data class Whereabouts(val now: Long, val position: TrackPoint? = null, val markers: List<Marker> = emptyList())

/** Keeps looking for as long as somebody collects. */
class WhereaboutsSource(
    squads: SquadRepository?,
    sos: SosCenter,
    treks: TrekRepository,
    io: CoroutineContext,
    private val now: () -> Long = ::secondsNow,
) {
    private val time: Flow<Long> = flow {
        while (true) {
            emit(now())
            delay(1_000)
        }
    }

    /** Where this phone is. */
    val position: Flow<TrackPoint?> = flow {
        while (true) {
            emit(treks.lastPosition())
            delay(POSITION_MILLIS)
        }
    }.flowOn(io)

    private val markers: Flow<List<Marker>> = combine(
        squads?.positions ?: flowOf(emptyList()),
        squads?.members ?: flowOf(emptyList()),
        sos.alerts,
        time,
        ::markers,
    )

    val whereabouts: Flow<Whereabouts> =
        combine(
            time,
            position.onStart {
                emit(null)
            },
            markers.onStart { emit(emptyList()) }, ::Whereabouts,
        )

    fun unknown() = Whereabouts(now())
}
