package com.trektalk.app.squad

import com.trektalk.app.data.Member
import com.trektalk.app.data.OutboxMessage
import com.trektalk.app.data.Position
import com.trektalk.app.data.SosAlert
import com.trektalk.app.data.TrackPoint
import com.trektalk.app.data.TrekDatabase
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.ReceivedMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

private const val FADE_SECONDS = 2 * 60L
private const val GREY_SECONDS = 10 * 60L

enum class MarkerLook { Fresh, Fading, Grey, Sos }

/** Somebody on the map. [time] is when they were there, in Unix seconds. */
data class Marker(
    val senderId: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val bearing: Float?,
    val batteryPercent: Int?,
    val time: Long,
    val look: MarkerLook,
)

/** Sends this phone's positions while a trek is recorded, and keeps the last known place of everyone else. */
class SquadMap(
    private val database: TrekDatabase,
    private val squads: () -> SquadRepository?,
    scope: CoroutineScope,
    private val batteryPercent: () -> Int?,
) : SquadListener {
    /** Only the newest position matters, so an older one that is still waiting is dropped. */
    private val recorded = Channel<TrackPoint>(Channel.CONFLATED)

    init {
        scope.launch { for (point in recorded) squads()?.sendLive(point.toLocation(batteryPercent())) }
    }

    /** Call for each point of a trek that is being recorded. */
    fun share(point: TrackPoint) {
        recorded.trySend(point)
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
            Position(
                roomId, senderId, message.id.session, message.id.seq, message.time, time,
                location.latitude, location.longitude, location.bearing, location.batteryPercent,
            ),
        )
    }

    override fun sent(message: OutboxMessage) = Unit
    override fun notSent(type: MessageType) = Unit
}

fun TrackPoint.toLocation(batteryPercent: Int?) =
    Content.Location(latitude, longitude, accuracy, speed, bearing, batteryPercent)

/** Someone who sent an SOS stays on the map even after they were removed from the squad. */
fun markers(positions: List<Position>, members: List<Member>, alerts: List<SosAlert>, now: Long): List<Marker> {
    val places = positions.associateBy { it.senderId }
    val names = members.associate { it.senderId to it.name }
    val inDanger = alerts.filter { it.endedAt == null && it.latitude != null && it.longitude != null }
        .associateBy { it.senderId }
    val others = (names.keys - inDanger.keys).mapNotNull { senderId ->
        val place = places[senderId] ?: return@mapNotNull null
        val age = now - place.time
        val look = when {
            age >= GREY_SECONDS -> MarkerLook.Grey
            age >= FADE_SECONDS -> MarkerLook.Fading
            else -> MarkerLook.Fresh
        }
        Marker(
            senderId, names.getValue(senderId), place.latitude, place.longitude, place.bearing, place.batteryPercent,
            place.time, look,
        )
    }
    return others + inDanger.map { (senderId, alert) ->
        val place = places[senderId]?.takeIf { it.time > (alert.positionTime ?: 0) }
        Marker(
            senderId, names[senderId] ?: alert.name.orEmpty(),
            place?.latitude ?: checkNotNull(alert.latitude), place?.longitude ?: checkNotNull(alert.longitude),
            place?.bearing, place?.batteryPercent ?: alert.batteryPercent, place?.time ?: alert.positionTime ?: alert.time,
            MarkerLook.Sos,
        )
    }
}
