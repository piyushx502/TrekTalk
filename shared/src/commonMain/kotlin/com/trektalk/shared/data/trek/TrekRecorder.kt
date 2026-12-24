package com.trektalk.shared.data.trek

import com.trektalk.shared.data.squad.SquadMap
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.storage.TrekDao
import com.trektalk.shared.storage.toEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Saves the trek that is being recorded. Each point is saved as soon as it arrives. */
class TrekRecorder(
    private val dao: TrekDao,
    private val squadMap: SquadMap,
    /** The choice of a squad belongs to one trek only. */
    private val onTrekOver: () -> Unit = {},
    private val nowMillis: () -> Long = ::millisNow,
) {
    private val mutableIsRecording = MutableStateFlow(false)
    private val mutableIsGpsOn = MutableStateFlow(true)
    val isRecording: StateFlow<Boolean> = mutableIsRecording.asStateFlow()
    val isGpsOn: StateFlow<Boolean> = mutableIsGpsOn.asStateFlow()

    fun setRecording(isRecording: Boolean) {
        mutableIsRecording.value = isRecording
    }

    fun setGpsOn(isOn: Boolean) {
        mutableIsGpsOn.value = isOn
    }

    /**
     * Gives the trek to record, or null if there is none. [mode] is null after Android restarted the recording by
     * itself: then only an unfinished trek is continued. Blocks.
     */
    fun begin(mode: TrackingMode?): Trek? =
        (if (mode == null) dao.findUnfinished() else dao.resumeOrStart(nowMillis(), mode))?.toTrek()

    /** A trek that is recorded, or was interrupted. */
    suspend fun hasUnfinished(): Boolean = dao.hasUnfinished()

    /** Saves the point and shows it to the squad. Blocks. */
    fun add(point: TrackPoint) {
        dao.insertPoint(point.toEntity())
        squadMap.share(point)
    }

    /** Blocks. */
    fun finish() {
        dao.finish(nowMillis(), interrupted = false)
        onTrekOver()
    }
}
