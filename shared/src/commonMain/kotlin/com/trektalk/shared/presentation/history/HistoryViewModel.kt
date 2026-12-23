package com.trektalk.shared.presentation.history

import androidx.lifecycle.ViewModel
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/** [treks] is null until they are loaded. */
data class HistoryState(val treks: List<FinishedTrek>? = null)

class HistoryViewModel(treks: TrekRepository) : ViewModel() {
    val state: StateFlow<HistoryState> = treks.finished.map(::HistoryState).asState(this, HistoryState())
}
