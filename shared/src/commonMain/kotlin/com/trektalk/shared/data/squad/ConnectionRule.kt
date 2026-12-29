package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.sos.OwnSos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

/** Turning the phone or briefly opening another app should not cause a reconnect. */
private const val LEAVE_MILLIS = 5_000L

/**
 * How long "I am safe" or an answer to an SOS keeps a phone connected that is not used any more. There is an end,
 * because a message to a squad that was deleted would wait forever.
 */
private const val URGENT_MILLIS = 15 * 60_000L

/** The same for an answer about a trek, which is worth less of the battery. */
private const val ANSWER_MILLIS = 60_000L

/** The app is on screen, records a trek or follows its own SOS, so Android lets it run. Right from the first value. */
fun isAppOpen(
    isVisible: Flow<Boolean>, isRecording: Flow<Boolean>, isFollowingSos: Flow<Boolean> = flowOf(false),
): Flow<Boolean> = combine(onScreen(isVisible), isRecording, isFollowingSos) { visible, recording, following ->
    visible || recording || following
}.distinctUntilChanged()

/** Only leaving takes a while. An app that was never visible, because Android has started it, says so at once. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun onScreen(isVisible: Flow<Boolean>): Flow<Boolean> = flow {
    var wasVisible = false
    emitAll(
        isVisible.transformLatest { visible ->
            if (wasVisible && !visible) delay(LEAVE_MILLIS)
            wasVisible = visible
            emit(visible)
        },
    )
}

/**
 * The phone is connected while the app is on screen, a trek is being recorded, or its own SOS is active, and for a
 * while if a message about an SOS still waits. [newestUrgent] is the ID of the newest of those, or null. The same goes
 * for a [newestAnswer] about a trek, which can be given without opening the app.
 */
fun shouldConnect(
    isVisible: Flow<Boolean>, isRecording: Flow<Boolean>, ownSos: Flow<OwnSos?>,
    newestUrgent: Flow<Long?> = flowOf(null), newestAnswer: Flow<Long?> = flowOf(null),
): Flow<Boolean> {
    val isWaiting = combine(
        isWaiting(newestUrgent, URGENT_MILLIS), isWaiting(newestAnswer, ANSWER_MILLIS),
    ) { urgent, answer -> urgent || answer }
    return combine(onScreen(isVisible), isRecording, ownSos, isWaiting) { visible, recording, own, waiting ->
        visible || recording || own != null || waiting
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun isWaiting(newest: Flow<Long?>, millis: Long): Flow<Boolean> =
    newest.distinctUntilChanged().transformLatest { id ->
        emit(id != null)
        if (id != null) {
            delay(millis)
            emit(false)
        }
    }.onStart { emit(false) } // The other reasons must not wait for the storage.
