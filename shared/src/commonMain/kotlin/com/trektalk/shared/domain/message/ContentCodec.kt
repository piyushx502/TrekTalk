package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.chat.*
import com.trektalk.shared.domain.crypto.MAX_CHAT_VOICE_BYTES
import kotlin.math.roundToInt
import kotlin.uuid.Uuid
import kotlinx.io.*

/** Limits are in UTF-8 bytes, chosen so these messages stay under the 200-byte radio limit. */
const val MAX_NAME_BYTES = 48
const val MAX_SOS_REASON_BYTES = 80
const val MAX_TEXT_BYTES = 140

/** One minute. */
const val MAX_VOICE_MESSAGE_PACKETS = 3_000

private const val MESSAGE_ID_BYTES = 16

/** What the packets of a voice message may use, each with the two bytes for its size. */
const val MAX_VOICE_MESSAGE_BYTES =
    MAX_CHAT_VOICE_BYTES - MessageLayout.OVERHEAD_BYTES - 1 - MESSAGE_ID_BYTES - 1 - MAX_NAME_BYTES

internal class MalformedContentException(message: String) : Exception(message)

/** More than a squad can have. */
private const val MAX_ASKED = 255

private const val DEGREE_SCALE = 1e7
private const val UNKNOWN_SHORT = 0xFFFF
private const val UNKNOWN_BYTE = 0xFF

internal fun encodeContent(content: Content): ByteArray {
    val out = Buffer()
    when (content) {
        is Content.Location -> out.writeLocation(content)

        is Content.Presence -> {
            out.writeBattery(content.batteryPercent)
            out.writeByte(content.links.fold(0) { bits, link -> bits or link.bit }.toByte())
            out.writeText(content.name, MAX_NAME_BYTES)
        }

        is Content.VoiceChunk -> {
            require(content.index in 0..0xFFFF) { "Voice piece index out of range" }
            out.writeLong(content.talkId)
            out.writeShort(content.index.toShort())
            out.writeBoolean(content.isLast)
            out.writePackets(content.opusPackets)
        }

        is Content.VoiceClip -> {
            out.writeLong(content.talkId)
            out.writePackets(content.opusPackets)
        }

        is Content.Sos -> {
            out.writeLong(content.sosId)
            out.writeBoolean(content.position != null)
            content.position?.let {
                out.writeLocation(it)
                out.writeInt(content.positionAgeSeconds.coerceAtLeast(0))
            }
            out.writeText(content.reason, MAX_SOS_REASON_BYTES)
        }

        is Content.SosAck -> {
            out.writeLong(content.sosSenderId)
            out.writeLong(content.sosId)
        }

        is Content.SosClear -> out.writeLong(content.sosId)

        is Content.Text -> out.writeText(content.text, MAX_TEXT_BYTES)

        is Content.ChatText -> {
            require(isChatText(content.text)) { "Not a text for the chat" }
            out.writeReply(content.replyTo)
            out.writeName(content.name)
            out.writeText(content.text, MAX_CHAT_TEXT * 3)
        }

        is Content.ChatVoice -> {
            require(content.opusPackets.size in 1..MAX_VOICE_MESSAGE_PACKETS) { "Voice message length out of range" }
            out.writeReply(content.replyTo)
            out.writeName(content.name)
            out.writePackets(content.opusPackets)
        }

        is Content.ChatReaction -> {
            out.writeId(content.target)
            out.writeByte(content.reaction?.code ?: 0)
        }

        is Content.ChatRead -> {
            out.writeId(content.upTo)
            out.writeInt(content.time.toInt())
        }

        is Content.ChatDelete -> {
            out.writeInt(content.session)
            out.writeInt(content.seq)
        }

        is Content.ChatTrek -> {
            out.writeBoolean(content.isStarted)
            out.writeName(content.name)
        }

        is Content.TrekStart -> out.writeStart(content)

        is Content.TrekNote -> out.writeNote(content)

        is Content.ChatPhoto -> {
            require(isCaption(content.text)) { "The words are too long" }
            require(isPhoto(content.photo)) { "Not a photo for the chat" }
            out.writeReply(content.replyTo)
            out.writeName(content.name)
            out.write(Uuid.parse(content.photo.storedId).toByteArray())
            listOf(content.photo.width, content.photo.height, content.photo.bytes).forEach(out::writeInt)
            out.writeText(content.text, MAX_CHAT_TEXT * 3)
        }

        is Content.ChatPlace -> {
            require(isCaption(content.text)) { "The words are too long" }
            out.writeReply(content.replyTo)
            out.writeName(content.name)
            // Speed, direction and battery are nobody's business here, and stay unknown.
            out.writeLocation(Content.Location(content.latitude, content.longitude, content.accuracy, null, null, null))
            out.writeText(content.text, MAX_CHAT_TEXT * 3)
        }

        is Content.ChatPhotoData -> {
            require(content.jpeg.size in 1..MAX_PHOTO_BYTES) { "The photo is too large" }
            out.write(content.jpeg)
        }

        is Content.Trail -> out.writeTrail(content)
    }
    return out.readByteArray()
}

/** Throws [MalformedContentException] for anything that is not exactly one valid content. */
internal fun decodeContent(type: MessageType, bytes: ByteArray): Content {
    val input = bytes.toBuffer()
    val content = try {
        when (type) {
            MessageType.Location -> input.readLocation()

            MessageType.Presence -> {
                val battery = input.readBattery()
                val linkBits = input.readByte().toInt()
                Content.Presence(
                    name = input.readText(MAX_NAME_BYTES),
                    batteryPercent = battery,
                    links = Link.entries.filter { linkBits and it.bit != 0 }.toSet(),
                )
            }

            MessageType.VoiceChunk ->
                Content.VoiceChunk(
                    input.readLong(),
                    input.readUShort().toInt(),
                    input.readBoolean(),
                    input.readPackets(),
                )

            MessageType.VoiceClip -> Content.VoiceClip(input.readLong(), input.readPackets())

            MessageType.Sos -> {
                val sosId = input.readLong()
                val position = if (input.readBoolean()) input.readLocation() else null
                val age = if (position != null) input.readInt() else 0
                if (age < 0) throw MalformedContentException("Position age out of range")
                Content.Sos(sosId, position, input.readText(MAX_SOS_REASON_BYTES), age)
            }

            MessageType.SosAck -> Content.SosAck(input.readLong(), input.readLong())

            MessageType.SosClear -> Content.SosClear(input.readLong())

            MessageType.Text -> Content.Text(input.readText(MAX_TEXT_BYTES))

            MessageType.ChatText, MessageType.ChatVoice, MessageType.ChatReaction, MessageType.ChatRead,
            MessageType.ChatDelete, MessageType.ChatTrek, MessageType.ChatPhoto, MessageType.ChatPlace,
            MessageType.ChatPhotoData, MessageType.TrekStart, MessageType.TrekNote,
            -> input.readChat(type)

            MessageType.Trail ->
                Content.Trail(input.readLong(), buildList { while (!input.exhausted()) add(input.readLocation()) })
        }
    } catch (_: EOFException) {
        throw MalformedContentException("Content is too short")
    }
    if (!input.exhausted()) throw MalformedContentException("Content is too long")
    return content
}

private fun Buffer.readChat(type: MessageType): Content = when (type) {
    MessageType.ChatText -> {
        val replyTo = readReply()
        val name = readName()
        val text = readText(MAX_CHAT_TEXT * 3)
        if (!isChatText(text)) throw MalformedContentException("Not a text for the chat")
        Content.ChatText(text, name, replyTo)
    }

    MessageType.ChatVoice -> {
        val replyTo = readReply()
        val name = readName()
        val packets = readPackets()
        if (packets.size !in 1..MAX_VOICE_MESSAGE_PACKETS) {
            throw MalformedContentException("Voice message length out of range")
        }
        Content.ChatVoice(packets, name, replyTo)
    }

    MessageType.ChatReaction -> {
        val target = readId()
        val code = readByte()
        val reaction = Reaction.entries.find { it.code == code }
        if (reaction == null && code != 0.toByte()) throw MalformedContentException("Unknown reaction")
        Content.ChatReaction(target, reaction)
    }

    MessageType.ChatRead -> Content.ChatRead(readId(), readTime())

    MessageType.ChatDelete -> Content.ChatDelete(readInt(), readInt())

    MessageType.ChatTrek -> Content.ChatTrek(readBoolean(), readName())

    MessageType.TrekStart -> {
        val name = readName()
        Content.TrekStart(List(readByte().toInt() and 0xFF) { readLong() }.toSet(), name)
    }

    MessageType.TrekNote -> {
        val code = readByte()
        val step = TrekStep.entries.find { it.code == code } ?: throw MalformedContentException("Unknown step")
        Content.TrekNote(step, readLong(), readTime(), readTime(), readName())
    }

    MessageType.ChatPhoto -> {
        val replyTo = readReply()
        val name = readName()
        val storedId = Uuid.fromByteArray(readByteArray(Uuid.SIZE_BYTES)).toString()
        val photo = PhotoNote(storedId, readInt(), readInt(), readInt())
        if (!isPhoto(photo)) throw MalformedContentException("Not a photo for the chat")
        Content.ChatPhoto(photo, readCaption(), name, replyTo)
    }

    MessageType.ChatPlace -> {
        val replyTo = readReply()
        val name = readName()
        val place = readLocation()
        Content.ChatPlace(place.latitude, place.longitude, place.accuracy, readCaption(), name, replyTo)
    }

    MessageType.ChatPhotoData -> {
        if (size !in 1..MAX_PHOTO_BYTES) throw MalformedContentException("Photo size out of range")
        Content.ChatPhotoData(readByteArray())
    }

    else -> throw MalformedContentException("Not for the chat")
}

/** Any other text would look empty, or was not made by this app. */
private fun isChatText(text: String) = text.length <= MAX_CHAT_TEXT && text.isNotBlank()

/** The words with a photo or a place. There may be none. */
private fun isCaption(text: String) = text.isEmpty() || isChatText(text)

private fun Buffer.readCaption(): String =
    readText(MAX_CHAT_TEXT * 3).also { if (!isCaption(it)) throw MalformedContentException("Not words for the chat") }

private fun isPhoto(photo: PhotoNote) =
    photo.width in 1..MAX_PHOTO_SIDE && photo.height in 1..MAX_PHOTO_SIDE && photo.bytes in 1..MAX_PHOTO_BYTES

private fun Buffer.writeId(id: MessageId) {
    writeLong(id.senderId)
    writeInt(id.session)
    writeInt(id.seq)
}

private fun Buffer.readTime(): Long = readInt().toLong() and 0xFFFF_FFFFL

private fun Buffer.readId() = MessageId(readLong(), readInt(), readInt())

private fun Buffer.writeStart(start: Content.TrekStart) {
    require(start.asked.size <= MAX_ASKED) { "Too many people" }
    writeName(start.name)
    writeByte(start.asked.size.toByte())
    start.asked.forEach(::writeLong)
}

private fun Buffer.writeNote(note: Content.TrekNote) {
    writeByte(note.step.code)
    writeLong(note.starterId)
    writeInt(note.startedAt.toInt())
    writeInt(note.since.toInt())
    writeName(note.name)
}

private fun Buffer.writeTrail(trail: Content.Trail) {
    writeLong(trail.senderId)
    trail.points.forEach(::writeLocation)
}

private fun Buffer.writeReply(replyTo: MessageId?) {
    writeBoolean(replyTo != null)
    replyTo?.let { writeId(it) }
}

private fun Buffer.readReply(): MessageId? = if (readBoolean()) readId() else null

/** Unlike [writeText], this can have something after it. */
private fun Buffer.writeName(name: String) {
    val bytes = name.encodeToByteArray()
    require(bytes.size <= MAX_NAME_BYTES) { "The name is too long" }
    writeByte(bytes.size.toByte())
    write(bytes)
}

private fun Buffer.readName(): String {
    val size = readByte().toInt()
    if (size !in 0..MAX_NAME_BYTES) throw MalformedContentException("The name is too long")
    return Buffer().also { it.write(readByteArray(size)) }.readText(MAX_NAME_BYTES)
}

private fun Buffer.writeLocation(location: Content.Location) {
    require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) {
        "Position out of range"
    }
    writeInt((location.latitude * DEGREE_SCALE).roundToInt())
    writeInt((location.longitude * DEGREE_SCALE).roundToInt())
    writeScaled(location.accuracy, 10)
    writeScaled(location.speed, 100)
    writeScaled(location.bearing, 100)
    writeBattery(location.batteryPercent)
}

private fun Buffer.readLocation(): Content.Location {
    val latitude = readInt() / DEGREE_SCALE
    val longitude = readInt() / DEGREE_SCALE
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
        throw MalformedContentException("Position out of range")
    }
    return Content.Location(
        latitude,
        longitude,
        readScaled(10),
        readScaled(100),
        readScaled(100),
        readBattery(),
    )
}

/** Values too large for the field are sent as the largest one that fits; invalid ones as unknown. */
private fun Buffer.writeScaled(value: Float?, scale: Int) {
    val known = value != null && value >= 0 // Also false for NaN
    val number = if (known) (value * scale).roundToInt().coerceAtMost(UNKNOWN_SHORT - 1) else UNKNOWN_SHORT
    writeShort(number.toShort())
}

private fun Buffer.readScaled(scale: Int): Float? =
    readUShort().toInt().takeIf { it != UNKNOWN_SHORT }?.let { it.toFloat() / scale }

private fun Buffer.writeBattery(percent: Int?) = writeByte((percent?.coerceIn(0, 100) ?: UNKNOWN_BYTE).toByte())

private fun Buffer.readBattery(): Int? = when (val value = readByte().toInt() and 0xFF) {
    in 0..100 -> value
    UNKNOWN_BYTE -> null
    else -> throw MalformedContentException("Battery out of range")
}

private fun Buffer.writePackets(packets: List<OpusPacket>) = packets.forEach {
    require(it.bytes.size in 1..0xFFFF) { "Audio packet size out of range" }
    writeShort(it.bytes.size.toShort())
    write(it.bytes)
}

private fun Buffer.readPackets(): List<OpusPacket> = buildList {
    while (!exhausted()) {
        val size = readUShort().toInt()
        if (size == 0 || size > this@readPackets.size) throw MalformedContentException("Audio packet size out of range")
        add(OpusPacket(readByteArray(size)))
    }
}

/** Text is always the last field, so it needs no length. */
private fun Buffer.writeText(text: String, maxBytes: Int) {
    val bytes = text.encodeToByteArray()
    require(bytes.size <= maxBytes) { "Text is longer than $maxBytes bytes" }
    write(bytes)
}

private fun Buffer.readText(maxBytes: Int): String {
    if (size > maxBytes) throw MalformedContentException("Text is too long")
    return try {
        readByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (_: CharacterCodingException) {
        throw MalformedContentException("Text is not valid UTF-8")
    }
}

private fun ByteArray.toBuffer() = Buffer().also { it.write(this) }

private fun Buffer.writeBoolean(value: Boolean) = writeByte(if (value) 1 else 0)

private fun Buffer.readBoolean(): Boolean = when (readByte().toInt()) {
    0 -> false
    1 -> true
    else -> throw MalformedContentException("Not a yes or no value")
}

/** For keeping a recording on the phone. */
fun List<OpusPacket>.toBytes(): ByteArray = Buffer().also { it.writePackets(this) }.readByteArray()

/** Empty if the bytes are damaged. */
fun opusPacketsFrom(bytes: ByteArray): List<OpusPacket> = try {
    bytes.toBuffer().readPackets()
} catch (_: MalformedContentException) {
    emptyList()
} catch (_: EOFException) {
    emptyList()
}
