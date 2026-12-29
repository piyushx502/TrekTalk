package com.trektalk.shared.data.trek

import com.trektalk.shared.data.squad.SquadMap
import com.trektalk.shared.domain.millisNow
import com.trektalk.shared.domain.trek.AT_REST
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.domain.trek.TrackingMode
import com.trektalk.shared.domain.trek.Trek
import com.trektalk.shared.domain.trek.isStillAt
import com.trektalk.shared.storage.TrekDao
import com.trektalk.shared.storage.toEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/** Twelve hours in the most exact mode. More would only fill the memory. */
private const val MAX_WAITING_POINTS = 14_400

/** So many are saved in one go. If the storage fills up again, those before them are safe. */
private const val POINTS_AT_ONCE = 100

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

    /** Points that could not be saved, the oldest first. */
    private val waiting = MutableStateFlow<List<TrackPoint>>(emptyList())
    val isRecording: StateFlow<Boolean> = mutableIsRecording.asStateFlow()
    val isGpsOn: StateFlow<Boolean> = mutableIsGpsOn.asStateFlow()

    private val mutableIsFollowingSos = MutableStateFlow(false)

    /** The position is measured for an SOS without a trek, which keeps the app running as a recording does. */
    val isFollowingSos: StateFlow<Boolean> = mutableIsFollowingSos.asStateFlow()

    fun setFollowingSos(isFollowing: Boolean) {
        mutableIsFollowingSos.value = isFollowing
    }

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
    fun begin(mode: TrackingMode?): Trek? {
        val trek = (if (mode == null) dao.findUnfinished() else dao.resumeOrStart(nowMillis(), mode))?.toTrek()
        // There is only one unfinished trek, so all others are over.
        waiting.update { points -> points.filter { it.trekId == trek?.id } }
        return trek
    }

    /** Saves another [mode] in the unfinished trek and gives that trek, or null if there is none. Blocks. */
    fun changeMode(mode: TrackingMode): Trek? {
        dao.setMode(mode)
        return dao.findUnfinished()?.toTrek()
    }

    /** A trek that is recorded, or was interrupted. */
    suspend fun hasUnfinished(): Boolean = dao.hasUnfinished()

    /** Blocks. */
    fun isUnfinished(trekId: Long): Boolean = dao.isUnfinished(trekId)

    /**
     * Shows the point to the squad and saves it. If that fails, for example because the storage is full, the point is
     * kept and saved before the next one. False if its trek is already over. Blocks.
     */
    fun add(point: TrackPoint, isStill: Boolean = false): Boolean {
        squadMap.share(point)
        val saved = if (point.isStillAt(isStill)) point.copy(speed = AT_REST) else point
        waiting.update { (it + saved).takeLast(MAX_WAITING_POINTS) }
        return try {
            saveWaiting()
        } catch (_: RuntimeException) {
            true // The next point tries again.
        }
    }

    /** Shows a point of an SOS without a trek to its squad. Nothing is saved. */
    fun shareDuringSos(point: TrackPoint) = squadMap.shareDuringSos(point)

    /** False if the trek of the points is already over. Fails if they still cannot be saved. Blocks. */
    fun saveWaiting(): Boolean {
        // Taken out first, so that two threads never save the same point.
        val points = waiting.getAndUpdate { emptyList() }
        val trekId = points.lastOrNull()?.trekId ?: return true
        var done = 0
        try {
            for (part in points.chunked(POINTS_AT_ONCE)) {
                if (!dao.insertIfUnfinished(trekId, part.map { it.toEntity() })) {
                    done = points.size
                    return false
                }
                done += part.size
            }
        } finally {
            waiting.update { points.drop(done) + it }
        }
        return true
    }

    /** If points still cannot be saved, this fails and the trek stays unfinished, so that they are not lost. Blocks. */
    fun finish() {
        saveWaiting()
        dao.finish(nowMillis(), interrupted = false)
        onTrekOver()
    }
}
