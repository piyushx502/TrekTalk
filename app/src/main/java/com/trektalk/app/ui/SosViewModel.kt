package com.trektalk.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.data.OwnSos
import com.trektalk.app.data.SosAlert
import com.trektalk.app.data.SosAnswer
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.squad.Marker
import com.trektalk.app.squad.markers
import com.trektalk.shared.domain.crypto.Invite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class Place(val latitude: Double, val longitude: Double)

/** The SOS of this phone and of others, and where everyone is. */
class SosViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TrekTalkApplication
    private val sos = app.sos
    private val squads = app.squads
    private val mutableEmergencyNumber = MutableStateFlow(app.emergencyNumber)

    val own: StateFlow<OwnSos?> = sos.own
    val answers: StateFlow<List<SosAnswer>> = sos.answers.share(emptyList())
    val alerts: StateFlow<List<SosAlert>> = sos.alerts
    val invite: StateFlow<Invite?> = (squads?.invite ?: flowOf(null)).share(null)
    val emergencyNumber: StateFlow<String> = mutableEmergencyNumber.asStateFlow()

    /** In Unix seconds. */
    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis() / 1000)
            delay(1_000)
        }
    }.share(System.currentTimeMillis() / 1000)

    /** Where this phone is. */
    val position: StateFlow<TrackPoint?> = flow {
        while (true) {
            emit(app.lastPosition())
            delay(3_000)
        }
    }.flowOn(Dispatchers.IO).share(null)

    val markers: StateFlow<List<Marker>> = combine(
        squads?.positions ?: flowOf(emptyList()), squads?.members ?: flowOf(emptyList()), sos.alerts, now, ::markers,
    ).share(emptyList())

    /** A place the map should show, instead of following this phone. */
    val focus = MutableStateFlow<Place?>(null)

    fun start() = sos.start()
    fun end() = sos.end()
    fun seen(alert: SosAlert) = sos.seen(alert)
    fun close(alert: SosAlert) = sos.close(alert)

    fun setEmergencyNumber(number: String) {
        app.emergencyNumber = number
        mutableEmergencyNumber.value = number
    }

    private fun <T> Flow<T>.share(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
}
