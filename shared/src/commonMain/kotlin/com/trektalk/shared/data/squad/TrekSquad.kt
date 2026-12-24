package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.squad.TrekCompany
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Remembers who the trek is shared with, also after the app was closed. */
class TrekSquad(private val store: SquadStore) {
    private val mutableCompany = MutableStateFlow(store.trekCompany)
    private val mutableIsLost = MutableStateFlow(store.trekSquadLost)
    private val mutableLast = MutableStateFlow(store.lastCompany)

    /** Null as long as nothing was chosen, for example in a recording that was started by an SOS. */
    val company: StateFlow<TrekCompany?> = mutableCompany.asStateFlow()

    /** This phone is no longer in the squad of the unfinished trek. The user is asked again while it is recorded. */
    val isLost: StateFlow<Boolean> = mutableIsLost.asStateFlow()

    /** What was chosen for the last trek. */
    val last: StateFlow<TrekCompany?> = mutableLast.asStateFlow()

    /** Null ends the choice together with the trek. */
    fun choose(company: TrekCompany?) {
        store.trekCompany = company
        store.trekSquadLost = false
        if (company != null) store.lastCompany = company
        mutableCompany.value = company
        mutableIsLost.value = false
        mutableLast.value = store.lastCompany
    }

    /** Call after this phone left the squad or was removed from it. */
    fun squadGone(roomId: String) {
        val gone = TrekCompany.OneSquad(roomId)
        if (mutableLast.value == gone) {
            store.lastCompany = null
            mutableLast.value = null
        }
        if (mutableCompany.value != gone) return
        // There is a choice only during a trek. It may be interrupted at the moment.
        store.trekSquadLost = true
        store.trekCompany = null
        mutableIsLost.value = true
        mutableCompany.value = null
    }
}
