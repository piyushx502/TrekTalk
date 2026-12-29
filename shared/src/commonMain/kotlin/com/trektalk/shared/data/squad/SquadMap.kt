package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import com.trektalk.shared.domain.trek.TrackPoint
import com.trektalk.shared.storage.OutboxMessage
import com.trektalk.shared.storage.PositionEntity
import com.trektalk.shared.storage.TrekDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** Sends this phone's positions while a trek is recorded, and keeps the last known place of everyone else. */
class SquadMap(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    scope: CoroutineScope,
    private val batteryPercent: () -> Int?,
    /** The squads that an SOS of this phone goes to. */
    private val sosRooms: () -> List<String> = { emptyList() },
) : SquadListener {
    /** Only the newest position matters, so an older one that is still waiting is dropped. */
    private val recorded = Channel<TrackPoint>(Channel.CONFLATED)
    private val duringSos = Channel<TrackPoint>(Channel.CONFLATED)

    init {
        scope.launch {
            for (point in recorded) {
                val squads = squads() ?: continue
                // Without a chosen squad, a single one that has the SOS still sees every step.
                val roomId = squads.trekRoomId ?: sosRooms().singleOrNull() ?: continue
                squads.sendLive(roomId, point.toLocation(batteryPercent()))
            }
        }
        scope.launch {
            for (point in duringSos) {
                // Without a trek, no choice of a squad counts: only the SOS says who may see this.
                val roomId = sosRooms().singleOrNull() ?: continue
                squads()?.sendLive(roomId, point.toLocation(batteryPercent()))
            }
        }
    }

    /** Call for each point of a trek that is being recorded. */
    fun share(point: TrackPoint) {
        recorded.trySend(point)
    }

    /** Call for each point that is measured for an SOS without a trek. */
    fun shareDuringSos(point: TrackPoint) {
        duringSos.trySend(point)
    }

    override fun received(roomId: String, message: ReceivedMessage, live: Boolean) {
        val dao = database.positionDao()
        val senderId = message.id.senderId
        val content = message.content
        val location = content as? Content.Location ?: (content as? Content.Sos)?.position ?: return
        val time = message.time - ((content as? Content.Sos)?.positionAgeSeconds ?: 0)
        val known = dao.find(roomId, senderId)
        if (known != null) {
            if (!message.moment.isNewerThan(known.moment)) return
            if (content is Content.Sos && time < known.time) return // An SOS may carry an old place.
        }
        dao.save(
            PositionEntity(
                roomId, senderId, message.id.session, message.id.seq, message.time, time,
                location.latitude, location.longitude, location.bearing, location.batteryPercent,
            ),
        )
    }

    override fun sent(message: OutboxMessage) = Unit
    override fun notSent(type: MessageType) = Unit
}

internal fun TrackPoint.toLocation(batteryPercent: Int?) =
    Content.Location(latitude, longitude, accuracy, speed, bearing, batteryPercent)
