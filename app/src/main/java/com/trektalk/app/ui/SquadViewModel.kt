package com.trektalk.app.ui

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.app.R
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.data.Member
import com.trektalk.app.squad.LinkState
import com.trektalk.app.squad.SquadProblem
import com.trektalk.shared.Invite
import com.trektalk.shared.MAX_NAME_BYTES
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SquadViewModel(application: Application) : AndroidViewModel(application) {
    private val squads = (application as TrekTalkApplication).squads
    private val mutableOffered = MutableStateFlow<Invite?>(null)
    private val mutableBusy = MutableStateFlow(false)
    private val mutableMessage = MutableStateFlow<Int?>(null)

    val isSetUp = squads != null
    val name: StateFlow<String> = squads?.name ?: MutableStateFlow("")
    val invite: StateFlow<Invite?> = (squads?.invite ?: flowOf(null)).share(null)
    val state: StateFlow<LinkState?> = (squads?.state ?: flowOf(null)).share(null)
    val members: StateFlow<List<Member>> = (squads?.members ?: flowOf(emptyList())).share(emptyList())

    /** An invite that was scanned, pasted or opened, and still has to be confirmed. */
    val offered: StateFlow<Invite?> = mutableOffered.asStateFlow()
    val busy: StateFlow<Boolean> = mutableBusy.asStateFlow()

    /** A text to show once. */
    val message: StateFlow<Int?> = mutableMessage.asStateFlow()

    fun setName(name: String) {
        if (name.toByteArray().size <= MAX_NAME_BYTES) squads?.setName(name)
    }

    fun offerInvite(text: String) {
        val found = Invite.find(text)
        when {
            found == null -> show(R.string.invite_not_valid)
            found == invite.value -> show(R.string.already_in_squad)
            else -> mutableOffered.value = found
        }
    }

    fun declineInvite() {
        mutableOffered.value = null
    }

    fun create() = run { squads?.create() }

    fun join() {
        val invite = mutableOffered.value ?: return
        mutableOffered.value = null
        run { squads?.join(invite) }
    }

    fun leave() {
        viewModelScope.launch { squads?.leave() }
    }

    fun isListed(member: Member, now: Long) = squads?.isListed(member, now) == true

    fun show(@StringRes message: Int) {
        mutableMessage.value = message
    }

    fun messageShown() {
        mutableMessage.value = null
    }

    private fun run(action: suspend () -> SquadProblem?) {
        if (!mutableBusy.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            try {
                when (action()) {
                    null -> Unit
                    SquadProblem.NoConnection -> show(R.string.problem_no_connection)
                    SquadProblem.SquadGone -> show(R.string.problem_squad_gone)
                    SquadProblem.SquadFull -> show(R.string.problem_squad_full)
                    SquadProblem.TooManyRequests -> show(R.string.problem_too_many)
                }
            } finally {
                mutableBusy.value = false
            }
        }
    }

    private fun <T> Flow<T>.share(initial: T) = stateIn(viewModelScope, SharingStarted.Eagerly, initial)
}
