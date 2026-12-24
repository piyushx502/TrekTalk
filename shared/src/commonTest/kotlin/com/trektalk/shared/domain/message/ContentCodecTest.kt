package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.crypto.MAX_CHAT_VOICE_BYTES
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
        Content.ChatText("Wo seid ihr?\nआशा 🏔️", "Asha आशा", MessageId(-5, Int.MIN_VALUE, 7)),
        Content.ChatText("x", ""),
        Content.ChatVoice(packets, "Ravi", MessageId(1, 2, 3)),
        Content.ChatReaction(MessageId(1, 2, 3), Reaction.Flag),
        Content.ChatReaction(MessageId(1, 2, 3), null),
        Content.ChatRead(MessageId(1, 2, 3), 4_000_000_000),
        Content.ChatDelete(-2, 3),
        Content.ChatTrek(true, "Asha"),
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
    fun `the longest text and one minute of voice fit into what the server takes`() {
        val name = "x".repeat(MAX_NAME_BYTES)
        val text = Content.ChatText("आ".repeat(MAX_CHAT_TEXT), name, MessageId(1, 2, 3))
        val textBytes = encodeContent(text).size + MessageLayout.OVERHEAD_BYTES
        assertTrue((textBytes + 2) / 3 * 4 <= 6_000, "it must count as written")
        val voice = Content.ChatVoice(List(MAX_VOICE_MESSAGE_PACKETS) { OpusPacket(ByteArray(47)) }, name)
        assertTrue(encodeContent(voice).size + MessageLayout.OVERHEAD_BYTES <= MAX_CHAT_VOICE_BYTES)
        assertEquals(200_000, (MAX_CHAT_VOICE_BYTES + 2) / 3 * 4)
    }

    @Test
    fun `chat messages outside the limits are neither made nor accepted`() {
        val long = "x".repeat(MAX_CHAT_TEXT + 1)
        for (text in listOf("", " \n ", long)) {
            assertFailsWith<IllegalArgumentException> { encodeContent(Content.ChatText(text, "")) }
            assertFailsWith<MalformedContentException> {
                decodeContent(MessageType.ChatText, byteArrayOf(0, 0) + text.encodeToByteArray())
            }
        }
        val packet = byteArrayOf(0, 1, 9)
        val tooMany = ByteArray(packet.size * (MAX_VOICE_MESSAGE_PACKETS + 1)) { packet[it % packet.size] }
        for (sound in listOf(ByteArray(0), tooMany)) {
            assertFailsWith<MalformedContentException> {
                decodeContent(MessageType.ChatVoice, byteArrayOf(0, 0) + sound)
            }
        }
        assertFailsWith<MalformedContentException> { decodeContent(MessageType.ChatReaction, ByteArray(16) + 7) }
        assertFailsWith<MalformedContentException> { decodeContent(MessageType.ChatDelete, ByteArray(9)) }
        assertFailsWith<MalformedContentException> { decodeContent(MessageType.ChatTrek, byteArrayOf(1, 49)) }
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
