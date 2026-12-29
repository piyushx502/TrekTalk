package com.trektalk.shared.data.push

import com.trektalk.shared.data.chat.OpenChat
import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekQuestion
import com.trektalk.shared.domain.squad.TrekStatus
import com.trektalk.shared.storage.ChatDao
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.LocalSettings
import com.trektalk.shared.storage.UnreadMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A squad makes a sound at most once in this time. */
private const val SOUND_SECONDS = 60L

/** Several people who start one after the other ask only once with a sound. */
private const val TREK_SOUND_SECONDS = 10 * 60L

/** Later than this, a question about a trek makes no sound. */
private const val TREK_NEW_SECONDS = 60 * 60L

/**
 * Keeps the notifications equal to what is saved on this phone, whichever way it came. Something that was shown once
 * is not shown again after the user has wiped it away, also not after a new start of the app.
 */
class Notices(
    private val sos: SosCenter,
    squads: SquadRepository?,
    chat: ChatDao,
    openChat: OpenChat,
    alarm: SosAlarm,
    isVisible: Flow<Boolean>,
    private val settings: LocalSettings,
    private val board: NoticeBoard,
    scope: CoroutineScope,
    private val now: () -> Long = ::secondsNow,
) {
    private class Place(val isVisible: Boolean, val openRoomId: String?)

    /** What a notification says about a squad. */
    private data class Titled(val title: String?, val isMuted: Boolean, val trek: Asking?)

    /** Somebody has started a trek, and this phone has not answered. Each question has a [key], the oldest first. */
    private data class Asking(val questions: List<Pair<String, TrekQuestion>>, val names: Map<Long, String>)

    private class Found(
        val alerts: List<SosAlert>, val own: OwnSos?, val squads: Map<String, Titled>,
        val unread: List<UnreadMessage>, val requests: Map<String, List<JoinRequest>>,
    )

    private class Now(val found: Found, val place: Place, val call: SosAlarm.Call)

    /** With a number that grows each time one is shown again. An earlier start of the app may have left some. */
    private val general = board.shown().let { shown ->
        MutableStateFlow(Notice.General.entries.filter { it.tag in shown }.associateWith { 0 })
    }
    private var countGeneral = 0

    /** Each SOS that is shown again although the user has seen it. */
    private var reminded = emptySet<String>()
    private var isReminding = false

    /** Only what a notification says. The rest of a squad changes with every report of a member. */
    private val titles: Flow<Map<String, Titled>> = squads?.summaries
        ?.map { all -> all.associate { it.roomId to Titled(it.title, it.isMuted, it.asking()) } }
        ?.distinctUntilChanged()
        ?: flowOf(emptyMap())

    private fun SquadSummary.asking(): Asking? {
        val trek = trek?.takeIf { it.isOpen && it.me?.status != TrekStatus.Finished && it.questions.isNotEmpty() }
            ?: return null
        val ids = trek.questions.map { it.id.senderId }
        return Asking(
            trek.questions.map { "$roomId ${it.id.senderId}.${it.id.session}.${it.id.seq}" to it },
            members.filter { it.senderId in ids }.associate { it.senderId to it.name },
        )
    }

    private val state: Flow<Now> = combine(
        combine(
            sos.shownAlerts(), sos.savedOwn, titles,
            // It is read again with every such report, because it has the names.
            chat.observeUnread().distinctUntilChanged(),
            squads?.knownRequests ?: flowOf(emptyMap()), ::Found,
        ),
        combine(isVisible.distinctUntilChanged(), openChat.roomId, ::Place), general, alarm.calls,
    ) { found, place, _, call -> Now(found, place, call) }

    private val lock = Mutex()
    private val first = CompletableDeferred<Unit>()

    /** What this start of the app has shown. */
    private val posted = mutableMapOf<String, Notice>()
    private var postedGeneral = general.value

    /** Null until the first look. What was unread before is not new. */
    private var knownMessages: Set<Pair<String, MessageId>>? = null
    private var knownAlerts = emptySet<String>()
    private var lastCall = 0

    /** How often something with a name was shown. If it grows, the general text is not needed. */
    var told = 0
        private set

    init {
        scope.launch { state.conflate().collect { update() } }
    }

    /** Until then nobody knows what is new. */
    suspend fun ready() = first.await()

    /** Shows what is saved now. Always reads anew, so that an older look never undoes a newer one. */
    suspend fun update() = lock.withLock {
        draw(state.first())
        first.complete(Unit)
    }

    fun show(notice: Notice.General) {
        val count = ++countGeneral
        general.update { it + (notice to count) }
    }

    fun remove(notice: Notice.General) = general.update { it - notice }
    fun has(notice: Notice.General): Boolean = notice in general.value

    /**
     * Google slows down apps that show nothing after a signal. So the next [update] also shows an SOS that the user has
     * seen, without noise.
     */
    fun remind() {
        isReminding = true
    }

    private fun draw(now: Now) {
        val shown = board.shown()
        val wanted = mutableSetOf<String>()
        drawSos(now, shown, wanted)
        drawAnswers(now, wanted)
        drawMessages(now, shown, wanted)
        val unasked = drawRequests(now, wanted)
        drawTreks(now, shown, wanted)
        for ((notice, count) in general.value) {
            wanted += notice.tag
            if (postedGeneral[notice] == count) continue
            when (notice) {
                Notice.General.Sos -> Unit
                Notice.General.Trek -> show(notice, Manner.Quiet)
                else -> show(notice, mannerOf(now, ALL))
            }
        }
        postedGeneral = general.value
        for (tag in shown - wanted) {
            // Only the server knows whether an earlier request was answered.
            val isUnknown = unasked.any { tag.startsWith(Notice.REQUEST + it) }
            // PhotoWarnings looks after its own.
            val isOther = tag == Notice.Test.tag || tag.startsWith(Notice.PHOTOS)
            if (!isOther && !isUnknown) board.remove(tag)
        }
        posted.keys.retainAll(wanted)
    }

    private fun show(notice: Notice, manner: Manner) {
        board.show(notice, manner)
        if (notice !is Notice.General) told++
        posted[notice.tag] = notice
    }

    private fun drawSos(now: Now, shown: Set<String>, wanted: MutableSet<String>) {
        val isCalled = now.call.count != lastCall
        lastCall = now.call.count
        val loud = if (now.call.isHeld) Manner.Normal else Manner.Alarm
        val told = settings.texts(TOLD_ENDS)
        val ended = mutableSetOf<String>()
        val seen = mutableSetOf<String>()
        val unseen = now.found.alerts.filter { !it.seen && it.endedAt == null }.map { it.key }.toSet()
        // The one with the name takes the place of the general one.
        if ((unseen - knownAlerts).isNotEmpty()) remove(Notice.General.Sos)
        knownAlerts = unseen
        for (alert in now.found.alerts) {
            val notice = noticeOf(alert, now.found.squads[alert.roomId]?.title)
            val tag = notice.tag
            if (alert.endedAt != null) {
                ended += alert.key
                // The app itself says it to somebody who has it open.
                val isNews = alert.key !in told
                if (isNews && !now.place.isVisible) show(notice, Manner.Quiet)
                if (if (isNews) !now.place.isVisible else tag in shown) wanted += tag
            } else if (!alert.seen) {
                wanted += tag
                if (isCalled && notice is Notice.NeedsHelp) {
                    show(notice, loud)
                } else if (posted[tag] != notice) {
                    show(notice, if (tag in shown) Manner.Quiet else Manner.Normal)
                }
            } else if (isReminding || alert.key in reminded) {
                seen += alert.key
                if (isReminding) show(notice, Manner.Quiet)
                if (isReminding || tag in shown) wanted += tag
            }
        }
        reminded = seen
        isReminding = false
        if (told != ended) settings.setTexts(TOLD_ENDS, ended)
        val general = general.value[Notice.General.Sos]
        if (general != null && (isCalled || general != postedGeneral[Notice.General.Sos])) {
            show(Notice.General.Sos, if (isCalled) loud else Manner.Normal)
        }
    }

    private fun noticeOf(alert: SosAlert, squad: String?): Notice = when {
        alert.endedAt != null -> Notice.SosOver(alert.key, alert.roomId, alert.name)
        // It was already old when it came.
        alert.alarmUntil == 0L -> Notice.OldSos(alert.key, alert.roomId, alert.name, squad)
        else -> Notice.NeedsHelp(alert.key, alert.roomId, alert.name, squad)
    }

    private fun drawAnswers(now: Now, wanted: MutableSet<String>) {
        val told = settings.texts(TOLD_ANSWERS)
        val answers = now.found.own?.squads.orEmpty().flatMap { it.answers }
            .distinctBy { it.userId ?: it.senderId.toString() }
            .map { Notice.SosSeen("${it.sosId} ${it.userId ?: it.senderId}", it.name) }
        for (notice in answers) {
            wanted += notice.tag
            if (notice.key !in told) show(notice, if (now.place.isVisible) Manner.Quiet else Manner.Normal)
        }
        val all = answers.map { it.key }.toSet()
        if (all.isNotEmpty()) remove(Notice.General.OwnSosNews)
        if (all != told) settings.setTexts(TOLD_ANSWERS, all)
    }

    private fun drawMessages(now: Now, shown: Set<String>, wanted: MutableSet<String>) {
        val known = knownMessages
        knownMessages = now.found.unread.map { it.roomId to it.id }.toSet()
        for ((roomId, unread) in now.found.unread.groupBy { it.roomId }) {
            val squad = now.found.squads[roomId]
            if (squad == null || squad.isMuted || isOpen(now, roomId)) continue
            val notice = Notice.Messages(
                roomId, squad.title, unread.size, unread.map { it.name }.distinct(),
                kindOf(unread),
            )
            wanted += notice.tag
            val isNew = known != null && unread.any { (roomId to it.id) !in known }
            if (isNew) {
                remove(Notice.General.Message)
                show(notice, mannerOf(now, roomId))
            } else if (notice.tag in shown && posted[notice.tag] != notice) {
                show(notice, Manner.Quiet)
            }
        }
    }

    private fun kindOf(unread: List<UnreadMessage>) = when (unread.map { it.kind }.distinct().singleOrNull()) {
        ChatKind.Voice -> Notice.Messages.Kind.Voice
        ChatKind.Photo -> Notice.Messages.Kind.Photo
        ChatKind.Place -> Notice.Messages.Kind.Place
        else -> Notice.Messages.Kind.Any
    }

    private fun isOpen(now: Now, roomId: String) = now.place.isVisible && now.place.openRoomId == roomId

    /** Returns the squads whose requests are not known, because the server was not asked since the app started. */
    private fun drawRequests(now: Now, wanted: MutableSet<String>): Set<String> {
        val told = settings.texts(TOLD_REQUESTS)
        val all = mutableSetOf<String>()
        for ((roomId, requests) in now.found.requests) {
            for (request in requests) {
                val notice = Notice.WantsToJoin(roomId, request.id, request.name, now.found.squads[roomId]?.title)
                all += "$roomId ${request.id}"
                wanted += notice.tag
                if ("$roomId ${request.id}" in told) continue
                remove(Notice.General.Request)
                // The chat itself shows it at the top.
                if (!isOpen(now, roomId)) show(notice, if (now.place.isVisible) Manner.Quiet else Manner.Normal)
            }
        }
        val unasked = now.found.squads.keys - now.found.requests.keys
        val kept = all + told.filter { it.substringBefore(' ') in unasked }
        if (kept != told) settings.setTexts(TOLD_REQUESTS, kept)
        return unasked
    }

    /** The question goes away as soon as it is answered, or the trek is over. */
    private fun drawTreks(now: Now, shown: Set<String>, wanted: MutableSet<String>) {
        val told = settings.texts(TOLD_TREKS)
        val all = mutableSetOf<String>()
        for ((roomId, squad) in now.found.squads) {
            val asking = squad.trek ?: continue
            all += asking.questions.map { it.first }
            if (squad.isMuted) continue
            val (_, question) = asking.questions.lastOrNull { it.second.isForMe } ?: asking.questions.last()
            val notice = Notice.TrekStarts(
                roomId, squad.title, asking.names[question.id.senderId], question.isForMe,
            )
            val new = asking.questions.filter { it.first !in told }.map { it.second }
            if (new.isNotEmpty()) remove(Notice.General.Trek)
            when {
                // The chat itself shows it at the top.
                isOpen(now, roomId) -> Unit
                new.isNotEmpty() -> {
                    val isLoud = new.any { it.isForMe && this.now() - it.time < TREK_NEW_SECONDS }
                    show(notice, if (isLoud) mannerOfTrek(now, roomId) else Manner.Quiet)
                    wanted += notice.tag
                }
                notice.tag in shown -> {
                    if (posted[notice.tag] != notice) show(notice, Manner.Quiet)
                    wanted += notice.tag
                }
            }
        }
        if (all != told) settings.setTexts(TOLD_TREKS, all)
    }

    /** Never the alarm of an SOS, and no sound during the own SOS. */
    private fun mannerOfTrek(now: Now, roomId: String): Manner {
        if (now.place.isVisible || now.found.own != null) return Manner.Quiet
        return if (mayRing(roomId, TREK_SOUNDS, TREK_SOUND_SECONDS)) Manner.Normal else Manner.Quiet
    }

    /** Messages of one squad, or without a squad, make a sound at most once a minute. */
    private fun mannerOf(now: Now, roomId: String): Manner {
        if (now.place.isVisible) return Manner.Quiet
        return if (mayRing(roomId, SOUNDS, SOUND_SECONDS)) Manner.Normal else Manner.Quiet
    }

    /** True at most once in so many [seconds]. The last times are saved under [name]. */
    private fun mayRing(roomId: String, name: String, seconds: Long): Boolean {
        val time = now()
        val sounds = settings.texts(name).associate { it.substringAfter(' ') to it.substringBefore(' ').toLong() }
            .filterValues { time - it in 0 until seconds }
        if (roomId in sounds || ALL in sounds) return false
        settings.setTexts(name, (sounds + (roomId to time)).map { (room, at) -> "$at $room" }.toSet())
        return true
    }

    private companion object {
        const val TOLD_ENDS = "toldSosEnds"
        const val TOLD_ANSWERS = "toldSosAnswers"
        const val TOLD_REQUESTS = "toldRequests"
        const val TOLD_TREKS = "toldTreks"
        const val SOUNDS = "noticeSounds"
        const val TREK_SOUNDS = "trekSounds"

        /** For a message whose squad is not known. */
        const val ALL = "all"
    }
}
