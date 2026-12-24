package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.sos.OwnSos
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformLatest

/** Turning the phone or briefly opening another app should not cause a reconnect. */
private const val LEAVE_MILLIS = 5_000L

/** The app is on screen or records a trek, so Android lets it run. Its first value is already right. */
@OptIn(ExperimentalCoroutinesApi::class)
fun isAppOpen(isVisible: Flow<Boolean>, isRecording: Flow<Boolean>): Flow<Boolean> {
    val onScreen = flow {
        var wasVisible = false
        emitAll(
            isVisible.transformLatest { visible ->
                if (wasVisible && !visible) delay(LEAVE_MILLIS)
                wasVisible = visible
                emit(visible)
            },
        )
    }
    return combine(onScreen, isRecording) { visible, recording -> visible || recording }.distinctUntilChanged()
}

/** The phone is connected while the app is on screen, a trek is being recorded, or its own SOS is active. */
@OptIn(ExperimentalCoroutinesApi::class)
fun shouldConnect(isVisible: Flow<Boolean>, isRecording: Flow<Boolean>, ownSos: Flow<OwnSos?>): Flow<Boolean> {
    val onScreen = isVisible.transformLatest { visible ->
        if (!visible) delay(LEAVE_MILLIS)
        emit(visible)
    }
    return combine(onScreen, isRecording, ownSos) { visible, recording, own ->
        visible || recording || own != null
    }
}
