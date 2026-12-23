package com.trektalk.shared.presentation.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.trek.TrekRepository
import com.trektalk.shared.domain.trek.FinishedTrek
import com.trektalk.shared.domain.trek.TrekView
import com.trektalk.shared.domain.trek.gpx
import com.trektalk.shared.domain.trek.gpxName
import com.trektalk.shared.presentation.asState
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** [view] is null until it is loaded. [preview] is what the list already knew, so the page is never empty. */
data class TrekDetailsState(val view: TrekView? = null, val preview: FinishedTrek? = null)

sealed interface TrekDetailsEffect {
    /** Hand this GPX file to another app. */
    data class Share(val name: String, val gpx: String) : TrekDetailsEffect
}

class TrekDetailsViewModel(trekId: Long, treks: TrekRepository, private val background: CoroutineContext) :
    ViewModel() {
    private val mutableEffects = Channel<TrekDetailsEffect>(Channel.BUFFERED)
    val effects: Flow<TrekDetailsEffect> = mutableEffects.receiveAsFlow()

    val state: StateFlow<TrekDetailsState> =
        treks.trek(trekId).map { TrekDetailsState(it, treks.known(trekId)) }
            .asState(this, TrekDetailsState(preview = treks.known(trekId)))

    fun export() {
        val (trek, points) = state.value.view ?: return
        viewModelScope.launch {
            val text = withContext(background) { gpx(trek, points) }
            mutableEffects.send(TrekDetailsEffect.Share(gpxName(trek), text))
        }
    }
}
