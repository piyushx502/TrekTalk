package com.trektalk.shared.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Works only while a screen needs it. The pause keeps it going while the phone is turned. */
internal val whileShown = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000)

internal fun <T> Flow<T>.asState(viewModel: ViewModel, initial: T, started: SharingStarted = whileShown): StateFlow<T> =
    stateIn(viewModel.viewModelScope, started, initial)

/** [tell] is called each time something [failed], and then [seen]. */
internal fun ViewModel.collectFailures(failed: Flow<Boolean>, seen: () -> Unit, tell: suspend () -> Unit) {
    viewModelScope.launch {
        failed.collect {
            if (it) {
                tell()
                seen()
            }
        }
    }
}
