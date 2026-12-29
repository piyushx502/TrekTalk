package com.trektalk.shared.data.sos

import com.trektalk.shared.data.squad.SquadListener
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.toLocation
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MAX_AGE_SECONDS
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.message.SOS_FRESH_SECONDS
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.shared.domain.sos.SosSquad
import com.trektalk.shared.domain.sos.oneForEach
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.OwnSosEntity
import com.trektalk.shared.storage.OwnSosSquadEntity
import com.trektalk.shared.storage.SosAlertEntity
import com.trektalk.shared.storage.SosAnswerEntity
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

const val SOS_SECONDS = 30L
const val ANSWERED_SOS_SECONDS = 2 * 60L

/** With several squads each gets it less often, because the server takes 300 urgent messages an hour from a person. */
private const val SECONDS_FOR_EACH_SQUAD = 15L

/** How long leaving a squad waits for "I am safe" to be sent. */
private const val LEAVE_MILLIS = 8_000L

/** How soon to save again what could not be saved, mostly because the storage is full. */
private const val SAVE_AGAIN_MILLIS = 1_000L

private const val TEXTS_MILLIS = 1_000L

/** How long a squad may still be there after the user has left it. Then something went wrong, and it stays. */
private const val GONE_MILLIS = 60_000L

/** A place older than this says nothing about where the person is now. */
internal const val MAX_POSITION_AGE_SECONDS = 24 * 60 * 60L

/**
 * Sends this phone's SOS until it is ended, and keeps the SOS of others. Everything is saved before a squad gets it,
 * so an SOS continues after the app was closed or the phone restarted. Every squad has its own copy and its own state,
 * so that trouble in one never delays the SOS for another.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SosCenter(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    private val ownSenderId: (roomId: String) -> Long,
    private val scope: CoroutineScope,
    private val io: CoroutineContext,
    /** The newest place this phone knows for itself. May block. */
    private val lastPosition: () -> TrackPoint?,
    private val batteryPercent: () -> Int?,
    private val isRecording: StateFlow<Boolean>,
    private val now: () -> Long = ::secondsNow,
    /** The text to the emergency contact. It works on its own, and does not wait for full storage. */
    private val texts: EmergencyTexts? = null,
) : SquadListener {
    private class LastSent(val time: Long, val positionAge: Long?)

    private val dao = database.sosDao()

    /** Outbox IDs of the active SOS, and of every SOS message the server has stored. */
    private val queued = MutableStateFlow(emptySet<Long>())
    private val stored = MutableStateFlow(emptySet<Long>())

    /** The user's last press of SOS or "I am safe". Only it counts, also if an earlier one could not be saved yet. */
    private var lastPress: Job? = null

    private class Pressed(val sos: OwnSosEntity, val rooms: List<String>)

    /**
     * The SOS as it was pressed, until "I am safe". Only it is known if nothing can be saved. Pressing again goes on
     * with it, so that the contact gets one text.
     */
    private val pressed = MutableStateFlow<Pressed?>(null)

    /** The user is just leaving these squads. */
    private val leavingRooms = MutableStateFlow(emptySet<String>())

    /** Like [own], but its first value is already what is saved. */
    val savedOwn: Flow<OwnSos?> = dao.observeOwn().distinctUntilChanged()
        .flatMapLatest { if (it == null) flowOf(null) else withSquads(it, dao.observeSquads(it.sosId)) }

    private val pressedOwn: Flow<OwnSos?> = pressed.flatMapLatest { pressed ->
        if (pressed == null) {
            flowOf(null)
        } else {
            withSquads(pressed.sos, flowOf(pressed.rooms.map { OwnSosSquadEntity(pressed.sos.sosId, it) }))
        }
    }

    /** Also one that could not be saved, because the user must see it and be able to end it. */
    val own: StateFlow<OwnSos?> = combine(savedOwn, pressedOwn) { saved, pressed -> saved ?: pressed }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Whether this phone has an SOS. Unlike [own], it says nothing before the storage is read. */
    val isOn: Flow<Boolean> = combine(savedOwn, pressedOwn) { saved, pressed -> saved != null || pressed != null }

    /** Who would get an SOS that is started now. */
    val audience: Flow<SosAudience> = flow {
        val squads = squads()
        if (squads == null) {
            emit(SosAudience.Nobody)
        } else {
            emitAll(combine(isRecording, squads.livingRooms, squads.trekCompany) { _, _, _ -> audienceNow() })
        }
    }.distinctUntilChanged()

    /** Everything that is still shown, also what is over or was seen. */
    val alerts: StateFlow<List<SosAlert>> = shownAlerts().stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The [SosAlert.key] of each SOS that must sound the alarm. */
    val ringing: Flow<Set<String>> = shownAlerts().transformLatest { alerts ->
        while (true) {
            val time = now()
            val ringing = alerts.filter { it.isRinging(time) }
            emit(ringing.map { it.key }.toSet())
            val next = ringing.minOfOrNull { it.alarmUntil } ?: break
            delay((next - time) * 1000)
        }
    }.distinctUntilChanged()

    /** True while the alarm must sound. */
    val alarm: Flow<Boolean> = ringing.map { it.isNotEmpty() }.distinctUntilChanged()

    init {
        scope.launch {
            val rooms = squads()?.roomIds.orEmpty()
            withContext(io) {
                try {
                    dao.deleteAlertsBefore(now() - MAX_AGE_SECONDS)
                    takeOverOldEnds(rooms)
                } catch (_: Exception) {
                    // With full storage the next start does it. An SOS that goes on must not wait for it.
                }
            }
            dao.observeOwn().map { it?.sosId }.distinctUntilChanged()
                .collectLatest { sosId ->
                    if (sosId != null) {
                        keepSending(sosId)
                    } else {
                        queued.value = emptySet()
                        stored.value = emptySet()
                    }
                }
        }
        scope.launch { keepLines() }
        tellEach(dao.observeUntoldEnds(), { it.sosId to it.roomId }) { end ->
            tell(end.roomId, Content.SosClear(end.sosId))
            untilSaved { dao.setEndTold(end.sosId, end.roomId) }
        }
        tellEach(dao.observeUnanswered(), { Triple(it.roomId, it.senderId, it.sosId) }) { alert ->
            tell(alert.roomId, Content.SosAck(alert.senderId, alert.sosId))
            untilSaved { dao.setAnswered(alert.roomId, alert.senderId, alert.sosId) }
        }
    }

    /**
     * The lines in the chats follow what is saved about each SOS. They have their own way, so that they can never hold
     * up an SOS, its alarm or its end.
     */
    private suspend fun keepLines() {
        val squads = squads() ?: return
        val saved = database.invalidationTracker.createFlow("sos_alerts", "own_sos", "own_sos_squads")
        combine(saved, squads.livingRooms) { _, rooms -> rooms }.collectLatest { rooms ->
            untilSaved { database.sosLineDao().refresh(rooms, now() - KEEP_CHAT_SECONDS, now()) }
        }
    }

    /** Like [alerts], but its first value is already what is saved. */
    fun shownAlerts(): Flow<List<SosAlert>> =
        dao.observeAlerts().map { alerts -> alerts.map { it.toAlert() }.oneForEach() }

    /** Tells each one on its own, because a squad that this phone cannot send to yet may take a long time. */
    private fun <T> tellEach(waiting: Flow<List<T>>, key: (T) -> Any, tell: suspend (T) -> Unit) {
        scope.launch {
            val started = mutableSetOf<Any>()
            waiting.collect { all ->
                for (one in all) {
                    val id = key(one)
                    if (started.add(id)) {
                        launch {
                            try {
                                tell(one)
                            } finally {
                                started.remove(id)
                            }
                        }
                    }
                }
            }
        }
    }

    /** An SOS that ended in version 0.8.0 or earlier, just before the app was closed. */
    private fun takeOverOldEnds(rooms: List<String>) {
        for (sos in dao.endsWithoutSquads()) dao.addSquads(rooms.map { OwnSosSquadEntity(sos.sosId, it) })
    }

    private fun withSquads(sos: OwnSosEntity, squads: Flow<List<OwnSosSquadEntity>>): Flow<OwnSos?> = combine(
        squads, dao.observeAnswers(sos.sosId), database.memberDao().observeAll(),
        database.squadCardDao().observeAll(),
    ) { squads, answers, members, cards ->
        OwnSos(
            sos.sosId, sos.startedAt, sos.endedAt, sos.onlyContact,
            squads.map { squad ->
                SosSquad(
                    squad.roomId, squad.sentAt,
                    members.filter { it.roomId == squad.roomId }.map { it.name },
                    // Answers without a squad are from version 0.8.0 and earlier, when there was only one.
                    answers.filter { it.roomId == squad.roomId || it.roomId.isEmpty() }.map { it.toAnswer() },
                    cards.find { it.roomId == squad.roomId }?.name.orEmpty(),
                )
            },
        )
    }.distinctUntilChanged()

    // This phone's own SOS

    /** From storage, because [own] is still null for a moment after the app was started. */
    suspend fun hasOwn(): Boolean = withContext(io) { dao.own() != null }

    /** Everything about others that is saved, also what is no longer shown. */
    suspend fun knownAlerts(): List<SosAlertEntity> = withContext(io) { dao.allAlerts() }

    fun audienceNow(): SosAudience {
        val squads = squads()
        val isOnTrek = isRecording.value
        return when {
            isOnTrek && squads?.trekCompany?.value == TrekCompany.OnlyMe -> SosAudience.EmergencyContact
            squads == null || squads.livingRoomIds.isEmpty() -> SosAudience.Nobody
            isOnTrek && squads.trekRoomId != null -> SosAudience.TrekSquad
            else -> SosAudience.AllSquads
        }
    }

    /** Full storage must not close the app during an SOS, and some of it may be free again in the next moment. */
    private suspend fun untilSaved(onFailure: () -> Unit = {}, save: suspend () -> Unit) {
        while (true) {
            try {
                return withContext(io) { save() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onFailure()
                delay(SAVE_AGAIN_MILLIS)
            }
        }
    }

    /** Call from the main thread, so that the order of the presses is known. */
    private fun press(onFailure: () -> Unit = {}, save: suspend () -> Unit) {
        val before = lastPress
        before?.cancel()
        lastPress = scope.launch(io) {
            // It may be in the middle of saving, and what it saves must not come after this.
            withContext(NonCancellable) { before?.join() }
            untilSaved(onFailure, save)
        }
    }

    /** Who gets it is fixed here, and stays so until the user is safe. */
    fun start() {
        val audience = audienceNow()
        val rooms = when (audience) {
            SosAudience.TrekSquad -> listOfNotNull(squads()?.trekRoomId)
            SosAudience.AllSquads -> squads()?.livingRoomIds.orEmpty()
            SosAudience.Nobody, SosAudience.EmergencyContact -> emptyList()
        }
        val sos = OwnSosEntity(
            pressed.value?.sos?.sosId ?: Random.nextLong(), now(),
            onlyContact = audience == SosAudience.EmergencyContact,
        )
        pressed.value = Pressed(sos, rooms)
        texts?.starting(sos.sosId)
        press(onFailure = { texts?.startedUnsaved(sos.sosId) }) {
            texts?.aboutToSave(sos.sosId)
            // Pressing the button again during an SOS starts nothing, and must not text again.
            if (dao.startOwn(sos, rooms)) texts?.started(sos.sosId)
        }
    }

    /** For an SOS that no squad gets: only the emergency contact, or a squad the user has left since. */
    fun tellSquads() {
        // A squad that the user is leaving could never be told the end.
        val rooms = squads()?.livingRoomIds.orEmpty() - leavingRooms.value
        if (rooms.isEmpty()) return
        val sosId = own.value?.sosId ?: return
        val newId = Random.nextLong()
        scope.launch {
            untilSaved {
                val saved = dao.own()?.sosId
                when {
                    // It is tried again until the SOS is saved.
                    saved == null && pressed.value?.sos?.sosId == sosId -> error("Not saved yet")

                    // Only for the SOS that the user sees now, also if it takes long to save.
                    saved != sosId -> Unit

                    !dao.needsNewId(sosId, rooms) -> dao.addSquadsToOwn(rooms)

                    texts == null -> dao.tellAnew(sosId, newId, rooms)

                    else -> texts.renumber(sosId, newId) { dao.tellAnew(sosId, newId, rooms) }
                }
            }
        }
    }

    /** "I am safe". */
    fun end() {
        pressed.value = null
        press {
            // Otherwise the texts could take this for the end of an SOS that was never saved. They must not hold it up.
            withTimeoutOrNull(TEXTS_MILLIS) { texts?.endedUnsaved()?.join() }
            database.inTransaction {
                dao.endOwn(now())
                database.messageDao().dropFromOutbox(MessageType.Sos.code)
            }
        }
    }

    private suspend fun keepSending(sosId: Long) = coroutineScope {
        queued.value = emptySet()
        stored.value = emptySet()
        launch { findSquads(sosId) }
        val sending = mutableMapOf<String, Job>()
        dao.observeSquads(sosId).map { squads -> squads.map { it.roomId } }.distinctUntilChanged().collect { rooms ->
            for (gone in sending.keys - rooms.toSet()) sending.remove(gone)?.cancel()
            for (room in rooms - sending.keys) sending[room] = launch { keepSending(sosId, room) { sending.size } }
        }
    }

    /**
     * If the phone was in no squad when the SOS started, the first ones it joins get it. It is the same for an SOS that
     * version 0.8.0 or earlier started.
     */
    private suspend fun findSquads(sosId: Long) {
        while (withContext(io) { dao.own()?.onlyContact == false && dao.countSquads(sosId) == 0 }) {
            val rooms = squads()?.livingRoomIds.orEmpty()
            if (rooms.isNotEmpty()) {
                untilSaved {
                    val sos = dao.own()
                    val squads = rooms.map { room ->
                        OwnSosSquadEntity(sosId, room, if (room == sos?.sentRoomId) sos.sentAt else null)
                    }
                    dao.addSquads(squads)
                }
            }
            delay(1_000)
        }
    }

    private suspend fun keepSending(sosId: Long, roomId: String, countSquads: () -> Int) {
        var last: LastSent? = null
        while (true) {
            try {
                val time = now()
                val point = withContext(io) { lastPosition() }
                    ?.takeIf { time - it.time / 1000 <= MAX_POSITION_AGE_SECONDS }
                val age = point?.let { (time - it.time / 1000).coerceAtLeast(0) }
                val isAnswered = withContext(io) { dao.countAnswers(sosId, roomId) } > 0
                val shortest = maxOf(SOS_SECONDS, SECONDS_FOR_EACH_SQUAD * countSquads())
                val pause = if (isAnswered) maxOf(ANSWERED_SOS_SECONDS, shortest) else shortest
                val isDue = last == null || time - last.time !in 0 until pause ||
                    (age != null && isMuchBetter(age, last.positionAge))
                if (isDue && queue(sosId, roomId, point, age, time)) last = LastSent(time, age)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Mostly full storage. The next look tries again.
            }
            delay(1_000)
        }
    }

    private fun isMuchBetter(age: Long, sentAge: Long?) = sentAge == null || (sentAge > 60 && age <= 15)

    private suspend fun queue(sosId: Long, roomId: String, point: TrackPoint?, age: Long?, time: Long): Boolean {
        val squads = squads() ?: return false
        // Without signal, only the newest one waits for this squad.
        withContext(io) { database.messageDao().dropFromOutbox(MessageType.Sos.code, roomId) }
        val content = Content.Sos(sosId, point?.toLocation(batteryPercent()), "", age?.toInt() ?: 0)
        val id = squads.queue(roomId, content, time)?.outboxId ?: return false
        queued.update { it + id }
        if (id in stored.value) withContext(io) { markSent(roomId) }
        return true
    }

    private fun markSent(roomId: String) {
        val sosId = dao.own()?.sosId ?: return
        dao.setSent(sosId, now(), roomId)
    }

    /** Waits until the message is safely in the outbox. Does nothing if the phone is not in that squad any more. */
    private suspend fun tell(roomId: String, content: Content) {
        while (true) {
            val squads = squads() ?: return
            try {
                if (roomId !in squads.roomIds || squads.queue(roomId, content, now()) != null) return
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Mostly full storage. It waits like a phone without a key.
            }
            delay(2_000)
        }
    }

    /** Whoever leaves a squad during an SOS can never end it there later, so "I am safe" goes first. */
    override suspend fun leaving(roomId: String): Boolean {
        leavingRooms.update { it + roomId }
        try {
            return endIn(roomId)
        } finally {
            scope.launch {
                // Leaving may still wait for the server.
                withTimeoutOrNull(GONE_MILLIS) { while (roomId in squads()?.roomIds.orEmpty()) delay(200) }
                leavingRooms.update { it - roomId }
            }
        }
    }

    private suspend fun endIn(roomId: String): Boolean {
        val active = withContext(io) {
            dao.activeIn(roomId)?.also {
                dao.setLeft(roomId)
                database.messageDao().dropFromOutbox(MessageType.Sos.code, roomId)
            }
        }
        val isTold = withTimeoutOrNull(LEAVE_MILLIS) {
            if (active != null) {
                tell(roomId, Content.SosClear(active.sosId))
                // Whoever comes back needs a new SOS there, because the others ignore what they know as over.
                withContext(io) { dao.setEndTold(active.sosId, roomId) }
            }
            // Also one that was ended a moment ago.
            while (withContext(io) { database.messageDao().countInOutbox(MessageType.SosClear.code, roomId) } > 0) {
                delay(200)
            }
            true
        }
        return isTold ?: (active != null && active.sentAt == null)
    }

    override fun sent(message: OutboxMessage) {
        if (message.type != MessageType.Sos.code) return
        stored.update { it + message.id }
        if (message.id in queued.value) markSent(message.squadId)
    }

    /** It is sent again within [SOS_SECONDS]. */
    override fun notSent(type: MessageType) = Unit

    // The SOS of others

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        val senderId = message.id.senderId
        when (val content = message.content) {
            is Content.Sos -> sosReceived(roomId, senderId, message, content, live)

            is Content.SosClear -> {
                // If only the end arrives, there is nothing to show.
                val alert = dao.alert(roomId, senderId, content.sosId)
                    ?: SosAlertEntity(roomId, senderId, content.sosId, null, message.time, 0, closed = true)
                if (alert.endedAt == null) dao.save(alert.copy(endedAt = message.time))
            }

            is Content.SosAck ->
                if (content.sosSenderId == ownSenderId(roomId) && content.sosId == dao.own()?.sosId) {
                    val member = member(roomId, senderId)
                    dao.addAnswer(SosAnswerEntity(content.sosId, senderId, member?.name, roomId, member?.userId))
                }

            else -> Unit
        }
    }

    private fun sosReceived(
        roomId: String, senderId: Long, message: ReceivedMessage, content: Content.Sos, live: Boolean,
    ) {
        val time = message.time
        val known = dao.alert(roomId, senderId, content.sosId)
        if (known?.endedAt != null) return
        // One that arrives live was sent just now, even if the sender's clock is slow.
        // The same is true for what the server got just now. A phone sends only an SOS that still goes on.
        val age = minOf(now() - time, message.storedAt?.let { (now() - it).coerceAtLeast(0) } ?: Long.MAX_VALUE)
        val fresh = if (live) SOS_FRESH_SECONDS else SOS_FRESH_SECONDS - age
        val alarmUntil = if (fresh > 0) now() + fresh else 0
        val member = member(roomId, senderId)
        val userId = member?.userId ?: known?.userId
        // Somebody who shares several squads with this phone sends it to each of them. Seen once is seen everywhere.
        val copies = userId?.let { dao.copies(it, content.sosId) }.orEmpty().filter { it.roomId != roomId }
        val alert = known ?: SosAlertEntity(
            roomId, senderId, content.sosId, null, time, alarmUntil,
            seen = copies.any { it.seen }, closed = copies.any { it.closed },
        )
        val isNewer = time >= alert.time
        val position = content.position?.takeIf { isNewer }
        dao.closeEarlier(roomId, senderId, content.sosId, time)
        dao.save(
            alert.copy(
                name = member?.name ?: alert.name,
                userId = userId,
                time = maxOf(time, alert.time),
                startedAt = minOf(time, alert.startedAt.takeIf { it > 0 } ?: alert.time),
                alarmUntil = maxOf(alarmUntil, alert.alarmUntil),
                latitude = position?.latitude ?: alert.latitude,
                longitude = position?.longitude ?: alert.longitude,
                positionTime = position?.let {
                    time - content.positionAgeSeconds
                } ?: alert.positionTime,
                batteryPercent = position?.batteryPercent ?: alert.batteryPercent,
                closed = alert.closed && alarmUntil == 0L,
            ),
        )
    }

    private fun member(roomId: String, senderId: Long) =
        database.memberDao().all(roomId).find { it.senderId == senderId }

    /** Stops the alarm and tells the person. */
    fun seen(alert: SosAlert) {
        scope.launch {
            untilSaved { for (copy in copies(alert)) dao.setSeen(copy.roomId, copy.senderId, copy.sosId) }
        }
    }

    fun close(alert: SosAlert) {
        scope.launch {
            untilSaved { for (copy in copies(alert)) dao.close(copy.roomId, copy.senderId, copy.sosId) }
        }
    }

    /** Null if it is over or not known any more. Also one that the user has closed is shown again. */
    suspend fun reopen(roomId: String, senderId: Long, sosId: Long): SosAlert? = withContext(io) {
        val alert = dao.alert(roomId, senderId, sosId)?.takeIf { it.endedAt == null } ?: return@withContext null
        if (alert.closed) dao.reopen(roomId, senderId, sosId)
        alert.toAlert()
    }

    private fun copies(alert: SosAlert): List<SosAlertEntity> =
        alert.userId?.let { dao.copies(it, alert.sosId) }.orEmpty()
            .ifEmpty { listOfNotNull(dao.alert(alert.roomId, alert.senderId, alert.sosId)) }
}
