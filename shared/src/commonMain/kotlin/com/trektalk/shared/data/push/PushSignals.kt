package com.trektalk.shared.data.push

import com.trektalk.shared.data.sos.SosCenter
import com.trektalk.shared.data.squad.Fetched
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** After this long a closed app says what it knows. The next signal, which may be an SOS, waits behind this one. */
const val QUICK_MILLIS = 4_000L

/** After this long Android may stop a closed app. */
const val LONGEST_MILLIS = 9_000L
private const val TRY_AGAIN_MILLIS = 10_000L

/**
 * Turns a signal into something the user notices: asks our server once and lets [Notices] show what came. If that
 * fails or takes too long, it shows the general text.
 */
class PushSignals(
    private val sos: SosCenter,
    private val squads: SquadRepository?,
    private val alarm: SosAlarm,
    private val notices: Notices,
    private val board: NoticeBoard,
    /** On screen, or recording a trek. The app is then connected and gets everything by itself. */
    private val isOpen: Flow<Boolean>,
    isVisible: Flow<Boolean>,
    private val scope: CoroutineScope,
    private val now: () -> Long = ::secondsNow,
) {
    init {
        scope.launch {
            isVisible.distinctUntilChanged().collectLatest { visible ->
                if (visible) {
                    alarm.forgetAll()
                    for (notice in Notice.General.entries - Notice.General.Sos) notices.remove(notice)
                    lookForSos()
                }
            }
        }
    }

    /** The general text about an SOS stays until the phone knows which one it was. */
    private suspend fun lookForSos() {
        while (notices.has(Notice.General.Sos)) {
            if (askForSos() != Fetched.Failed) return notices.remove(Notice.General.Sos)
            delay(TRY_AGAIN_MILLIS)
        }
    }

    private suspend fun askForSos(millis: Long = LONGEST_MILLIS): Fetched =
        withTimeoutOrNull(millis) { squads?.fetchOnce(listOf(Lane.Urgent)) } ?: Fetched.Failed

    /** Returns when the user was told something, or when there is nothing to tell. Call it on the main thread. */
    suspend fun received(signal: PushSignal) = when (signal.kind) {
        PushKind.Sos -> sos(signal)
        PushKind.SosNews -> news()
        PushKind.Message -> fetch(Notice.General.Message, listOf(Lane.Urgent, Lane.Written, Lane.Voice))
        PushKind.Request -> fetch(Notice.General.Request, listOf(Lane.Urgent), asksForRequests = true)
        PushKind.Trek -> fetch(Notice.General.Trek, listOf(Lane.Urgent, Lane.Written))
        PushKind.Test -> test(signal)
    }

    private suspend fun fetch(general: Notice.General, lanes: List<Lane>, asksForRequests: Boolean = false) {
        if (isOpen.first()) return
        look(general) { squads?.fetchOnce(lanes, asksForRequests) }
    }

    /** Somebody has seen this phone's own SOS, or somebody else is safe. */
    private suspend fun news() {
        val general = if (sos.hasOwn()) Notice.General.OwnSosNews else Notice.General.SosNews
        look(general.takeIf { !isOpen.first() }) { squads?.fetchOnce(listOf(Lane.Urgent)) }
    }

    private suspend fun look(general: Notice.General?, fetch: suspend () -> Fetched?) {
        notices.ready()
        val before = notices.told
        val fetching = scope.async { withTimeoutOrNull(LONGEST_MILLIS) { fetch() } ?: Fetched.Failed }
        val quick = withTimeoutOrNull(QUICK_MILLIS) { fetching.await() }
        if (quick != Fetched.Everything && notices.told == before) general?.let(notices::show)
        notices.update()
        if (fetching.await() != Fetched.Everything) return
        general?.let(notices::remove)
        // Each of these looks for an SOS first.
        notices.remove(Notice.General.Sos)
        notices.update()
    }

    /**
     * The alarm never waits for the name, unless this phone knows an SOS that the signal can be about and that needs
     * no alarm: one that the user has seen, or that is over. Then it asks first, but only for a moment. Without an
     * answer it rings, because it can be a new SOS.
     */
    private suspend fun sos(signal: PushSignal) {
        val saved = sos.knownAlerts()
        val hasUnseen = saved.any { !it.seen && !it.closed && it.endedAt == null }
        val mayBeKnown = !hasUnseen && saved.any { alert ->
            val end = alert.endedAt
            if (end != null) end >= signal.at - CLOCKS_DIFFER_SECONDS else alert.seen && isRecent(alert.time)
        }
        val ringsNow = !signal.isOld(now())
        // Its identity matters: two signals can be about two SOS.
        val token = Any()
        if (ringsNow && mayBeKnown) {
            notices.ready()
            if (askForSos(QUICK_MILLIS) == Fetched.Everything) return found(token, wasRinging = false)
        }
        var isShown = false
        if (ringsNow) {
            if (!hasUnseen) notices.show(Notice.General.Sos)
            isShown = !hasUnseen
            alarm.ringFor(token)
        }
        notices.ready()
        // The alarm keeps the app running meanwhile.
        val until = now() + if (ringsNow) CLOSED_ALARM_SECONDS else 0
        var fetched = Fetched.Failed
        while (fetched == Fetched.Failed) {
            fetched = askForSos()
            if (fetched == Fetched.Everything) return found(token, ringsNow)
            // It can also be about another SOS than the one that is shown.
            if (!isShown) notices.show(Notice.General.Sos)
            isShown = true
            notices.update()
            if (now() >= until) break
            if (fetched == Fetched.Failed) delay(TRY_AGAIN_MILLIS)
        }
        // What cannot be opened rings until the user opens the app or the time is over.
        delay((until - now()).coerceAtLeast(0) * 1000)
        alarm.forget(token)
    }

    private fun isRecent(time: Long) = now() - time < REPEATS_SECONDS

    private suspend fun found(token: Any, wasRinging: Boolean) {
        val alerts = sos.shownAlerts().first()
        val time = now()
        val isDue = alerts.any { it.isRinging(time) }
        if (!isDue && !isOpen.first()) notices.remind()
        // If the server says that there is an SOS but has none, the general text stays, without the noise.
        if (alerts.isNotEmpty() || !wasRinging) notices.remove(Notice.General.Sos)
        alarm.found(token, isDue)

        notices.update()
    }

    private fun test(signal: PushSignal) {
        // Late like this, a real one would not ring either.
        if (signal.isOld(now())) return board.show(Notice.Test, Manner.Quiet)
        val before = alarm.calls.value.count
        alarm.startTest()
        val call = alarm.calls.value
        board.show(Notice.Test, if (call.count != before && !call.isHeld) Manner.Alarm else Manner.Normal)
    }

    /** The test was tapped. */
    fun endTest() {
        alarm.endTest()
        board.remove(Notice.Test.tag)
    }

    private companion object {
        const val CLOCKS_DIFFER_SECONDS = 60L

        /** Longer than the time between two signals for the same SOS. */
        const val REPEATS_SECONDS = 2 * 60 * 60L
    }
}
