package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.crypto.MAX_MESSAGE_BYTES
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ContentCodecTest {
    private val location = Content.Location(-28.6139391, 77.2090212, 4.5f, 1.25f, 359.5f, 87)
    private val packets = listOf(
        OpusPacket(
            ByteArray(40) {
                it.toByte()
            },
        ),
        OpusPacket(byteArrayOf(-1)),
    )
    private val examples = listOf(
        location,
        Content.Location(90.0, -180.0, null, null, null, null),
        Content.Presence("Asha आशा", 5, setOf(Link.Internet, Link.Radio)),
        Content.VoiceChunk(Long.MIN_VALUE, 65_535, true, packets),
        Content.VoiceChunk(1, 0, false, emptyList()),
        Content.VoiceClip(7, packets),
        Content.Sos(8, location, "Twisted ankle"),
        Content.Sos(8, location, "", 86_400),
        Content.Sos(8, null, ""),
        Content.SosAck(9, 10),
        Content.SosClear(11),
        Content.Text("Camp at the river"),
    )

    @Test
    fun `every type survives encoding`() {
        assertEquals(MessageType.entries.toSet(), examples.map { it.type }.toSet())
        for (content in examples) assertEquals(content, decodeContent(content.type, encodeContent(content)))
    }

    @Test
    fun `the largest radio messages stay under 200 bytes`() {
        val largest = listOf(
            location,
            Content.Presence("x".repeat(MAX_NAME_BYTES), 100, Link.entries.toSet()),
            Content.Sos(1, location, "x".repeat(MAX_SOS_REASON_BYTES)),
            Content.SosAck(1, 1),
            Content.Text("x".repeat(MAX_TEXT_BYTES)),
        )
        for (content in largest) {
            val size = MessageLayout.OVERHEAD_BYTES + encodeContent(content).size
            assertTrue(size < 200, "${content.type} has $size bytes")
        }
    }

    @Test
    fun `a full 15-second talk fits`() {
        val talk = Content.VoiceClip(1, List(750) { OpusPacket(ByteArray(40)) })
        assertTrue(encodeContent(talk).size + MessageLayout.OVERHEAD_BYTES < MAX_MESSAGE_BYTES)
    }

    @Test
    fun `unusable sensor values are sent as unknown or capped`() {
        val odd = location.copy(accuracy = 1e9f, speed = Float.NaN, bearing = -1f, batteryPercent = 140)
        val decoded = decodeContent(MessageType.Location, encodeContent(odd)) as Content.Location
        assertEquals(6553.4f, decoded.accuracy!!, 0.01f)
        assertEquals(listOf(null, null, 100), listOf(decoded.speed, decoded.bearing, decoded.batteryPercent))
    }

    @Test
    fun `text that is too long is not cut silently`() {
        assertFailsWith<IllegalArgumentException> { encodeContent(Content.Text("x".repeat(141))) }
    }

    @Test
    fun `random junk only ever gives a malformed error`() {
        val random = Random(1)
        repeat(200_000) {
            val type = MessageType.entries.random(random)
            try {
                decodeContent(type, random.nextBytes(random.nextInt(60)))
            } catch (_: MalformedContentException) {
                // Expected. Any other exception fails the test.
            }
        }
    }
}
