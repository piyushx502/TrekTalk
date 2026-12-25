package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.chat.Reaction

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
    ChatText(9),
    ChatVoice(10),
    ChatReaction(11),
    ChatRead(12),
    ChatDelete(13),
    ChatTrek(14),
    ChatPhoto(15),
    ChatPlace(16),
    ChatPhotoData(17),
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

    data class VoiceChunk(val talkId: Long, val index: Int, val isLast: Boolean, val opusPackets: List<OpusPacket>) :
        Content {
        override val type get() = MessageType.VoiceChunk
    }

    data class VoiceClip(val talkId: Long, val opusPackets: List<OpusPacket>) : Content {
        override val type get() = MessageType.VoiceClip
    }

    /**
     * The position is null when the phone does not know where it is. It may be the last known one, so
     * [positionAgeSeconds] says how old it was when the message was made.
     */
    data class Sos(val sosId: Long, val position: Location?, val reason: String, val positionAgeSeconds: Int = 0) :
        Content {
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

    /** [name] is the sender's, for phones that never met this person because they left again. */
    data class ChatText(val text: String, val name: String, val replyTo: MessageId? = null) : Content {
        override val type get() = MessageType.ChatText
    }

    data class ChatVoice(val opusPackets: List<OpusPacket>, val name: String, val replyTo: MessageId? = null) :
        Content {
        override val type get() = MessageType.ChatVoice
    }

    /** Null takes the reaction of this person away. */
    data class ChatReaction(val target: MessageId, val reaction: Reaction?) : Content {
        override val type get() = MessageType.ChatReaction
    }

    /** The sender has read everything up to [upTo]. [time] is that message's, for phones that do not have it. */
    data class ChatRead(val upTo: MessageId, val time: Long) : Content {
        override val type get() = MessageType.ChatRead
    }

    /** Names only a message of the sender, so nobody can delete the message of somebody else with it. */
    data class ChatDelete(val session: Int, val seq: Int) : Content {
        override val type get() = MessageType.ChatDelete
    }

    data class ChatTrek(val isStarted: Boolean, val name: String) : Content {
        override val type get() = MessageType.ChatTrek
    }

    /**
     * Says that there is a photo, and travels like a text. The photo itself is stored before it, so that each phone can
     * decide when to load it. [text] may be empty.
     */
    data class ChatPhoto(
        val photo: PhotoNote, val text: String, val name: String, val replyTo: MessageId? = null,
    ) : Content {
        override val type get() = MessageType.ChatPhoto
    }

    /** Where the sender was at the time of the message. [accuracy] is in metres, and [text] may be empty. */
    data class ChatPlace(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float?,
        val text: String,
        val name: String,
        val replyTo: MessageId? = null,
    ) : Content {
        override val type get() = MessageType.ChatPlace
    }

    /** The picture of a [ChatPhoto], a JPEG. It is only stored and never sent live. */
    class ChatPhotoData(val jpeg: ByteArray) : Content {
        override val type get() = MessageType.ChatPhotoData
        override fun equals(other: Any?) = other is ChatPhotoData && jpeg.contentEquals(other.jpeg)
        override fun hashCode() = jpeg.contentHashCode()
    }
}

/** Where the server keeps a photo, and what a phone must know to show its place before it is loaded. */
data class PhotoNote(
    /** The ID, a UUID, under which the message with the [Content.ChatPhotoData] is stored. */
    val storedId: String,
    val width: Int,
    val height: Int,
    /** The size of the picture, for "Load photo, 68 KB". */
    val bytes: Int,
)

/** One Opus audio packet, compared by its bytes. */
class OpusPacket(val bytes: ByteArray) {
    override fun equals(other: Any?) = other is OpusPacket && bytes.contentEquals(other.bytes)
    override fun hashCode() = bytes.contentHashCode()
}
