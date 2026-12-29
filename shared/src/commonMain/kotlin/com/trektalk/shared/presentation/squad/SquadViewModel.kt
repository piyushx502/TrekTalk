package com.trektalk.shared.presentation.squad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.squad.OwnPicture
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.Watching
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class SquadState(
    /** False if this build has no server. */
    val isSetUp: Boolean = true,
    /** This phone's own name. */
    val name: String = "",
    /** In the order of the list: the squad of the running trek, the pinned ones, then the others. */
    val squads: List<SquadSummary> = emptyList(),
    /** Who the trek is shared with. Null if nothing was chosen. */
    val company: TrekCompany? = null,
    /** The squad that hears this phone now. Null if talking is not possible. */
    val talkRoomId: String? = null,
    /** The check number of this phone's own request while it waits to be accepted, or null. */
    val waitingNumber: String? = null,
    val notice: SquadNotice? = null,
    /** An invite that was scanned, pasted or opened, and still has to be confirmed. */
    val offered: Invite? = null,
    val isBusy: Boolean = false,
    val isRecording: Boolean = false,
    /** The squads that an SOS of this phone goes to. */
    val sosRoomIds: Set<String> = emptySet(),
    /** False for the moment until the squads are read. */
    val isKnown: Boolean = true,
    /** This phone's own picture. */
    val ownPicture: ByteArray? = null,
) {
    /** The squad of the running trek, or null. */
    val trekSquad: SquadSummary?
        get() = (company as? TrekCompany.OneSquad)?.takeIf { isRecording }?.let { squad(it.roomId) }

    /** Somebody wants to join one of the squads. */
    val hasRequests: Boolean get() = squads.any { it.requests.isNotEmpty() }

    fun squad(roomId: String?): SquadSummary? = squads.find { it.roomId == roomId }
}

sealed interface SquadEffect {
    data class ShowProblem(val problem: SquadProblem) : SquadEffect
    data object InviteNotValid : SquadEffect
    data object AlreadyInSquad : SquadEffect

    /** The invite can be shown now. */
    data class Created(val roomId: String) : SquadEffect
    data class LookSaved(val roomId: String) : SquadEffect
}

class SquadViewModel(
    private val squads: SquadRepository?, recorder: TrekRecorder, picture: OwnPicture? = null,
    ownSos: Flow<OwnSos?> = flowOf(null),
) : ViewModel() {
    private class Asking(
        val name: String,
        val waitingNumber: String?,
        val notice: SquadNotice?,
        val offered: Invite?,
        val isBusy: Boolean,
    )

    private val offered = MutableStateFlow<Invite?>(null)
    private val isBusy = MutableStateFlow(false)
    private val mutableEffects = Channel<SquadEffect>(Channel.BUFFERED)
    val effects: Flow<SquadEffect> = mutableEffects.receiveAsFlow()

    val state: StateFlow<SquadState> = if (squads == null) {
        MutableStateFlow(SquadState(isSetUp = false))
    } else {
        val waitingNumber = squads.attempt.map { attempt ->
            attempt?.let { MemberCard(it.phoneKeys.publicKey, 0, "").checkNumber }
        }
        combine(
            combine(squads.name, waitingNumber, squads.notice, offered, isBusy, ::Asking),
            squads.summaries, squads.trekCompany, squads.talksTo, recorder.isRecording,
        ) { asking, summaries, company, talkRoomId, isRecording ->
            SquadState(
                true, asking.name, summaries, company, talkRoomId, asking.waitingNumber, asking.notice, asking.offered,
                asking.isBusy, isRecording,
            )
        }.combine(picture?.bytes ?: flowOf(null)) { state, own -> state.copy(ownPicture = own) }
            .combine(ownSos) { state, sos -> state.copy(sosRoomIds = sos?.squads.orEmpty().map { it.roomId }.toSet()) }
            .asState(this, SquadState(name = squads.name.value, isKnown = false), SharingStarted.Eagerly)
    }

    fun setName(name: String) {
        if (name.encodeToByteArray().size <= MAX_NAME_BYTES) squads?.setName(name)
    }

    /** What is on screen: the list, and the squad whose details are open. Requests are then looked for more often. */
    fun setWatching(list: Boolean, roomId: String? = null) {
        squads?.setWatching(Watching(list, roomId))
    }

    /** Takes any text that has an invite in it. */
    fun offerInvite(text: String) {
        val found = Invite.find(text)
        when {
            found == null -> show(SquadEffect.InviteNotValid)
            squads != null && found.roomId in squads.roomIds -> show(SquadEffect.AlreadyInSquad)
            else -> offered.value = found
        }
    }

    fun declineInvite() {
        offered.value = null
    }

    /** [SquadEffect.Created] follows, also if only the name could not be saved. */
    fun create(name: String, color: Int) = run {
        val created = create(name, color)
        created.roomId?.let { show(SquadEffect.Created(it)) }
        created.problem
    }

    /** [SquadEffect.LookSaved] follows if it worked. */
    fun setLook(roomId: String, name: String, color: Int, picture: PictureChange) = run {
        setLook(roomId, name, color, picture).also { if (it == null) show(SquadEffect.LookSaved(roomId)) }
    }

    fun setPinned(roomId: String, isPinned: Boolean) = change { setPinned(roomId, isPinned) }
    fun setMuted(roomId: String, isMuted: Boolean) = change { setMuted(roomId, isMuted) }

    /** Asks to join the offered squad. An earlier request to another one is taken back. */
    fun ask() {
        if (isBusy.value) return
        val invite = offered.value ?: return
        offered.value = null
        run { ask(invite) }
    }

    fun cancelRequest() = run {
        cancelRequest()
        null
    }
    fun leave(roomId: String) = run {
        leave(roomId)
        null
    }
    fun accept(roomId: String, request: JoinRequest) = run { accept(roomId, request) }
    fun decline(roomId: String, request: JoinRequest) = run { decline(roomId, request) }
    fun remove(member: Member) = run { remove(member) }
    fun setAdmin(member: Member, isAdmin: Boolean) = run { setAdmin(member, isAdmin) }

    fun noticeSeen() {
        squads?.noticeSeen()
    }

    private fun show(effect: SquadEffect) {
        mutableEffects.trySend(effect)
    }

    /** For what is only on this phone and cannot fail. */
    private fun change(action: suspend SquadRepository.() -> Unit) {
        val squads = squads ?: return
        viewModelScope.launch { squads.action() }
    }

    private fun run(action: suspend SquadRepository.() -> SquadProblem?) {
        val squads = squads ?: return
        if (!isBusy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                squads.action()?.let { show(SquadEffect.ShowProblem(it)) }
            } finally {
                isBusy.value = false
            }
        }
    }
}
