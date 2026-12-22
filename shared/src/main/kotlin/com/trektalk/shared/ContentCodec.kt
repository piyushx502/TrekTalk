package com.trektalk.shared

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import kotlin.math.roundToInt

/** Limits are in UTF-8 bytes, chosen so these messages stay under the 200-byte radio limit. */
const val MAX_NAME_BYTES = 48
const val MAX_SOS_REASON_BYTES = 80
const val MAX_TEXT_BYTES = 140

internal class MalformedContentException(message: String) : Exception(message)

private const val DEGREE_SCALE = 1e7
private const val UNKNOWN_SHORT = 0xFFFF
private const val UNKNOWN_BYTE = 0xFF

internal fun encodeContent(content: Content): ByteArray {
    val bytes = ByteArrayOutputStream()
    val out = DataOutputStream(bytes)
    when (content) {
        is Content.Location -> out.writeLocation(content)
        is Content.Presence -> {
            out.writeBattery(content.batteryPercent)
            out.writeByte(content.links.fold(0) { bits, link -> bits or link.bit })
            out.writeText(content.name, MAX_NAME_BYTES)
        }
        is Content.VoiceChunk -> {
            require(content.index in 0..0xFFFF) { "Voice piece index out of range" }
            out.writeLong(content.talkId)
            out.writeShort(content.index)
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
    return bytes.toByteArray()
}

/** Throws [MalformedContentException] for anything that is not exactly one valid content. */
internal fun decodeContent(type: MessageType, bytes: ByteArray): Content {
    val input = ByteBuffer.wrap(bytes)
    val content = try {
        when (type) {
            MessageType.Location -> input.readLocation()
            MessageType.Presence -> {
                val battery = input.readBattery()
                val linkBits = input.get().toInt()
                Content.Presence(
                    name = input.readText(MAX_NAME_BYTES),
                    batteryPercent = battery,
                    links = Link.entries.filter { linkBits and it.bit != 0 }.toSet(),
                )
            }
            MessageType.VoiceChunk ->
                Content.VoiceChunk(input.getLong(), input.readUnsignedShort(), input.readBoolean(), input.readPackets())
            MessageType.VoiceClip -> Content.VoiceClip(input.getLong(), input.readPackets())
            MessageType.Sos -> {
                val sosId = input.getLong()
                val position = if (input.readBoolean()) input.readLocation() else null
                val age = if (position != null) input.getInt() else 0
                if (age < 0) throw MalformedContentException("Position age out of range")
                Content.Sos(sosId, position, input.readText(MAX_SOS_REASON_BYTES), age)
            }
            MessageType.SosAck -> Content.SosAck(input.getLong(), input.getLong())
            MessageType.SosClear -> Content.SosClear(input.getLong())
            MessageType.Text -> Content.Text(input.readText(MAX_TEXT_BYTES))
        }
    } catch (_: java.nio.BufferUnderflowException) {
        throw MalformedContentException("Content is too short")
    }
    if (input.hasRemaining()) throw MalformedContentException("Content is too long")
    return content
}

private fun DataOutputStream.writeLocation(location: Content.Location) {
    require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0) { "Position out of range" }
    writeInt((location.latitude * DEGREE_SCALE).roundToInt())
    writeInt((location.longitude * DEGREE_SCALE).roundToInt())
    writeScaled(location.accuracy, 10)
    writeScaled(location.speed, 100)
    writeScaled(location.bearing, 100)
    writeBattery(location.batteryPercent)
}

private fun ByteBuffer.readLocation(): Content.Location {
    val latitude = getInt() / DEGREE_SCALE
    val longitude = getInt() / DEGREE_SCALE
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
        throw MalformedContentException("Position out of range")
    }
    return Content.Location(
        latitude, longitude, readScaled(10), readScaled(100), readScaled(100), readBattery(),
    )
}

/** Values too large for the field are sent as the largest one that fits; invalid ones as unknown. */
private fun DataOutputStream.writeScaled(value: Float?, scale: Int) {
    val known = value != null && value >= 0 // Also false for NaN
    writeShort(if (known) (value * scale).roundToInt().coerceAtMost(UNKNOWN_SHORT - 1) else UNKNOWN_SHORT)
}

private fun ByteBuffer.readScaled(scale: Int): Float? =
    readUnsignedShort().takeIf { it != UNKNOWN_SHORT }?.let { it.toFloat() / scale }

private fun DataOutputStream.writeBattery(percent: Int?) = writeByte(percent?.coerceIn(0, 100) ?: UNKNOWN_BYTE)

private fun ByteBuffer.readBattery(): Int? = when (val value = get().toInt() and 0xFF) {
    in 0..100 -> value
    UNKNOWN_BYTE -> null
    else -> throw MalformedContentException("Battery out of range")
}

private fun DataOutputStream.writePackets(packets: List<OpusPacket>) = packets.forEach {
    require(it.bytes.size in 1..0xFFFF) { "Audio packet size out of range" }
    writeShort(it.bytes.size)
    write(it.bytes)
}

private fun ByteBuffer.readPackets(): List<OpusPacket> = buildList {
    while (hasRemaining()) {
        val size = readUnsignedShort()
        if (size == 0 || size > remaining()) throw MalformedContentException("Audio packet size out of range")
        add(OpusPacket(ByteArray(size).also { get(it) }))
    }
}

/** Text is always the last field, so it needs no length. */
private fun DataOutputStream.writeText(text: String, maxBytes: Int) {
    val bytes = text.toByteArray()
    require(bytes.size <= maxBytes) { "Text is longer than $maxBytes bytes" }
    write(bytes)
}

private fun ByteBuffer.readText(maxBytes: Int): String {
    if (remaining() > maxBytes) throw MalformedContentException("Text is too long")
    return try {
        Charsets.UTF_8.newDecoder().decode(this).toString()
    } catch (_: CharacterCodingException) {
        throw MalformedContentException("Text is not valid UTF-8")
    }
}

private fun ByteBuffer.readUnsignedShort(): Int = getShort().toInt() and 0xFFFF

private fun ByteBuffer.readBoolean(): Boolean = when (get().toInt()) {
    0 -> false
    1 -> true
    else -> throw MalformedContentException("Not a yes or no value")
}

/** For keeping a recording on the phone. */
fun List<OpusPacket>.toBytes(): ByteArray =
    ByteArrayOutputStream().also { DataOutputStream(it).writePackets(this) }.toByteArray()

/** Empty if the bytes are damaged. */
fun opusPacketsFrom(bytes: ByteArray): List<OpusPacket> = try {
    ByteBuffer.wrap(bytes).readPackets()
} catch (_: MalformedContentException) {
    emptyList()
} catch (_: java.nio.BufferUnderflowException) {
    emptyList()
}
