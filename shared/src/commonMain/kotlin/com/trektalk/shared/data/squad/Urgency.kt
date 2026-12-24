package com.trektalk.shared.data.squad

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update

/** Gives an SOS the whole line, whichever squad it goes to. One object for all squads. */
@OptIn(ExperimentalCoroutinesApi::class)
class Urgency {
    private val running = MutableStateFlow(0)

    /** Sends an SOS message. */
    suspend fun now(send: suspend () -> Unit) {
        running.update { it + 1 }
        try {
            send()
        } finally {
            running.update { it - 1 }
        }
    }

    /** Waits for every SOS. If one comes meanwhile, [action] stops and starts again afterwards. */
    suspend fun <T> afterwards(action: suspend () -> T): T =
        running.map { it > 0 }.distinctUntilChanged().transformLatest { isUrgent -> if (!isUrgent) emit(action()) }
            .first()
}
