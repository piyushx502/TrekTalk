package com.trektalk.app.push

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The notification that was tapped, until its page is open. The phone may be turned before that. */
class PendingTap : ViewModel() {
    private val mutableTap = MutableStateFlow<Tap?>(null)
    val tap: StateFlow<Tap?> = mutableTap.asStateFlow()

    fun open(tap: Tap) {
        mutableTap.value = tap
    }

    fun done() {
        mutableTap.value = null
    }
}
