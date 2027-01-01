package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.trek.metersBetween
import com.trektalk.shared.storage.*
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** A phone on a trek sends its position at least every 12 seconds, so after this long something is missing. */
private const val GAP_SECONDS = 60L
private const val STEP_METERS = 10.0

/** The pause between questions, as an old version never answers. */
private const val ASK_SECONDS = 120L

/** One answer reaches everybody, and the whole squad may ask at once. */
private const val ANSWER_SECONDS = 10L

/** About 15 KB. */
private const val MOST_POINTS = 1_000

/** The way of everybody on a trek of a squad. It is only in memory, and comes from the phone of that person. */
class SquadTrails(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    private val store: SquadStore,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    /** How many seconds the clock of this phone is ahead of GPS. Null if that is not known yet. */
    private val clockAhead: () -> Long?,
    private val now: () -> Long = ::secondsNow,
) : SquadListener {
    /** Somebody who is on the trek [since] then. Between two [parts], something is missing. */
    private data class Way(
        val since: Long, val heard: Long = since, val parts: List<List<Content.Location>> = emptyList(),
        val isWhole: Boolean = false, val isShown: Boolean = false, val askAt: Long = 0,
    )

    /** By squad and sender ID. */
    private val ways = MutableStateFlow<Map<Pair<String, Long>, Way>>(emptyMap())
    private var answerAt = 0L

    /** The trails that are shown, by sender ID. */
    val shown: Flow<Map<Long, List<List<Content.Location>>>> = ways.map { all ->
        all.filterValues { it.isShown }.entries.associate { (key, way) -> key.second to way.parts }
    }.distinctUntilChanged()

    init {
        scope.launch {
            runningTreks(database, store, now).collect { running ->
                ways.update { all ->
                    all.filter { (key, way) -> running[key.first].let { it != null && way.since >= it.startedAt } }
                }
            }
        }
    }

    /** Shows or hides the trail of [senderId]. */
    fun tap(senderId: Long) = ways.update { all ->
        all.mapValues { (key, way) -> if (key.second == senderId) way.copy(isShown = !way.isShown) else way }
    }

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        val key = roomId to message.id.senderId
        val content = message.content
        if (content is Content.Location) {
            walked(key, message.time, content)
        } else if (content is Content.Trail && content.points.isEmpty()) {
            if (content.senderId == store.senderId(roomId)) answer(roomId)
        } else if (content is Content.Trail && content.senderId == key.second) {
            val way = ways.value[key] ?: return
            ways.update { it + (key to Way(way.since, way.heard, listOf(content.points), true, way.isShown)) }
        }
    }

    private fun walked(key: Pair<String, Long>, time: Long, place: Content.Location) {
        val since = onTrekSince(key.first, key.second) ?: return
        // Whoever finished and came back begins a new trail.
        var way = ways.value[key]?.takeIf { it.since == since } ?: Way(since)
        if (time < way.heard) return
        val last = way.parts.lastOrNull()?.last()
        if (last == null || time - way.heard > GAP_SECONDS) {
            way = way.copy(parts = way.parts + listOf(listOf(place)), isWhole = false)
        } else if (metersBetween(last.latitude, last.longitude, place.latitude, place.longitude) >= STEP_METERS) {
            way = way.copy(parts = way.parts.dropLast(1) + listOf(way.parts.last() + place))
        }
        if (!way.isWhole && now() >= way.askAt) {
            way = way.copy(askAt = now() + ASK_SECONDS)
            scope.launch { squads()?.sendLive(key.first, Content.Trail(key.second, emptyList())) }
        }
        ways.update { it + (key to way.copy(heard = time, isShown = it[key]?.isShown == true)) }
    }

    /** Never anything from before this phone joined. The times of the points come from GPS, and [since] does not. */
    private fun answer(roomId: String) {
        scope.launch {
            val squads = squads()?.takeIf { it.trekRoomId == roomId } ?: return@launch
            val ahead = clockAhead() ?: return@launch
            if (now() < answerAt) return@launch
            answerAt = now() + ANSWER_SECONDS
            val ownId = store.senderId(roomId)
            val points = withContext(io) {
                val since = onTrekSince(roomId, ownId) ?: return@withContext emptyList()
                val trek = database.trekDao().findUnfinished() ?: return@withContext emptyList()
                database.trekDao().points(trek.id).filter { it.time / 1000 + ahead >= since }
            }
            val step = points.size / MOST_POINTS + 1
            val way = points.filterIndexed { index, _ -> index % step == 0 }.map { it.toPoint().toLocation(null) }
            if (way.isNotEmpty()) squads.sendLive(roomId, Content.Trail(ownId, way))
        }
    }

    /** Null if that person is not on a trek of the squad. */
    private fun onTrekSince(roomId: String, senderId: Long): Long? = TrekHistory(
        roomId, database.trekNoteDao().all(roomId), database.memberDao().all(roomId), store.senderId(roomId), now(),
    ).running?.onTrek?.find { it.senderId == senderId }?.since
}
