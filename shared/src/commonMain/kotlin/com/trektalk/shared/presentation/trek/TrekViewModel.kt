package com.trektalk.shared.presentation.trek

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.Whereabouts
import com.trektalk.shared.data.squad.WhereaboutsSource
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.maps.Place
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** Who can come along on a trek. */
data class Company(
    val squads: List<SquadSummary> = emptyList(),
    /** Who the running trek is shared with. Null if nothing was chosen, for example when an SOS started it. */
    val chosen: TrekCompany? = null,
    /** What was chosen for the last trek. It is suggested for the next one. */
    val last: TrekCompany? = null,
    /** This phone is no longer in the squad of the running trek, so the user is asked again. */
    val isLost: Boolean = false,
    /** False for the moment until the squads are read. */
    val isKnown: Boolean = true,
) {
    val chosenSquad: SquadSummary? get() = squads.find { TrekCompany.OneSquad(it.roomId) == chosen }

    /** What is ticked when the question is opened. */
    val suggested: TrekCompany
        get() = listOfNotNull(chosen, last).firstOrNull { it == TrekCompany.OnlyMe || it in all }
            ?: all.firstOrNull() ?: TrekCompany.OnlyMe

    private val all: List<TrekCompany> get() = squads.map { TrekCompany.OneSquad(it.roomId) }
}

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
    val company: Company = Company(),
)

/** The map and the trek that is being recorded. */
class TrekViewModel(
    private val treks: TrekRepository,
    recorder: TrekRecorder,
    private val control: TrackingControl,
    private val sos: SosCenter,
    whereabouts: WhereaboutsSource,
    private val squads: SquadRepository?,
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

    private val company = squads?.run {
        combine(summaries, trekCompany, lastCompany, isTrekSquadLost) { squads, chosen, last, isLost ->
            // Nobody is left in a squad that was deleted.
            Company(squads.filter { it.link != LinkState.SquadGone }, chosen, last, isLost)
        }
    } ?: flowOf(Company())

    val state: StateFlow<TrekState> = combine(recording, around, company) { state, around, company ->
        state.copy(whereabouts = around, company = company)
    }
        .asState(
            this,
            TrekState(
                isRecording = recorder.isRecording.value,
                isSosActive = sos.own.value != null,
                whereabouts = around.value,
                company = Company(isKnown = squads == null),
            ),
        )

    /** Starts a trek with [company], or continues the unfinished one in its mode. If that has a company, it keeps it. */
    fun start(mode: TrackingMode, company: TrekCompany = TrekCompany.OnlyMe) {
        val unfinished = current.value?.trek
        if (unfinished == null || squads?.trekCompany?.value == null) squads?.chooseCompany(company)
        control.start(unfinished?.mode ?: mode)
    }

    /** Not during an SOS, because the squad that got it has to follow it to the end. */
    fun changeCompany(company: TrekCompany) {
        if (sos.own.value == null) squads?.chooseCompany(company)
    }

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
