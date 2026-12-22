package com.trektalk.shared.data.sos

import com.trektalk.shared.data.squad.SquadListener
import com.trektalk.shared.data.squad.SquadRepository
import com.trektalk.shared.data.squad.toLocation
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MAX_AGE_SECONDS
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.message.SOS_FRESH_SECONDS
import com.trektalk.shared.domain.secondsNow
import com.trektalk.shared.domain.sos.OwnSos
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.SosAnswer
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.OwnSosEntity
import com.trektalk.shared.storage.SosAlertEntity
import com.trektalk.shared.storage.SosAnswerEntity
import com.trektalk.shared.storage.TrekDatabase
import com.trektalk.shared.storage.inTransaction
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val SOS_SECONDS = 30L
const val ANSWERED_SOS_SECONDS = 2 * 60L

/** A place older than this says nothing about where the person is now. */
private const val MAX_POSITION_AGE_SECONDS = 24 * 60 * 60L

/**
 * Sends this phone's SOS until it is ended, and keeps the SOS of others. Everything is saved before anything is sent,
 * so an SOS continues after the app was closed or the phone restarted.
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
    private val now: () -> Long = ::secondsNow,
) : SquadListener {
    private class LastSent(val roomId: String?, val time: Long, val positionAge: Long?)

    private val dao = database.sosDao()

    /** Outbox IDs of the active SOS, and of every SOS message the server has stored. */
    private val queued = MutableStateFlow(emptySet<Long>())
    private val stored = MutableStateFlow(emptySet<Long>())

    val own: StateFlow<OwnSos?> = dao.observeOwn().map {
        it?.toOwnSos()
    }.stateIn(scope, SharingStarted.Eagerly, null)
    val answers: Flow<List<SosAnswer>> = dao.observeOwn().map { it?.sosId }.distinctUntilChanged()
        .flatMapLatest { if (it == null) flowOf(emptyList()) else dao.observeAnswers(it) }
        .map { answers -> answers.map { it.toAnswer() } }

    /** Everything that is still shown, also what is over or was seen. */
    val alerts: StateFlow<List<SosAlert>> = dao.observeAlerts().map { alerts ->
        alerts.map { it.toAlert() }
    }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** True while the alarm must sound. */
    val alarm: Flow<Boolean> = dao.observeAlerts().transformLatest { alerts ->
        val until = alerts.filter {
            !it.seen && it.endedAt == null
        }.maxOfOrNull { it.alarmUntil } ?: 0
        val left = until - now()
        emit(left > 0)
        if (left > 0) {
            delay(left * 1000)
            emit(false)
        }
    }.distinctUntilChanged()

    init {
        scope.launch {
            withContext(io) { dao.deleteAlertsBefore(now() - MAX_AGE_SECONDS) }
            dao.observeOwn().map { it?.sosId }.distinctUntilChanged()
                .collectLatest { sosId -> if (sosId != null) keepSending(sosId) }
        }
        scope.launch {
            dao.observeUntoldEnds().collect { ends ->
                for (sos in ends) {
                    tell(squads()?.roomId, Content.SosClear(sos.sosId))
                    withContext(io) { dao.setEndTold(sos.sosId) }
                }
            }
        }
        scope.launch {
            dao.observeUnanswered().collect { alerts ->
                for (alert in alerts) {
                    tell(alert.roomId, Content.SosAck(alert.senderId, alert.sosId))
                    withContext(io) { dao.setAnswered(alert.roomId, alert.senderId, alert.sosId) }
                }
            }
        }
    }

    // This phone's own SOS

    fun start() {
        scope.launch(io) { dao.startOwn(OwnSosEntity(Random.nextLong(), now())) }
    }

    /** "I am safe". */
    fun end() {
        scope.launch(io) {
            database.inTransaction {
                dao.endOwn(now())
                database.messageDao().dropFromOutbox(MessageType.Sos.code)
            }
        }
    }

    private suspend fun keepSending(sosId: Long) {
        queued.value = emptySet()
        var last: LastSent? = null
        while (true) {
            val time = now()
            val point = withContext(io) { lastPosition() }
                ?.takeIf { time - it.time / 1000 <= MAX_POSITION_AGE_SECONDS }
            val age = point?.let { (time - it.time / 1000).coerceAtLeast(0) }
            val pause = if (withContext(io) {
                    dao.countAnswers(sosId)
                } > 0
            ) {
                ANSWERED_SOS_SECONDS
            } else {
                SOS_SECONDS
            }
            val roomId = squads()?.roomId
            val isDue = last == null || last.roomId != roomId || time - last.time !in 0 until pause ||
                (age != null && isMuchBetter(age, last.positionAge))
            if (isDue && queue(sosId, point, age, time)) last = LastSent(roomId, time, age)
            delay(1_000)
        }
    }

    private fun isMuchBetter(age: Long, sentAge: Long?) = sentAge == null || (sentAge > 60 && age <= 15)

    private suspend fun queue(sosId: Long, point: TrackPoint?, age: Long?, time: Long): Boolean {
        val squads = squads() ?: return false
        // Without signal, only the newest one waits.
        withContext(io) { database.messageDao().dropFromOutbox(MessageType.Sos.code) }
        val content = Content.Sos(sosId, point?.toLocation(batteryPercent()), "", age?.toInt() ?: 0)
        val id = squads.queue(content, time) ?: return false
        queued.update { it + id }
        if (id in stored.value) withContext(io) { markSent(squads.roomId) }
        return true
    }

    private fun markSent(roomId: String?) {
        val sosId = dao.own()?.sosId ?: return
        if (roomId != null) dao.setSent(sosId, now(), roomId)
    }

    /** Waits until the message is safely in the outbox. Does nothing if the phone is not in that squad any more. */
    private suspend fun tell(roomId: String?, content: Content) {
        while (roomId != null) {
            val squads = squads() ?: return
            if (squads.roomId != roomId || squads.queue(content, now()) != null) return
            delay(2_000)
        }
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
            is Content.Sos -> sosReceived(roomId, senderId, message.time, content, live)

            is Content.SosClear -> {
                // If only the end arrives, there is nothing to show.
                val alert = dao.alert(roomId, senderId, content.sosId)
                    ?: SosAlertEntity(roomId, senderId, content.sosId, null, message.time, 0, closed = true)
                if (alert.endedAt == null) dao.save(alert.copy(endedAt = message.time))
            }

            is Content.SosAck ->
                if (content.sosSenderId == ownSenderId(roomId) && content.sosId == dao.own()?.sosId) {
                    dao.addAnswer(SosAnswerEntity(content.sosId, senderId, nameOf(roomId, senderId)))
                }

            else -> Unit
        }
    }

    private fun sosReceived(roomId: String, senderId: Long, time: Long, content: Content.Sos, live: Boolean) {
        val known = dao.alert(roomId, senderId, content.sosId)
        if (known?.endedAt != null) return
        // One that arrives live was sent just now, even if the sender's clock is slow.
        val fresh = if (live) SOS_FRESH_SECONDS else SOS_FRESH_SECONDS - (now() - time)
        val alarmUntil = if (fresh > 0) now() + fresh else 0
        val alert = known ?: SosAlertEntity(roomId, senderId, content.sosId, null, time, alarmUntil)
        val isNewer = time >= alert.time
        val position = content.position?.takeIf { isNewer }
        dao.closeEarlier(roomId, senderId, content.sosId, time)
        dao.save(
            alert.copy(
                name = nameOf(roomId, senderId) ?: alert.name,
                time = maxOf(time, alert.time),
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

    private fun nameOf(roomId: String, senderId: Long) =
        database.memberDao().all(roomId).find { it.senderId == senderId }?.name

    /** Stops the alarm and tells the person. */
    fun seen(alert: SosAlert) {
        scope.launch(io) { dao.setSeen(alert.roomId, alert.senderId, alert.sosId) }
    }

    fun close(alert: SosAlert) {
        scope.launch(io) { dao.close(alert.roomId, alert.senderId, alert.sosId) }
    }
}
