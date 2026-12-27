package com.trektalk.shared.data.squad

import com.trektalk.shared.data.phone.Motion
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.Marker
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Position
import com.trektalk.shared.domain.squad.markers
import com.trektalk.shared.domain.trek.Hold
import com.trektalk.shared.domain.trek.TrackPoint
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn

private const val POSITION_MILLIS = 3_000L

/** Where this phone and everyone else is at [now], in Unix seconds. */
data class Whereabouts(val now: Long, val position: TrackPoint? = null, val markers: List<Marker> = emptyList())

/**
 * Keeps looking for as long as somebody collects. With a [scope] it looks only once for all who do, and without one
 * for each of them.
 */
class WhereaboutsSource(
    squads: SquadRepository?,
    sos: SosCenter,
    treks: TrekRepository,
    io: CoroutineContext,
    private val now: () -> Long = ::secondsNow,
    private val scope: CoroutineScope? = null,
    private val motion: Motion? = null,
) {
    private val time: Flow<Long> = flow {
        while (true) {
            emit(now())
            delay(1_000)
        }
    }

    /** Where this phone is, held while it is still. Only for showing: an SOS reads what was measured. */
    val position: Flow<TrackPoint?> = flow {
        val hold = Hold()
        motion?.listen(hold)
        try {
            while (true) {
                emit(treks.lastPosition()?.let { hold.next(it, motion?.isStill() == true) })
                delay(POSITION_MILLIS)
            }
        } finally {
            motion?.stop(hold)
        }
    }.flowOn(io).shared()

    /** Null until it was read. */
    private val people: Flow<Pair<List<Position>, List<Member>>?> = combine(
        squads?.positions ?: flowOf(emptyList<Position>()), squads?.members ?: flowOf(emptyList<Member>()),
    ) { positions, members -> positions to members }

    /** The first value is there at once, before anything was read. */
    val whereabouts: Flow<Whereabouts> = combine(
        time, position.onStart { emit(null) }, people.onStart { emit(null) }, sos.alerts,
    ) { now, position, people, alerts ->
        val found = people?.let { (positions, members) -> markers(positions, members, alerts, now) }
        Whereabouts(now, position, found.orEmpty())
    }.shared()

    fun unknown() = Whereabouts(now())

    /** What was found is forgotten when nobody looks any more, because it would be old by the next time. */
    private fun <T> Flow<T>.shared(): Flow<T> = scope?.let {
        shareIn(it, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)
    } ?: this
}
