package com.trektalk.shared.data.sos

import com.trektalk.shared.data.phone.TextSender
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.domain.sos.TextTicket
import com.trektalk.shared.domain.sos.dialable
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.storage.LocalSettings
import com.trektalk.shared.storage.SosDao
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** After this long without a result, the user gets the button. The phone itself may be asking something. */
internal const val SLOW_SECONDS = 10L

/** After this long, a result is not expected any more. If it still comes, it counts. */
internal const val NO_RESULT_SECONDS = 120L

/**
 * The pauses between tries. Android asks the user before an app sends more than 30 texts in a short time, and counts
 * tries without signal too. This stays at 23 in half an hour, and hardly uses the battery.
 */
private val PAUSES = listOf(15L, 30L, 60L)
private const val LONGEST_PAUSE = 90L

/** So often may the network refuse a text. Being without signal does not count. */
internal const val MAX_REFUSALS = 5

/** "I am safe now" is of use for as long as somebody may still be worrying, but "now" must not be a lie. */
internal const val SAFE_TEXT_SECONDS = 12 * 60 * 60L

/** How soon to look again for a position, or for a SIM card. */
private const val LOOK_SECONDS = 5L
private const val NOT_READY_SECONDS = 30L

/**
 * Texts the emergency contact during this phone's own SOS. It is told of an SOS after that is saved, or as soon as
 * saving has failed. It runs on its own and lets no error out, so the SOS to the squads never waits for it. Whatever is
 * given to the phone is saved before, so that a text never goes out twice.
 */
class EmergencyTexts(
    settings: LocalSettings,
    private val sender: TextSender,
    private val dao: SosDao,
    private val savedNumber: () -> String,
    /** The newest place this phone knows for itself. May block. */
    private val lastPosition: () -> TrackPoint?,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val now: () -> Long = ::secondsNow,
) {
    private class Shown(val record: TextRecord, val number: String, val status: TextStatus)

    private val records = TextRecords(settings)
    private val lock = Mutex()
    private val wakeUps = Channel<Unit>(Channel.CONFLATED)

    /** The try whose result this run of the app is waiting for. */
    private var inFlight: TextTicket? = null

    /** The SOS that goes on, but cannot be saved, mostly because the storage is full. */
    private var unsaved: Long? = null

    private val shown = MutableStateFlow<Shown?>(null)
    private val starting = MutableStateFlow<Long?>(null)
    private val number = MutableStateFlow(dialable(savedNumber()))

    private val mutableAbility = MutableStateFlow(TextAbility.Impossible)
    val ability: StateFlow<TextAbility> = mutableAbility.asStateFlow()

    var wasAsked: Boolean
        get() = records.wasAsked
        set(value) {
            records.wasAsked = value
        }

    init {
        checkAbility()
        scope.launch {
            dao.observeOwn().map { it?.sosId }.distinctUntilChanged().collect { wakeUps.trySend(Unit) }
        }
        scope.launch {
            finishStarting()
            while (true) {
                val pause = try {
                    lock.withLock { withContext(io) { next().also { show() } } }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    NOT_READY_SECONDS
                }
                if (pause == null) wakeUps.receive() else withTimeoutOrNull(pause * 1000) { wakeUps.receive() }
            }
        }
    }

    /** The permission can change in Android's settings at any time. */
    fun checkAbility() {
        scope.launch {
            mutableAbility.value = when (withContext(io) { readiness() }) {
                TextReadiness.NotAllowed -> TextAbility.NotAllowed
                TextReadiness.Impossible -> TextAbility.Impossible
                else -> TextAbility.Allowed
            }
        }
    }

    private fun readiness(): TextReadiness = try {
        sender.readiness()
    } catch (_: Exception) {
        TextReadiness.Impossible
    }

    fun contactChanged() {
        number.value = dialable(savedNumber())
        wakeUps.trySend(Unit)
    }

    /** What to say about the text during this SOS. */
    fun status(sosId: Long): Flow<TextStatus> =
        combine(shown, starting, number, ability) { shown, starting, number, ability ->
            when {
                shown?.record?.isAbout(sosId) == true ->
                    if (isAbout(shown, number)) shown.status else TextStatus.ByHand
                starting == sosId && number.isNotEmpty() && ability == TextAbility.Allowed -> TextStatus.Sending()
                else -> TextStatus.ByHand
            }
        }.distinctUntilChanged()

    /** Whoever changes the contact during an SOS must not read that the new one was told. */
    private fun isAbout(shown: Shown, number: String) = shown.number.isEmpty() || shown.number == number

    /** The button was held. The SOS is not saved yet. */
    fun starting(sosId: Long) {
        starting.value = sosId
    }

    /** Blocks. Just before the SOS is saved. Lets no error out, because the SOS comes first. */
    fun aboutToSave(sosId: Long) {
        try {
            records.beginning = sosId
        } catch (_: Exception) {
            // Only matters if the app is closed in this very moment.
        }
    }

    /** The app was closed after the user's SOS was saved, and before [started]. */
    private suspend fun finishStarting() {
        try {
            lock.withLock {
                withContext(io) {
                    val sosId = records.beginning
                    if (sosId != null && dao.own()?.sosId == sosId) begin(sosId)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The user has the button.
        }
    }

    /** Needs the lock. What is already noted about this SOS stays, or a text could go out twice. */
    private fun begin(sosId: Long) {
        if (records.load()?.isAbout(sosId) != true) {
            records.save(TextRecord(sosId))
            inFlight = null
        }
        records.beginning = null
        unsaved = null
    }

    /** The SOS could not be saved yet. The contact must not wait for that. More than one call changes nothing. */
    fun startedUnsaved(sosId: Long) = change {
        if (unsaved != sosId && dao.own() == null) {
            if (records.load()?.isAbout(sosId) != true) {
                records.save(TextRecord(sosId))
                inFlight = null
            }
            unsaved = sosId
        }
    }

    /** "I am safe" was pressed, also if the SOS was never saved. */
    fun endedUnsaved() = change {
        unsaved = null
        val left = records.beginning
        if (left != null && records.load()?.isAbout(left) == true) records.beginning = null
    }

    private fun change(action: () -> Unit): Job =
        scope.launch {
            try {
                lock.withLock { withContext(io) { action() } }
                wakeUps.trySend(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The SOS comes first, and the user has the button.
            }
        }

    /** The same SOS goes on as [newId] after [save], and its texts with it. */
    suspend fun renumber(sosId: Long, newId: Long, save: () -> Unit) {
        lock.withLock {
            withContext(io) {
                // The record knows both numbers, so it does not matter if the app is closed between the two.
                records.load()?.takeIf { it.isAbout(sosId) }?.let { record ->
                    records.save(record.copy(sosId = newId, earlierIds = record.earlierIds + record.sosId))
                    inFlight = inFlight?.let { if (record.isAbout(it.sosId)) it.copy(sosId = newId) else it }
                }
                save()
            }
        }
        wakeUps.trySend(Unit)
    }

    /** Only for an SOS that the user has just started, and only after it is saved. */
    fun started(sosId: Long) {
        scope.launch {
            try {
                lock.withLock {
                    withContext(io) { begin(sosId) }
                }
                wakeUps.trySend(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                starting.value = null // The user gets the button.
            }
        }
    }

    /** What became of one of the [parts] of a text. Returns after it is saved. */
    suspend fun report(ticket: TextTicket, parts: Int, outcome: TextOutcome) {
        lock.withLock {
            withContext(io) {
                val record = records.load()?.takeIf { it.isAbout(ticket.sosId) }
                val step = record?.get(ticket.kind)
                if (step?.state == TextState.Handed && step.attempt == ticket.attempt) {
                    val after = step.after(outcome, parts)
                    val isKnown = inFlight == ticket.copy(sosId = record.sosId)
                    if (after.goodParts + after.badParts >= parts && isKnown) inFlight = null
                    records.save(record.with(ticket.kind, after))
                }
            }
        }
        wakeUps.trySend(Unit)
    }

    private fun TextStep.after(outcome: TextOutcome, parts: Int): TextStep {
        val isGood = outcome == TextOutcome.Sent
        val counted = copy(goodParts = goodParts + if (isGood) 1 else 0, badParts = badParts + if (isGood) 0 else 1)
        return when {
            counted.goodParts + counted.badParts < parts -> counted
            counted.badParts == 0 -> counted.copy(state = TextState.Sent, at = now())
            // Some of it went out. Sending all of it again could be a second text.
            counted.goodParts > 0 -> counted
            else -> counted.failed(outcome)
        }
    }

    private fun TextStep.failed(outcome: TextOutcome): TextStep {
        val refused = refusals + if (outcome == TextOutcome.Refused) 1 else 0
        val isOver = outcome == TextOutcome.Never || refused >= MAX_REFUSALS
        return copy(
            state = if (isOver) TextState.Failed else TextState.Waiting, at = now(), refusals = refused,
            goodParts = 0, badParts = 0,
        )
    }

    // Everything below blocks and needs the lock. Each returns the seconds until the next look, or null for none.

    private fun next(): Long? {
        val record = records.load() ?: return null
        val active = dao.own()?.sosId ?: unsaved
        return when {
            active != null && record.isAbout(active) -> during(record)
            // "I am safe" from an earlier SOS must never arrive during a new one.
            active != null -> forget()
            // The app was closed before this SOS could be saved, so nobody has pressed "I am safe".
            record.endedAt == null && records.beginning == record.sosId -> forget()
            record.endedAt == null -> after(record.copy(endedAt = now()).also(records::save), 0)
            else -> after(record, now() - record.endedAt)
        }
    }

    private fun forget(): Long? {
        records.save(null)
        return null
    }

    private fun during(record: TextRecord): Long? {
        waitForResult(record)?.let { return it }
        val current = dialable(savedNumber())
        val help = record[TextKind.Help]
        return when (help?.state) {
            TextState.ByHand -> null
            null, TextState.Waiting -> if (current.isEmpty()) null else text(record, TextKind.Help, current)
            // Nobody got it yet, so a corrected number gets a new chance.
            TextState.Failed ->
                if (current.isEmpty() || current == record.number) null else text(record, TextKind.Help, current)
            TextState.Handed, TextState.Sent -> addPosition(record, help, current)
        }
    }

    /** If the first text had no position, one more follows as soon as there is one, to the same person. */
    private fun addPosition(record: TextRecord, help: TextStep, current: String): Long? {
        val state = record[TextKind.Position]?.state ?: TextState.Waiting
        if (help.hasPosition || state != TextState.Waiting || current != record.number) return null
        return if (position() == null) LOOK_SECONDS else text(record, TextKind.Position, current)
    }

    private fun after(record: TextRecord, elapsed: Long): Long? {
        val left = SAFE_TEXT_SECONDS - elapsed
        if (left <= 0) return forget()
        waitForResult(record)?.let { return it }
        val earlier = listOfNotNull(record[TextKind.Help], record[TextKind.Position])
        return when {
            // The result of an earlier text may still come.
            earlier.none { it.state == TextState.Sent } ->
                if (earlier.any { it.state == TextState.Handed }) left else forget()

            else -> when (record[TextKind.Safe]?.state) {
                null, TextState.Waiting -> text(record, TextKind.Safe, record.number)
                TextState.Handed -> left
                else -> forget()
            }
        }
    }

    /** While the phone works on a text, nothing else is sent. */
    private fun waitForResult(record: TextRecord): Long? {
        val ticket = inFlight ?: return null
        val step = record[ticket.kind]?.takeIf {
            ticket.sosId == record.sosId && it.attempt == ticket.attempt && it.state == TextState.Handed
        }
        val elapsed = step?.let { now() - it.at } ?: NO_RESULT_SECONDS
        return when (elapsed) {
            in 0 until SLOW_SECONDS -> SLOW_SECONDS - elapsed

            in SLOW_SECONDS until NO_RESULT_SECONDS -> NO_RESULT_SECONDS - elapsed

            else -> {
                inFlight = null
                null
            }
        }
    }

    private fun text(record: TextRecord, kind: TextKind, to: String): Long? {
        // Other tries were for somebody else.
        val before = record[kind]?.takeIf { record.number == to || it.attempt == 0 }
        when (readiness()) {
            TextReadiness.Ready -> Unit

            TextReadiness.NoSim -> {
                if (record[kind] == null) records.save(record.with(kind, TextStep(TextState.Waiting, now())))
                return NOT_READY_SECONDS
            }

            else -> {
                if (kind != TextKind.Help) return NOT_READY_SECONDS
                records.save(record.with(kind, TextStep(TextState.ByHand, now())))
                return null
            }
        }
        if (before != null && before.attempt > 0) {
            val pause = PAUSES.getOrElse(before.attempt - 1) { LONGEST_PAUSE }
            val elapsed = now() - before.at
            // The clock may have been set back.
            if (elapsed in 0 until pause) return pause - elapsed
        }
        return hand(record, kind, to, before)
    }

    private fun hand(record: TextRecord, kind: TextKind, to: String, before: TextStep?): Long? {
        val time = now()
        val point = if (kind == TextKind.Safe) null else position()
        // Counted on also for another number, so that a late result of an old try never fits.
        val attempt = (record[kind]?.attempt ?: 0) + 1
        val step = TextStep(TextState.Handed, time, attempt, before?.refusals ?: 0, hasPosition = point != null)
        val handed = record.copy(number = to).with(kind, step)
        val ticket = TextTicket(record.sosId, kind, attempt)
        records.save(handed)
        val refused = try {
            sender.send(if (kind == TextKind.Safe) EmergencyText.Safe else EmergencyText.Help(point, time), to, ticket)
        } catch (_: Exception) {
            return 0 // Nobody knows whether the phone took it, so it stays as it is.
        }
        if (refused == null) {
            inFlight = ticket
            return SLOW_SECONDS
        }
        records.save(handed.with(kind, step.failed(refused)))
        return 0
    }

    private fun position(): TrackPoint? = try {
        lastPosition()?.takeIf { now() - it.time / 1000 <= MAX_POSITION_AGE_SECONDS }
    } catch (_: Exception) {
        null // A text without a position is better than none.
    }

    private fun show() {
        val record = records.load()?.takeIf { it.endedAt == null }
        number.value = dialable(savedNumber())
        shown.value = record?.let { Shown(it, it.number, statusOf(it)) }
    }

    private fun statusOf(record: TextRecord): TextStatus {
        val help = record[TextKind.Help]
        val position = record[TextKind.Position]
        return when (help?.state) {
            null -> if (dialable(savedNumber()).isEmpty()) TextStatus.ByHand else TextStatus.Sending()
            TextState.ByHand -> TextStatus.ByHand
            TextState.Waiting -> TextStatus.Trying
            TextState.Failed -> TextStatus.Failed
            TextState.Sent, TextState.Handed -> when {
                position?.state == TextState.Sent -> TextStatus.Sent(position.at, position.hasPosition)
                help.state == TextState.Sent -> TextStatus.Sent(help.at, help.hasPosition)
                inFlight != null -> TextStatus.Sending(isSlow = isSlow(record))
                position?.state == TextState.Waiting -> TextStatus.Trying
                else -> TextStatus.Unknown
            }
        }
    }

    private fun isSlow(record: TextRecord): Boolean {
        val step = inFlight?.let { record[it.kind] } ?: return true
        return now() - step.at !in 0 until SLOW_SECONDS
    }
}
