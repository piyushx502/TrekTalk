package com.trektalk.shared.data.push

import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.storage.LocalSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone

/** Wakes the closed app at about this time, in Unix seconds, to call [PhotoWarnings.look]. */
fun interface PhotoAlarm {
    fun planAt(time: Long)
}

/** Whether the user lets Android show these notifications. If not, the chat says it instead. */
fun interface PhotoWarningState {
    fun isOn(): Boolean
}

/**
 * Says about a day before that photos of a chat are deleted, so that nobody loses them without warning. The phone does
 * this alone: the server cannot know which photos were saved. When it is time, [PhotoTimes] decides.
 */
class PhotoWarnings(
    expiring: Flow<List<ExpiringPhotos>>,
    squads: Flow<List<SquadSummary>>,
    private val isVisible: Flow<Boolean>,
    private val permission: PhotoWarningState,
    private val settings: LocalSettings,
    private val board: NoticeBoard,
    private val alarm: PhotoAlarm,
    scope: CoroutineScope,
    private val now: () -> Long = ::secondsNow,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private data class Squad(val title: String?, val isMuted: Boolean)
    private class Found(val photos: List<ExpiringPhotos>, val squads: Map<String, Squad>)

    private val state: Flow<Found> = combine(
        expiring.distinctUntilChanged(),
        // The rest of a squad changes all the time.
        squads.map { all -> all.associate { it.roomId to Squad(it.title, it.isMuted) } }.distinctUntilChanged(),
        ::Found,
    )
    private val lock = Mutex()

    /** What this start of the app has shown. */
    private val posted = mutableMapOf<String, Notice>()

    init {
        scope.launch { state.conflate().collect { look() } }
    }

    /** Shows, changes or removes the notifications, and plans the next look. */
    suspend fun look() = lock.withLock { draw(state.first(), isVisible.first()) }

    private fun draw(found: Found, isVisible: Boolean) {
        val time = now()
        val times = PhotoTimes(zone())
        val shown = board.shown().filter { it.startsWith(Notice.PHOTOS) }
        // Whoever was removed from a squad is asked by the app itself.
        val photos = found.photos.filter { it.count > 0 && it.deleteAt > time && it.roomId in found.squads }
        val told = settings.texts(TOLD).associate { it.substringAfter(' ') to it.substringBefore(' ').toLong() }
        val nowTold = mutableSetOf<String>()
        for (one in photos) {
            val squad = found.squads.getValue(one.roomId)
            val notice = Notice.Photos(one.roomId, squad.title, one.count, untilOf(one))
            val due = times.of(one.deleteAt, told[one.roomId], time)
            if (due != WarningTime.NotNow && permission.isOn()) {
                val isQuiet = squad.isMuted || isVisible || due == WarningTime.NowQuietly
                show(notice, if (isQuiet) Manner.Quiet else Manner.Normal)
                nowTold += one.roomId
            } else if (notice.tag in shown && posted[notice.tag] != notice) {
                show(notice, Manner.Quiet)
            }
        }
        remember(told, nowTold, time)
        val wanted = photos.map { Notice.PHOTOS + it.roomId }.toSet()
        (shown - wanted).forEach(board::remove)
        posted.keys.retainAll(wanted)
        // Without a squad there is no chat. When one is joined, this runs again.
        if (found.squads.isNotEmpty()) alarm.planAt(times.nextLook(photos, time))
    }

    private fun untilOf(photos: ExpiringPhotos) = when {
        photos.today <= 0 -> Notice.Photos.Until.Tomorrow
        photos.today < photos.count -> Notice.Photos.Until.ByTomorrow
        else -> Notice.Photos.Until.Today
    }

    private fun show(notice: Notice, manner: Manner) {
        board.show(notice, manner)
        posted[notice.tag] = notice
    }

    private fun remember(told: Map<String, Long>, nowTold: Set<String>, time: Long) {
        val all = (told + nowTold.associateWith { time }).filterValues { time - it < KEEP_SECONDS }
        if (all != told) settings.setTexts(TOLD, all.map { (roomId, at) -> "$at $roomId" }.toSet())
    }

    private companion object {
        const val TOLD = "toldPhotos"

        /** Longer than it matters. */
        const val KEEP_SECONDS = 3 * 24 * 60 * 60L
    }
}
