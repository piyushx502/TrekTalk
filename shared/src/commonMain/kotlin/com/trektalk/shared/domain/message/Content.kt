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
    TrekStart(18),
    TrekNote(19),
    Trail(20),
    ;

    companion object {
        fun of(code: Byte): MessageType? = entries.find { it.code == code }
    }
}

enum class Link(internal val bit: Int) {
    Internet(1),
    Radio(2),
}

/** The numbers are sent, so they must never change. */
enum class TrekStep(val code: Byte) {
    Joined(1),
    NotComing(2),
    Finished(3),

    /** Sent about every half hour, so that everybody knows when there was the last sign. */
    StillHere(4),
}

/** The part of a message that only squad members can read. */
sealed class Content(val type: MessageType) {
    /** Accuracy is in metres, speed in metres per second and bearing in degrees. Null means unknown. */
    data class Location(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float?,
        val speed: Float?,
        val bearing: Float?,
        val batteryPercent: Int?,
    ) : Content(MessageType.Location)

    data class Presence(val name: String, val batteryPercent: Int?, val links: Set<Link>) :
        Content(MessageType.Presence)

    data class VoiceChunk(val talkId: Long, val index: Int, val isLast: Boolean, val opusPackets: List<OpusPacket>) :
        Content(MessageType.VoiceChunk)

    data class VoiceClip(val talkId: Long, val opusPackets: List<OpusPacket>) : Content(MessageType.VoiceClip)

    /**
     * The position is null when the phone does not know where it is. It may be the last known one, so
     * [positionAgeSeconds] says how old it was when the message was made.
     */
    data class Sos(val sosId: Long, val position: Location?, val reason: String, val positionAgeSeconds: Int = 0) :
        Content(MessageType.Sos)

    data class SosAck(val sosSenderId: Long, val sosId: Long) : Content(MessageType.SosAck)

    data class SosClear(val sosId: Long) : Content(MessageType.SosClear)

    data class Text(val text: String) : Content(MessageType.Text)

    /** [name] is the sender's, for phones that never met this person because they left again. */
    data class ChatText(val text: String, val name: String, val replyTo: MessageId? = null) :
        Content(MessageType.ChatText)

    data class ChatVoice(val opusPackets: List<OpusPacket>, val name: String, val replyTo: MessageId? = null) :
        Content(MessageType.ChatVoice)

    /** Null takes the reaction of this person away. */
    data class ChatReaction(val target: MessageId, val reaction: Reaction?) : Content(MessageType.ChatReaction)

    /** The sender has read everything up to [upTo]. [time] is that message's, for phones that do not have it. */
    data class ChatRead(val upTo: MessageId, val time: Long) : Content(MessageType.ChatRead)

    /** Names only a message of the sender, so nobody can delete the message of somebody else with it. */
    data class ChatDelete(val session: Int, val seq: Int) : Content(MessageType.ChatDelete)

    data class ChatTrek(val isStarted: Boolean, val name: String) : Content(MessageType.ChatTrek)

    /**
     * The sender starts a trek for the squad. [asked] are the sender IDs of those who are asked to come. Older versions
     * do not know this one and [TrekNote], so [ChatTrek] is still sent for them.
     */
    data class TrekStart(val asked: Set<Long>, val name: String) : Content(MessageType.TrekStart)

    /**
     * What somebody says about a trek of the squad. It never has a position. [startedAt] and [starterId] say which trek
     * it is, for people who were accepted after it began, and [since] is when the sender began, or 0 if they did not.
     */
    data class TrekNote(
        val step: TrekStep, val starterId: Long, val startedAt: Long, val since: Long, val name: String,
    ) : Content(MessageType.TrekNote)

    /**
     * Says that there is a photo, and travels like a text. The photo itself is stored before it, so that each phone can
     * decide when to load it. [text] may be empty.
     */
    data class ChatPhoto(
        val photo: PhotoNote, val text: String, val name: String, val replyTo: MessageId? = null,
    ) : Content(MessageType.ChatPhoto)

    /** Where the sender was at the time of the message. [accuracy] is in metres, and [text] may be empty. */
    data class ChatPlace(
        val latitude: Double,
        val longitude: Double,
        val accuracy: Float?,
        val text: String,
        val name: String,
        val replyTo: MessageId? = null,
    ) : Content(MessageType.ChatPlace)

    /** The picture of a [ChatPhoto], a JPEG. It is only stored and never sent live. */
    class ChatPhotoData(val jpeg: ByteArray) : Content(MessageType.ChatPhotoData) {
        override fun equals(other: Any?) = other is ChatPhotoData && jpeg.contentEquals(other.jpeg)
        override fun hashCode() = jpeg.contentHashCode()
    }

    /** The way of [senderId] on this trek. Without [points], it asks that person for it. Only sent live. */
    data class Trail(val senderId: Long, val points: List<Location>) : Content(MessageType.Trail)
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
