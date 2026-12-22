package com.trektalk.shared.domain.message

import kotlin.math.roundToInt
import kotlinx.io.Buffer
import kotlinx.io.EOFException
import kotlinx.io.readByteArray
import kotlinx.io.readUShort

/** Limits are in UTF-8 bytes, chosen so these messages stay under the 200-byte radio limit. */
const val MAX_NAME_BYTES = 48
const val MAX_SOS_REASON_BYTES = 80
const val MAX_TEXT_BYTES = 140

internal class MalformedContentException(message: String) : Exception(message)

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
        }
    } catch (_: EOFException) {
        throw MalformedContentException("Content is too short")
    }
    if (!input.exhausted()) throw MalformedContentException("Content is too long")
    return content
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
