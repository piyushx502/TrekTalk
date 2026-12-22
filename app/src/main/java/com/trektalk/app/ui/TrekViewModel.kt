package com.trektalk.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.app.TrekTalkApplication
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.data.Trek
import com.trektalk.app.tracking.TrackStats
import com.trektalk.app.tracking.trackStats
import com.trektalk.app.tracking.usablePoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrekView(val trek: Trek, val points: List<TrackPoint>, val stats: TrackStats)

@OptIn(ExperimentalCoroutinesApi::class)
class TrekViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = (application as TrekTalkApplication).trekDao

    /** The trek being recorded, or one that was interrupted. */
    val unfinished: StateFlow<TrekView?> = dao.observeUnfinished().withPoints()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val history: StateFlow<List<Trek>?> = dao.observeFinished()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun trek(trekId: Long): Flow<TrekView?> = dao.observeTrek(trekId).withPoints()

    fun finishInterrupted() {
        viewModelScope.launch(Dispatchers.IO) { dao.finish(System.currentTimeMillis(), interrupted = true) }
    }

    private fun Flow<Trek?>.withPoints(): Flow<TrekView?> = flatMapLatest { trek ->
        if (trek == null) {
            flowOf(null)
        } else {
            dao.observePoints(trek.id).conflate().map { TrekView(trek, usablePoints(it), trackStats(it)) }
        }
    }.flowOn(Dispatchers.Default)
}
