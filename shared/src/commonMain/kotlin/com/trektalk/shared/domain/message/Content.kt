package com.trektalk.shared.domain.message

/** The numbers are part of the message format and must never change. */
enum class MessageType(val code: Byte) {
    Location(1),
    Presence(2),
    VoiceChunk(3),
    VoiceClip(4),
    Sos(5),
    SosAck(6),
    SosClear(7),
    Text(8),
    ;

    companion object {
        fun of(code: Byte): MessageType? = entries.find { it.code == code }
    }
}

enum class Link(internal val bit: Int) {
    Internet(1),
    Radio(2),
}

/** The part of a message that only squad members can read. */
sealed interface Content {
    val type: MessageType

    /** Accuracy is in metres, speed in metres per second and bearing in degrees. Null means unknown. */
    data class Location(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float?,
        val speed: Float?,
        val bearing: Float?,
        val batteryPercent: Int?,
    ) : Content {
        override val type get() = MessageType.Location
    }

    data class Presence(val name: String, val batteryPercent: Int?, val links: Set<Link>) : Content {
        override val type get() = MessageType.Presence
    }

    data class VoiceChunk(
        val talkId: Long,
        val index: Int,
        val isLast: Boolean,
        val opusPackets: List<OpusPacket>,
    ) : Content {
        override val type get() = MessageType.VoiceChunk
    }

    data class VoiceClip(val talkId: Long, val opusPackets: List<OpusPacket>) : Content {
        override val type get() = MessageType.VoiceClip
    }

    /**
     * The position is null when the phone does not know where it is. It may be the last known one, so
     * [positionAgeSeconds] says how old it was when the message was made.
     */
    data class Sos(
        val sosId: Long, val position: Location?, val reason: String, val positionAgeSeconds: Int = 0,
    ) : Content {
        override val type get() = MessageType.Sos
    }

    data class SosAck(val sosSenderId: Long, val sosId: Long) : Content {
        override val type get() = MessageType.SosAck
    }

    data class SosClear(val sosId: Long) : Content {
        override val type get() = MessageType.SosClear
    }

    data class Text(val text: String) : Content {
        override val type get() = MessageType.Text
    }
}

/** One Opus audio packet, compared by its bytes. */
class OpusPacket(val bytes: ByteArray) {
    override fun equals(other: Any?) = other is OpusPacket && bytes.contentEquals(other.bytes)
    override fun hashCode() = bytes.contentHashCode()
}
