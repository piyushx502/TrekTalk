package com.trektalk.shared.data.sos

import com.trektalk.shared.data.phone.TextSender
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.sos.ContactText
import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.MAX_CONTACTS
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.TextAbility
import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextStatus
import com.trektalk.shared.domain.sos.TextTicket
import com.trektalk.shared.domain.sos.together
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
 * The pauses between tries, for each contact and also from one repeated try to the next of any contact. So all of them
 * together try no more often than one would, and hardly use the battery.
 */
private val PAUSES = listOf(15L, 30L, 60L)
private const val LONGEST_PAUSE = 90L

/**
 * Android asks the user before an app sends more than 30 texts in a while, and counts tries without signal and each
 * part of a long text (SmsUsageMonitor and SMSDispatcher in its source). There the while is one minute, but a phone
 * maker can change it. So the phone gets no more than [MOST_TEXTS] in any half hour. Repeated tries and the second text
 * with the position stop earlier, which leaves one for each contact's first text or "I am safe", and [LEAST_SPARE] at
 * least. With one contact, the tries are then as many as they always were. Whoever was not called for help yet matters
 * most, so that text may go up to [MOST_FIRST_TEXTS].
 */
internal const val MOST_TEXTS = 25
internal const val MOST_FIRST_TEXTS = 29
internal const val LEAST_SPARE = 3
internal const val TEXTS_SECONDS = 30 * 60L

/** If the phone cannot say in how many parts a text goes, it is counted as this many. */
private const val UNKNOWN_PARTS = 2

/** So often may the network refuse a text. Being without signal does not count. */
internal const val MAX_REFUSALS = 5

/** "I am safe now" is of use for as long as somebody may still be worrying, but "now" must not be a lie. */
internal const val SAFE_TEXT_SECONDS = 12 * 60 * 60L

/** How soon to look again for a position, or for a SIM card. */
private const val LOOK_SECONDS = 5L
private const val NOT_READY_SECONDS = 30L

/**
 * Texts the emergency contacts during this phone's own SOS. It is told of an SOS after that is saved, or as soon as
 * saving has failed. It runs on its own and lets no error out, so the SOS to the squads never waits for it. Whatever is
 * given to the phone is saved before, so that a text never goes out twice. Each contact has its own steps, and none
 * waits for the result of another.
 */
class EmergencyTexts(
    settings: LocalSettings,
    private val sender: TextSender,
    private val dao: SosDao,
    private val savedContacts: () -> List<SosContact>,
    /** The newest place this phone knows for itself. May block. */
    private val lastPosition: () -> TrackPoint?,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    private val now: () -> Long = ::secondsNow,
) {
    private class Shown(val record: TextRecord, val statuses: Map<String, TextStatus>)

    /** A text that could go to [number] now or later. [rank] 0 is a first text, 1 a repeated one, 2 the position. */
    private class Due(val number: String, val kind: TextKind, val before: TextStep?, val rank: Int)

    /** What there is to do, and in how many seconds to look again. */
    private class Plan {
        val due = mutableListOf<Due>()
        val waits = mutableListOf<Long>()
    }

    private val records = TextRecords(settings)
    private val lock = Mutex()
    private val wakeUps = Channel<Unit>(Channel.CONFLATED)

    /** The tries whose results this run of the app is waiting for. */
    private val inFlight = mutableSetOf<Int>()

    /** The SOS that goes on, but cannot be saved, mostly because the storage is full. */
    private var unsaved: Long? = null

    private val shown = MutableStateFlow<Shown?>(null)
    private val starting = MutableStateFlow<Long?>(null)
    private val contacts = MutableStateFlow(savedContacts())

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
        contacts.value = savedContacts()
        wakeUps.trySend(Unit)
    }

    /** What to say about the text to each contact during this SOS, in the order of the list. */
    fun statuses(sosId: Long): Flow<List<ContactText>> =
        combine(shown, starting, contacts, ability) { shown, starting, contacts, ability ->
            val known = shown?.takeIf { it.record.isAbout(sosId) }
            val isSoon = ability == TextAbility.Allowed &&
                if (known != null) !known.record.byHand else starting == sosId
            contacts.map { contact ->
                val status = known?.run { statuses[record.placeOf(contact.number)] }
                ContactText(contact, status ?: if (isSoon) TextStatus.Sending() else TextStatus.ByHand)
            }
        }.distinctUntilChanged()

    /** The same in one word. */
    fun status(sosId: Long): Flow<TextStatus> = statuses(sosId).map { it.together() }.distinctUntilChanged()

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
            inFlight.clear()
        }
        records.beginning = null
        unsaved = null
    }

    /** The SOS could not be saved yet. The contact must not wait for that. More than one call changes nothing. */
    fun startedUnsaved(sosId: Long) = change {
        if (unsaved != sosId && dao.own() == null) {
            if (records.load()?.isAbout(sosId) != true) {
                records.save(TextRecord(sosId))
                inFlight.clear()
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
                val number = record?.people?.entries?.find { (_, steps) ->
                    val step = steps[ticket.kind]
                    step?.state == TextState.Handed && step.attempt == ticket.attempt
                }?.key
                if (record != null && number != null) {
                    val after = checkNotNull(record.steps(number)[ticket.kind]).after(outcome, parts)
                    if (after.goodParts + after.badParts >= parts) inFlight -= ticket.attempt
                    val saved = record.with(number, ticket.kind, after)
                    records.save(if (after.state == TextState.Sent) saved.copy(lastSentAt = now()) else saved)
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

    /** One text at most. After one, the next look comes at once, so that the first texts go out one after another. */
    private fun next(): Long? {
        val record = records.load() ?: return null
        val active = dao.own()?.sosId ?: unsaved
        return when {
            active != null && record.isAbout(active) -> during(record)
            // "I am safe" from an earlier SOS must never arrive during a new one.
            active != null -> forget()
            // The app was closed before this SOS could be saved, so nobody has pressed "I am safe".
            record.endedAt == null && records.beginning == record.sosId -> forget()
            record.endedAt == null -> after(record.copy(endedAt = now(), retries = 0).also(records::save), 0)
            else -> after(record, now() - record.endedAt)
        }
    }

    private fun forget(): Long? {
        records.save(null)
        return null
    }

    private fun numbers(record: TextRecord): List<String> = savedContacts().map { record.placeOf(it.number) }.distinct()

    private fun during(record: TextRecord): Long? {
        val plan = Plan()
        val hasPosition by lazy { position() != null }
        for (number in numbers(record)) {
            val steps = record.steps(number)
            if (isBusy(steps, plan)) continue
            val help = steps[TextKind.Help]
            when (help?.state) {
                null, TextState.Waiting -> if (!record.byHand) plan.add(number, TextKind.Help, help)

                TextState.Handed, TextState.Sent -> {
                    // If the first text had no position, one more follows as soon as there is one.
                    val before = steps[TextKind.Position]
                    if (!help.hasPosition && (before == null || before.state == TextState.Waiting)) {
                        if (hasPosition) plan.add(number, TextKind.Position, before) else plan.waits += LOOK_SECONDS
                    }
                }

                TextState.Failed, TextState.ByHand -> Unit
            }
        }
        return carryOut(record, plan)
    }

    private fun after(record: TextRecord, elapsed: Long): Long? {
        val left = SAFE_TEXT_SECONDS - elapsed
        if (left <= 0) return forget()
        val plan = Plan()
        // In the order of the list, and after them those who were removed from it.
        for (number in (numbers(record) + record.people.keys).distinct()) {
            val steps = record.steps(number)
            if (isBusy(steps, plan)) continue
            val earlier = listOfNotNull(steps[TextKind.Help], steps[TextKind.Position])
            val safe = steps[TextKind.Safe]
            when {
                // The result of an earlier text may still come.
                earlier.none { it.state == TextState.Sent } ->
                    if (earlier.any { it.state == TextState.Handed }) plan.waits += left

                safe == null || safe.state == TextState.Waiting -> plan.add(number, TextKind.Safe, safe)
                safe.state == TextState.Handed -> plan.waits += left
            }
        }
        return if (plan.due.isEmpty() && plan.waits.isEmpty()) forget() else carryOut(record, plan)
    }

    private fun Plan.add(number: String, kind: TextKind, before: TextStep?) {
        val rank = when {
            kind == TextKind.Position -> 2
            before == null || before.attempt == 0 -> 0
            else -> 1
        }
        due += Due(number, kind, before, rank)
    }

    /** While the phone works on a text for somebody, nothing else is sent to them. */
    private fun isBusy(steps: Map<TextKind, TextStep>, plan: Plan): Boolean {
        var isBusy = false
        for (step in steps.values) {
            if (step.state != TextState.Handed || step.attempt !in inFlight) continue
            val elapsed = now() - step.at
            if (elapsed in 0 until NO_RESULT_SECONDS) {
                isBusy = true
                plan.waits += if (elapsed < SLOW_SECONDS) SLOW_SECONDS - elapsed else NO_RESULT_SECONDS - elapsed
            } else {
                inFlight -= step.attempt
            }
        }
        return isBusy
    }

    /** How long a repeated try still has to wait, or 0. */
    private fun pause(record: TextRecord, before: TextStep?): Long {
        if (before == null || before.attempt == 0) return 0
        // Something went out since this one failed, so there is signal again. Not if the clock was set back since then.
        if (record.lastSentAt > before.at && record.lastSentAt <= now()) return 0
        val own = left(before.at, pauseAfter(before.attempt))
        val shared = if (record.retries == 0) 0 else left(record.lastRetryAt, pauseAfter(record.retries))
        return maxOf(own, shared)
    }

    private fun pauseAfter(tries: Int) = PAUSES.getOrElse(tries - 1) { LONGEST_PAUSE }

    private fun left(since: Long, pause: Long): Long {
        val elapsed = now() - since
        // The clock may have been set back.
        return if (elapsed in 0 until pause) pause - elapsed else 0
    }

    /**
     * What was given to the phone in the last half hour. A time in the future means that the clock was set back. It
     * counts as now, so that it can never hold up texts for longer than half an hour.
     */
    private fun recentTexts(): List<Long> {
        val time = now()
        val saved = records.given
        val recent = saved.map { minOf(it, time) }.filter { time - it < TEXTS_SECONDS }.sorted()
        if (recent != saved) records.given = recent
        return recent
    }

    private fun carryOut(record: TextRecord, plan: Plan): Long? {
        val ready = plan.due.filter { due ->
            val wait = pause(record, due.before)
            if (wait > 0) plan.waits += wait
            wait == 0L
        }
        // First texts, then those who have waited longest, so that each gets a turn.
        val due = ready.minWithOrNull(
            compareBy<Due> { it.rank }.thenBy { if (it.rank == 0) 0L else it.before?.at ?: 0L },
        ) ?: return plan.waits.minOrNull()
        val withoutHelp = plan.due.filter { it.kind == TextKind.Help }.map { it.number }
        when (readiness()) {
            TextReadiness.Ready -> Unit

            TextReadiness.NoSim -> {
                noteWaiting(record, withoutHelp)
                return NOT_READY_SECONDS
            }

            else -> {
                if (due.kind != TextKind.Help) return NOT_READY_SECONDS
                records.save(record.copy(byHand = true))
                return 0
            }
        }
        val time = now()
        val point = if (due.kind == TextKind.Safe) null else position()
        val text = if (due.kind == TextKind.Safe) EmergencyText.Safe else EmergencyText.Help(point, time)
        val parts = parts(text)
        val given = recentTexts()
        val most = when {
            due.rank > 0 -> MOST_TEXTS - record.people.size.coerceIn(LEAST_SPARE, MAX_CONTACTS)
            due.kind == TextKind.Help -> MOST_FIRST_TEXTS
            else -> MOST_TEXTS
        }
        val tooMany = given.size + parts - most
        if (tooMany > 0) {
            // Whoever has nothing yet reads that the app is still trying, and gets the button.
            noteWaiting(record, withoutHelp)
            val free = given.getOrNull(tooMany - 1)?.let { it + TEXTS_SECONDS - time } ?: TEXTS_SECONDS
            return (plan.waits + free).min()
        }
        // Counted and noted before the phone gets it.
        records.given = given + List(parts) { time }
        hand(record, due, text, point != null)
        return 0
    }

    private fun parts(text: EmergencyText): Int = try {
        sender.parts(text).coerceAtLeast(1)
    } catch (_: Exception) {
        UNKNOWN_PARTS
    }

    private fun noteWaiting(record: TextRecord, numbers: List<String>) {
        val new = numbers.filter { record.steps(it)[TextKind.Help] == null }
        if (new.isEmpty()) return
        val step = TextStep(TextState.Waiting, now())
        records.save(new.fold(record) { all, number -> all.with(number, TextKind.Help, step) })
    }

    private fun hand(record: TextRecord, due: Due, text: EmergencyText, hasPosition: Boolean) {
        val time = now()
        val attempt = record.tries + 1
        val step = TextStep(TextState.Handed, time, attempt, due.before?.refusals ?: 0, hasPosition = hasPosition)
        val isRepeated = (due.before?.attempt ?: 0) > 0
        val handed = record.with(due.number, due.kind, step).copy(
            tries = attempt,
            retries = record.retries + if (isRepeated) 1 else 0,
            lastRetryAt = if (isRepeated) time else record.lastRetryAt,
        )
        records.save(handed)
        val refused = try {
            sender.send(text, due.number, TextTicket(record.sosId, due.kind, attempt))
        } catch (_: Exception) {
            return // Nobody knows whether the phone took it, so it stays as it is.
        }
        if (refused == null) {
            inFlight += attempt
        } else {
            records.save(handed.with(due.number, due.kind, step.failed(refused)))
        }
    }

    private fun position(): TrackPoint? = try {
        lastPosition()?.takeIf { now() - it.time / 1000 <= MAX_POSITION_AGE_SECONDS }
    } catch (_: Exception) {
        null // A text without a position is better than none.
    }

    private fun show() {
        val record = records.load()?.takeIf { it.endedAt == null }
        contacts.value = savedContacts()
        shown.value = record?.let { all -> Shown(all, all.people.mapValues { statusOf(all, it.value) }) }
    }

    private fun statusOf(record: TextRecord, steps: Map<TextKind, TextStep>): TextStatus {
        val help = steps[TextKind.Help]
        val position = steps[TextKind.Position]
        val isByHand = record.byHand && help?.state != TextState.Sent && help?.state != TextState.Handed
        if (isByHand) return TextStatus.ByHand
        return when (help?.state) {
            null -> TextStatus.Sending()
            TextState.ByHand -> TextStatus.ByHand
            TextState.Waiting -> TextStatus.Trying
            TextState.Failed -> TextStatus.Failed
            TextState.Sent, TextState.Handed -> {
                val working = steps.values.find { it.state == TextState.Handed && it.attempt in inFlight }
                when {
                    position?.state == TextState.Sent -> TextStatus.Sent(position.at, position.hasPosition)
                    help.state == TextState.Sent -> TextStatus.Sent(help.at, help.hasPosition)
                    working != null -> TextStatus.Sending(isSlow = now() - working.at !in 0 until SLOW_SECONDS)
                    position?.state == TextState.Waiting -> TextStatus.Trying
                    else -> TextStatus.Unknown
                }
            }
        }
    }
}
