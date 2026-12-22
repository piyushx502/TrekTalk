package com.trektalk.app.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.app.R
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.data.Member
import com.trektalk.app.data.MissedTalk
import com.trektalk.app.data.Role
import com.trektalk.app.squad.JoinRequest
import com.trektalk.app.squad.LinkState
import com.trektalk.app.squad.Notice
import com.trektalk.app.squad.SquadProblem
import com.trektalk.app.squad.SquadRepository
import com.trektalk.app.voice.Voice
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SquadViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as TrekTalkApplication
    private val squads = app.squads
    val voice: Voice get() = app.voice
    private val mutableOffered = MutableStateFlow<Invite?>(null)
    private val mutableBusy = MutableStateFlow(false)
    private val mutableMessage = MutableStateFlow<Int?>(null)

    val isSetUp = squads != null
    val name: StateFlow<String> = squads?.name ?: MutableStateFlow("")
    val invite: StateFlow<Invite?> = squads?.invite.share(null)
    val state: StateFlow<LinkState?> = squads?.state.share(null)
    val role: StateFlow<Role> = squads?.role.share(Role.Member)
    val members: StateFlow<List<Member>> = squads?.members.share(emptyList())
    val requests: StateFlow<List<JoinRequest>> = squads?.requests.share(emptyList())
    val missed: StateFlow<List<MissedTalk>> = squads?.missedTalks.share(emptyList())

    /** The check number of this phone's own request while it waits to be accepted, or null. */
    val waitingNumber: StateFlow<String?> =
        squads?.attempt?.map { it?.let { MemberCard(it.phoneKeys.publicKey, 0, "").checkNumber } }.share(null)
    val canSwitch: StateFlow<Boolean> = squads?.canSwitch.share(false)
    val notice: StateFlow<Notice?> = squads?.notice.share(null)

    /** An invite that was scanned, pasted or opened, and still has to be confirmed. */
    val offered: StateFlow<Invite?> = mutableOffered.asStateFlow()
    val busy: StateFlow<Boolean> = mutableBusy.asStateFlow()

    /** A text to show once. */
    val message: StateFlow<Int?> = mutableMessage.asStateFlow()

    fun setName(name: String) {
        if (name.toByteArray().size <= MAX_NAME_BYTES) squads?.setName(name)
    }

    fun setWatching(watching: Boolean) {
        squads?.watching?.value = watching
    }

    fun offerInvite(text: String) {
        val found = Invite.find(text)
        when {
            found == null -> show(R.string.invite_not_valid)
            found.roomId == invite.value?.roomId -> show(R.string.already_in_squad)
            else -> mutableOffered.value = found
        }
    }

    fun declineInvite() {
        mutableOffered.value = null
    }

    fun create() = run { create() }

    fun ask() {
        val invite = mutableOffered.value ?: return
        mutableOffered.value = null
        run { ask(invite) }
    }

    fun cancelRequest() = run { cancelRequest(); null }
    fun switchSquad() = run { switchSquad(); null }
    fun leave() = run { leave(); null }
    fun accept(request: JoinRequest) = run { accept(request) }
    fun decline(request: JoinRequest) = run { decline(request) }
    fun remove(member: Member) = run { remove(member) }
    fun setAdmin(member: Member, isAdmin: Boolean) = run { setAdmin(member, isAdmin) }

    fun noticeSeen() {
        squads?.noticeSeen()
    }

    fun show(@StringRes message: Int) {
        mutableMessage.value = message
    }

    fun messageShown() {
        mutableMessage.value = null
    }

    private fun run(action: suspend SquadRepository.() -> SquadProblem?) {
        val squads = squads ?: return
        if (!mutableBusy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (squads.action()) {
                    null -> Unit
                    SquadProblem.NoConnection -> show(R.string.problem_no_connection)
                    SquadProblem.SquadGone -> show(R.string.problem_squad_gone)
                    SquadProblem.SquadFull -> show(R.string.problem_squad_full)
                    SquadProblem.TooManyWaiting -> show(R.string.problem_too_many_waiting)
                    SquadProblem.TooManyRequests -> show(R.string.problem_too_many)
                    SquadProblem.AlreadyAnswered -> show(R.string.problem_already_answered)
                    SquadProblem.NotAllowed -> show(R.string.problem_not_allowed)
                }
            } finally {
                mutableBusy.value = false
            }
        }
    }

    private fun <T> Flow<T>?.share(initial: T) =
        (this ?: flowOf(initial)).stateIn(viewModelScope, SharingStarted.Eagerly, initial)
}
