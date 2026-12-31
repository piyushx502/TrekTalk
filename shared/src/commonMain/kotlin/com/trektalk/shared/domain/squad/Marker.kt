package com.trektalk.shared.domain.squad

import com.trektalk.shared.domain.sos.SosAlert

private const val FADE_SECONDS = 2 * 60L
private const val GREY_SECONDS = 10 * 60L

enum class MarkerLook { Fresh, Fading, Grey, Sos }

/** Somebody on the map. [time] is when they were there, in Unix seconds. */
data class Marker(
    val senderId: Long,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    /** Null if it is not known, or if the place is no longer fresh. */
    val bearing: Float?,
    val batteryPercent: Int?,
    val time: Long,
    val look: MarkerLook,
    val userId: String? = null,
    /** Never during an SOS, because the red sign must be seen first. */
    val picture: Portrait? = null,
)

/** Someone who sent an SOS stays on the map even after they were removed from the squad. */
fun markers(positions: List<Position>, members: List<Member>, alerts: List<SosAlert>, now: Long): List<Marker> {
    val places = positions.associateBy { it.senderId }
    // Somebody who shares several squads with this phone has another number in each, but is only in one place.
    val people = members.groupBy { it.userId }.values.map { same -> same.maxBy { places[it.senderId]?.time ?: 0 } }
    val names = people.associate { it.senderId to it.name }
    val bySender = people.associateBy { it.senderId }
    // It may have arrived in one squad only.
    val pictures = members.mapNotNull { member -> member.picture?.let { member.userId to it } }.toMap()
    val inDanger = alerts.filter {
        it.endedAt == null && it.latitude != null && it.longitude != null
    }
        .associateBy { alert -> people.find { it.userId == alert.userId }?.senderId ?: alert.senderId }
    val others = bySender.values.filter { it.senderId !in inDanger }.mapNotNull { member ->
        places[member.senderId]?.let { usualMarker(member, it, pictures[member.userId], now) }
    }
    return others + inDanger.map { (senderId, alert) ->
        val place = places[senderId]?.takeIf { it.time > (alert.positionTime ?: 0) }
        Marker(
            senderId,
            names[senderId] ?: alert.name.orEmpty(),
            place?.latitude ?: checkNotNull(alert.latitude),
            place?.longitude ?: checkNotNull(alert.longitude),
            place?.bearing,
            place?.batteryPercent ?: alert.batteryPercent,
            place?.time ?: alert.positionTime ?: alert.time,
            MarkerLook.Sos,
            alert.userId ?: bySender[senderId]?.userId,
        )
    }
}

private fun usualMarker(member: Member, place: Position, picture: Portrait?, now: Long): Marker {
    val age = now - place.time
    val look = when {
        age >= GREY_SECONDS -> MarkerLook.Grey
        age >= FADE_SECONDS -> MarkerLook.Fading
        else -> MarkerLook.Fresh
    }
    // Somebody who was not heard from may have turned since then.
    val bearing = place.bearing.takeIf { look == MarkerLook.Fresh }
    return Marker(
        member.senderId, member.name, place.latitude, place.longitude, bearing, place.batteryPercent, place.time,
        look, member.userId, picture,
    )
}
