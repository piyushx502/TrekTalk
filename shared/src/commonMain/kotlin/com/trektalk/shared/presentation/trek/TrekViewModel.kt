package com.trektalk.shared.presentation.trek

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.phone.TrackingControl
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.OwnPicture
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.SquadTreks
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.scan
import kotlinx.coroutines.launch

/** A shorter gap is usual on a trek, and the phone connects again by itself. */
private const val UNREACHABLE_SECONDS = 10L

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

    /** Those with a trek that this phone is not on, the newest first. */
    val treksToJoin: List<SquadSummary>
        get() = squads.filter { it.trek?.isMine == false }.sortedByDescending { it.trek?.startedAt }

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
    /** The squad of the trek could not be reached for a while. False during an own SOS, which says so by itself. */
    val isSquadUnreachable: Boolean = false,
    /** The squad whose trek the user wants to join, until they have answered. Its trek may be over meanwhile. */
    val joiningRoomId: String? = null,
    /** This phone's own picture, for its place on the map. */
    val ownPicture: ByteArray? = null,
    /** The trek that was finished and saved just now, until its card is closed. */
    val saved: TrekView? = null,
)

/** The map and the trek that is being recorded. */
@OptIn(ExperimentalCoroutinesApi::class)
class TrekViewModel(
    private val treks: TrekRepository,
    private val recorder: TrekRecorder,
    private val control: TrackingControl,
    private val sos: SosCenter,
    whereabouts: WhereaboutsSource,
    private val squads: SquadRepository?,
    picture: OwnPicture? = null,
    private val squadTreks: SquadTreks? = null,
) : ViewModel() {
    private val focus = MutableStateFlow<Place?>(null)
    private val joining = MutableStateFlow<String?>(null)

    /** The trek that the user just asked to finish. */
    private val finishing = MutableStateFlow<Long?>(null)
    private val current = treks.unfinished.asState(this, null)
    private val around = whereabouts.whereabouts.asState(this, whereabouts.unknown())

    /** Null while nothing was finished. [End.view] is null if there was nothing to save, or if it was deleted. */
    private class End(val isOver: Boolean, val view: TrekView?)

    private val end = finishing.flatMapLatest { id ->
        if (id == null) {
            flowOf(null)
        } else {
            // Until it is read, it is not known to be over.
            treks.trek(id).map { End(it?.trek?.endedAt != null || it == null, it) }.onStart { emit(End(false, null)) }
        }
    }

    private val recording = combine(
        current, recorder.isRecording, recorder.isGpsOn, sos.own,
        combine(focus, joining, ::Pair),
    ) { current, isRecording, isGpsOn, ownSos, (focus, joining) ->
        TrekState(current, isRecording, isGpsOn, ownSos != null, focus, around.value, joiningRoomId = joining)
    }

    private val company = squads?.run {
        combine(summaries, trekCompany, lastCompany, isTrekSquadLost) { squads, chosen, last, isLost ->
            // Nobody is left in a squad that was deleted.
            Company(squads.filter { it.link != LinkState.SquadGone }, chosen, last, isLost)
        }
    } ?: flowOf(Company())

    /**
     * Measured during the whole recording and not only while a screen shows it. Otherwise somebody who takes out the
     * phone for a moment would never see that there is no connection.
     */
    private val isUnreachable = recorder.isRecording.flatMapLatest { isRecording ->
        if (isRecording && squads != null) squads.isTrekSquadUnreachable() else flowOf(false)
    }.asState(this, false, SharingStarted.Eagerly)

    private val withEnd = combine(recording, end) { state, end ->
        when {
            end == null || state.current != null -> state
            // The start must not flash up between the end of a trek and its card.
            !end.isOver -> null
            else -> state.copy(saved = end.view)
        }
    }.filterNotNull()

    val state: StateFlow<TrekState> = combine(
        withEnd, around, company, isUnreachable, picture?.bytes ?: flowOf(null),
    ) { state, around, company, isUnreachable, picture ->
        state.copy(
            whereabouts = around, company = company, ownPicture = picture,
            isSquadUnreachable = isUnreachable && state.isRecording && !state.isSosActive,
        )
    }
        .asState(
            this,
            TrekState(
                isRecording = recorder.isRecording.value,
                isSosActive = sos.own.value != null,
                whereabouts = around.value,
                company = Company(isKnown = squads == null),
                ownPicture = picture?.bytes?.value,
            ),
        )

    init {
        // An SOS needs the whole sheet, and its end does not bring the card back.
        viewModelScope.launch { sos.own.collect { if (it != null) closeSaved() } }
    }

    /**
     * Starts a trek with [company]. An unfinished one goes on in its mode, and with its company if it has one. [asked]
     * are the sender IDs of those who are asked to come, and null asks everybody.
     */
    fun start(mode: TrackingMode, company: TrekCompany = TrekCompany.OnlyMe, asked: Set<Long>? = null) {
        closeSaved()
        val unfinished = current.value?.trek
        if (unfinished == null || squads?.trekCompany?.value == null) squads?.chooseCompany(company, asked)
        control.start(unfinished?.mode ?: mode)
    }

    /** Only opens the question. Nothing is recorded or shared before the user has said yes there. */
    fun askToJoin(roomId: String) {
        joining.value = roomId
    }

    fun joinAnswered() {
        joining.value = null
    }

    /**
     * Goes on the trek of a squad. A recording that runs already goes on with this squad, and an interrupted one must
     * be continued or finished first. Nobody is asked again, even if that trek is over in this moment.
     */
    fun join(roomId: String, mode: TrackingMode) {
        if (sos.own.value != null) return
        val company = TrekCompany.OneSquad(roomId)
        when {
            recorder.isRecording.value -> changeCompany(company, emptySet())
            current.value == null -> start(mode, company, emptySet())
        }
    }

    fun notComing(roomId: String) {
        viewModelScope.launch { squadTreks?.notComing(roomId) }
    }

    /** For the running trek only. Not during an SOS, so that its positions keep coming as often as before. */
    fun changeMode(mode: TrackingMode) {
        if (sos.own.value != null || !recorder.isRecording.value) return
        val trek = current.value?.trek ?: return
        if (trek.mode != mode) control.changeMode(mode)
    }

    /** Not during an SOS, because the squad that got it has to follow it to the end. */
    fun changeCompany(company: TrekCompany, asked: Set<Long>? = null) {
        if (sos.own.value == null) squads?.chooseCompany(company, asked)
    }

    fun finish() {
        // An SOS keeps the trek going, and later nobody expects a card.
        if (sos.own.value == null) finishing.value = current.value?.trek?.id
        control.finish()
    }

    /** The card of the trek that was just saved goes away. The trek stays in History. */
    fun closeSaved() {
        finishing.value = null
    }

    fun finishInterrupted() {
        finishing.value = current.value?.trek?.id
        viewModelScope.launch { treks.finishInterrupted() }
    }

    fun show(place: Place) {
        focus.value = place
    }

    fun followPhone() {
        focus.value = null
    }
}

/** Begins anew with each choice, because it says nothing about another squad. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun SquadRepository.isTrekSquadUnreachable(): Flow<Boolean> = trekCompany.flatMapLatest { company ->
    val links: Flow<LinkState?> = if (company is TrekCompany.OneSquad) link(company.roomId) else flowOf(null)
    links.scan(false) { isCut, link ->
        when (link) {
            LinkState.NoConnection -> true
            // A new attempt is not a connection yet. The first one is not a loss either.
            LinkState.Connecting -> isCut
            else -> false
        }
    }
        .distinctUntilChanged()
        .mapLatest { isCut ->
            if (isCut) delay(UNREACHABLE_SECONDS * 1000)
            isCut
        }
}
