package com.trektalk.shared.presentation.history

import androidx.lifecycle.ViewModel
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrekPeriod
import com.trektalk.shared.domain.trek.treksIn
import com.trektalk.shared.presentation.asState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.datetime.TimeZone

/**
 * [treks] is null until they are loaded. [shown] are those of the chosen [period], or all of them if none is chosen.
 */
data class HistoryState(
    val treks: List<FinishedTrek>? = null, val period: TrekPeriod? = null,
    val shown: List<FinishedTrek> = treks.orEmpty(),
)

class HistoryViewModel(treks: TrekRepository, nowMillis: () -> Long = ::millisNow) : ViewModel() {
    private val period = MutableStateFlow<TrekPeriod?>(null)

    val state: StateFlow<HistoryState> = treks.finished.combine(period) { all, chosen ->
        val shown = chosen?.let { treksIn(it, all, nowMillis(), TimeZone.currentSystemDefault()) } ?: all
        HistoryState(all, chosen, shown)
    }.asState(this, HistoryState())

    /** Null ends the filter. */
    fun choose(chosen: TrekPeriod?) {
        period.value = chosen
    }
}
