package com.trektalk.shared.data.squad

import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update

/** Live talk comes in pieces of half a second. After this long without one, it is over. */
private const val TALK_GAP_SECONDS = 3L

/** After photos were stopped so often to read missed SOS messages, one that is on its way may finish. */
private const val MOST_STOPS = 3
private const val CALM_SECONDS = 5 * 60L

/** Gives an SOS the whole line, whichever squad it goes to, and keeps photos behind it. One object for all squads. */
@OptIn(ExperimentalCoroutinesApi::class)
class Urgency(private val clock: () -> Long) {
    private val running = MutableStateFlow(0)

    /** Missed SOS messages are being read right after connecting. */
    private val catchingUp = MutableStateFlow(0)

    private var stops = 0
    private var lastStop = 0L

    /** Somebody looks whether there is a new SOS message. */
    private val looking = MutableStateFlow(0)

    /** When the last piece of live talk was sent or arrived. */
    private val lastTalk = MutableStateFlow<Long?>(null)

    private val isTalking: Flow<Boolean> = lastTalk.transformLatest { last ->
        val rest = last?.let { (it + TALK_GAP_SECONDS - clock()).coerceIn(0, TALK_GAP_SECONDS) } ?: 0
        if (rest > 0) {
            emit(true)
            delay(rest * 1000)
        }
        emit(false)
    }

    private val isBusy: Flow<Boolean> = combine(running, catchingUp, isTalking) { sending, reading, isTalking ->
        sending > 0 || reading > 0 || isTalking
    }

    suspend fun send(lane: Lane, action: suspend () -> Unit) = when (lane) {
        Lane.Urgent -> now(action)
        Lane.Photo -> whenCalm(action)
        else -> afterwards(action)
    }

    /** Sends an SOS message. */
    suspend fun now(send: suspend () -> Unit) = running.during(send)

    /**
     * Reads the SOS messages that this phone has missed. Photos in all squads stop for it. If connections break off
     * again and again, no photo would ever arrive, so after some stops it is only like [beforeNextPhoto] for a while.
     */
    suspend fun <T> beforePhotos(read: suspend () -> T): T = (if (mayStopPhotos()) catchingUp else looking).during(read)

    private fun mayStopPhotos(): Boolean {
        val time = clock()
        if (time - lastStop !in 0 until CALM_SECONDS) stops = 0
        if (stops == MOST_STOPS) return false
        stops++
        lastStop = time
        return true
    }

    /**
     * Looks for SOS messages, which happens every minute in each squad. No photo starts meanwhile, but one that is on
     * its way goes on: with a weak signal it can take over a minute, and would never arrive.
     */
    suspend fun <T> beforeNextPhoto(read: suspend () -> T): T = looking.during(read)

    /** A piece of live talk is sent or has arrived. */
    fun talk() {
        lastTalk.value = clock()
    }

    /** Waits for every SOS. If one comes meanwhile, [action] stops and starts again afterwards. */
    suspend fun <T> afterwards(action: suspend () -> T): T = running.map { it > 0 }.whenFalse(action)

    /** For photos: like [afterwards], and they also wait for missed SOS messages and for live talk. */
    suspend fun <T> whenCalm(action: suspend () -> T): T = isBusy.whenFalse {
        looking.first { it == 0 }
        action()
    }

    private suspend fun <T> MutableStateFlow<Int>.during(action: suspend () -> T): T {
        update { it + 1 }
        try {
            return action()
        } finally {
            update { it - 1 }
        }
    }

    private suspend fun <T> Flow<Boolean>.whenFalse(action: suspend () -> T): T =
        distinctUntilChanged().transformLatest { if (!it) emit(action()) }.first()
}
