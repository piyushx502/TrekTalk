package com.trektalk.shared.presentation.trek

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class TrekState(
    /** The trek being recorded, or one that was interrupted. */
    val current: TrekView? = null,
    val isRecording: Boolean = false,
    val isGpsOn: Boolean = true,
    /** A trek cannot be finished during an SOS, because recording keeps the position coming. */
    val isSosActive: Boolean = false,
    /** A place the map should show, instead of following this phone. */
    val focus: Place? = null,
    val whereabouts: Whereabouts,
)

/** The map and the trek that is being recorded. */
class TrekViewModel(
    private val treks: TrekRepository,
    recorder: TrekRecorder,
    private val control: TrackingControl,
    sos: SosCenter,
    whereabouts: WhereaboutsSource,
) : ViewModel() {
    private val focus = MutableStateFlow<Place?>(null)
    private val current = treks.unfinished.asState(this, null)
    private val around = whereabouts.whereabouts.asState(this, whereabouts.unknown())

    private val recording = combine(current, recorder.isRecording, recorder.isGpsOn, sos.own, focus) {
            current,
            isRecording,
            isGpsOn,
            ownSos,
            focus,
        ->
        TrekState(current, isRecording, isGpsOn, ownSos != null, focus, around.value)
    }

    val state: StateFlow<TrekState> = combine(recording, around) { state, around ->
        state.copy(whereabouts = around)
    }
        .asState(
            this,
            TrekState(
                isRecording = recorder.isRecording.value,
                isSosActive = sos.own.value != null,
                whereabouts = around.value,
            ),
        )

    /** Starts a trek, or continues the unfinished one in its own mode. */
    fun start(mode: TrackingMode) = control.start(current.value?.trek?.mode ?: mode)

    fun finish() = control.finish()

    fun finishInterrupted() {
        viewModelScope.launch { treks.finishInterrupted() }
    }

    fun show(place: Place) {
        focus.value = place
    }

    fun followPhone() {
        focus.value = null
    }
}
