package com.trektalk.shared.presentation.squad

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.trek.TrekRecorder
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class SquadState(
    /** False if this build has no server. */
    val isSetUp: Boolean = true,
    val name: String = "",
    /** The invite of the current squad, or null outside a squad. */
    val invite: Invite? = null,
    val link: LinkState? = null,
    val role: Role = Role.Member,
    val members: List<Member> = emptyList(),
    val requests: List<JoinRequest> = emptyList(),
    val missed: List<MissedTalk> = emptyList(),
    /** The check number of this phone's own request while it waits to be accepted, or null. */
    val waitingNumber: String? = null,
    val canSwitch: Boolean = false,
    val notice: Notice? = null,
    /** An invite that was scanned, pasted or opened, and still has to be confirmed. */
    val offered: Invite? = null,
    val isBusy: Boolean = false,
    /** This phone's position is shared only while a trek is recorded. */
    val isRecording: Boolean = false,
    /** False when the trek has no target squad (for example "Only me"). */
    val canTalk: Boolean = invite != null,
) {
    fun mayChange(member: Member): Boolean = role == Role.Creator || (role == Role.Admin && member.role == Role.Member)
}

sealed interface SquadEffect {
    data class ShowProblem(val problem: SquadProblem) : SquadEffect
    data object InviteNotValid : SquadEffect
    data object AlreadyInSquad : SquadEffect
}

class SquadViewModel(private val squads: SquadRepository?, recorder: TrekRecorder) : ViewModel() {
    private class InSquad(
        val invite: Invite?,
        val link: LinkState?,
        val role: Role,
        val members: List<Member>,
        val requests: List<JoinRequest>,
    )

    private class Asking(
        val name: String,
        val waitingNumber: String?,
        val canSwitch: Boolean,
        val notice: Notice?,
        val offered: Invite?,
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
            combine(squads.invite, squads.state, squads.role, squads.members, squads.requests, ::InSquad),
            combine(squads.name, waitingNumber, squads.canSwitch, squads.notice, offered, ::Asking),
            squads.missedTalks,
            combine(isBusy, recorder.isRecording, squads.canTalk, ::Triple),
        ) { inSquad, asking, missed, (isBusy, isRecording, canTalk) ->
            SquadState(
                true, asking.name, inSquad.invite, inSquad.link, inSquad.role, inSquad.members, inSquad.requests,
                missed, asking.waitingNumber, asking.canSwitch, asking.notice, asking.offered, isBusy, isRecording,
                canTalk = canTalk,
            )
        }.asState(this, SquadState(name = squads.name.value), SharingStarted.Eagerly)
    }

    fun setName(name: String) {
        if (name.encodeToByteArray().size <= MAX_NAME_BYTES) squads?.setName(name)
    }

    /** Call while the squad is on screen. Requests are then looked for more often. */
    fun setWatching(watching: Boolean) {
        squads?.setWatching(watching)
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

    fun create() = run { create() }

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
    fun switchSquad() = run {
        switchSquad()
        null
    }
    fun leave() = run {
        leave()
        null
    }
    fun accept(request: JoinRequest) = run { accept(request) }
    fun decline(request: JoinRequest) = run { decline(request) }
    fun remove(member: Member) = run { remove(member) }
    fun setAdmin(member: Member, isAdmin: Boolean) = run { setAdmin(member, isAdmin) }

    fun noticeSeen() {
        squads?.noticeSeen()
    }

    private fun show(effect: SquadEffect) {
        mutableEffects.trySend(effect)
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
