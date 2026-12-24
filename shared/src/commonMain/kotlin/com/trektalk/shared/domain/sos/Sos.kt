package com.trektalk.shared.domain.sos

/** Who gets an SOS that is started now. */
enum class SosAudience {
    /** The phone is in no squad. */
    Nobody,

    /** Only the squad of the trek that is being recorded. */
    TrekSquad,

    /** No trek is being recorded, so nobody was chosen. */
    AllSquads,

    /** A trek with "Only me". The user sends a text, and no squad is told. */
    EmergencyContact,
}

/** This phone's own SOS. It is active while [endedAt] is null. Times are in Unix seconds. */
data class OwnSos(
    val sosId: Long,
    val startedAt: Long,
    val endedAt: Long? = null,
    /** It was started on a trek with "Only me". */
    val onlyContact: Boolean = false,
    /** Who gets it. This does not change while it is active, except that a squad the user leaves is dropped. */
    val squads: List<SosSquad> = emptyList(),
) {
    /** When it was last stored on the server for any squad, or null. */
    val sentAt: Long? get() = squads.mapNotNull { it.sentAt }.maxOrNull()
}

/** How far this phone's SOS got in one squad. */
data class SosSquad(
    val roomId: String,
    /** When it was last stored on the server for this squad. Null means never. */
    val sentAt: Long? = null,
    /** The names of the others in this squad, to tell squads apart. */
    val people: List<String> = emptyList(),
    val answers: List<SosAnswer> = emptyList(),
    /** The name of the squad. Empty if it has none. */
    val name: String = "",
)

/** Someone who has seen this phone's SOS. The name is null if this phone does not know them. */
data class SosAnswer(val sosId: Long, val senderId: Long, val name: String?, val userId: String? = null)

/** Somebody else's SOS. Times are in Unix seconds. */
data class SosAlert(
    val roomId: String,
    val senderId: Long,
    val sosId: Long,
    val name: String?,
    /** When the newest message about it was made. */
    val time: Long,
    /** Until then it counts as new and sounds the alarm, unless somebody has seen it on this phone. */
    val alarmUntil: Long,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val positionTime: Long? = null,
    val batteryPercent: Int? = null,
    val seen: Boolean = false,
    val endedAt: Long? = null,
    /** The same person in every squad. Null if this phone does not know them. */
    val userId: String? = null,
) {
    /** The same for every copy, also when somebody shares two squads with this phone. */
    val key: String get() = "${userId ?: "$roomId $senderId"} $sosId"

    /** Nobody has seen it on this phone, and it is new. */
    fun isRinging(now: Long): Boolean = !seen && endedAt == null && alarmUntil > now

    /** The person may become known only after the first copy. */
    fun isSame(other: SosAlert?): Boolean = other != null && (
        key == other.key || (roomId == other.roomId && senderId == other.senderId && sosId == other.sosId)
        )
}

/**
 * One alert for each SOS. Somebody who shares several squads with this phone sends a copy to each. It is over only when
 * every copy is over: the others in one squad must not be able to end what was sent to another.
 */
fun List<SosAlert>.oneForEach(): List<SosAlert> = groupBy { it.key }.values.map { copies ->
    val newest = copies.maxBy { it.time }
    val placed = copies.filter { it.positionTime != null }.maxByOrNull { it.positionTime ?: 0 }
    newest.copy(
        name = newest.name ?: copies.firstNotNullOfOrNull { it.name },
        alarmUntil = copies.maxOf { it.alarmUntil },
        latitude = placed?.latitude,
        longitude = placed?.longitude,
        positionTime = placed?.positionTime,
        batteryPercent = newest.batteryPercent ?: placed?.batteryPercent,
        seen = copies.any { it.seen },
        endedAt = if (copies.all { it.endedAt != null }) copies.maxOf { it.endedAt ?: 0 } else null,
    )
}
