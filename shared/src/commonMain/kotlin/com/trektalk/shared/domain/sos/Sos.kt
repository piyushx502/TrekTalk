package com.trektalk.shared.domain.sos

/** This phone's own SOS. It is active while [endedAt] is null. Times are in Unix seconds. */
data class OwnSos(
    val sosId: Long,
    val startedAt: Long,
    /** When it was last stored on the server, and for which squad. Null means never. */
    val sentAt: Long? = null,
    val sentRoomId: String? = null,
    val endedAt: Long? = null,
)

/** Someone who has seen this phone's SOS. The name is null if this phone does not know them. */
data class SosAnswer(val sosId: Long, val senderId: Long, val name: String?)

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
) {
    fun isSame(other: SosAlert?): Boolean =
        senderId == other?.senderId && sosId == other.sosId && roomId == other.roomId
}
