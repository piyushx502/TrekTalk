package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.shared.domain.chat.MAX_PHOTO_BYTES
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.crypto.MAX_CHAT_VOICE_BYTES
import com.trektalk.shared.domain.crypto.MAX_MESSAGE_BYTES
import com.trektalk.shared.domain.crypto.MAX_PHOTO_MESSAGE_BYTES
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val STORED_ID = "01234567-89ab-4def-8123-456789abcdef"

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
        Content.TrekStart(emptySet(), ""),
        Content.TrekStart((1L..200L).toSet(), "Asha आशा"),
        Content.TrekNote(TrekStep.StillHere, -7, 4_000_000_000, 3_999_999_999, "Ravi"),
        Content.TrekNote(TrekStep.NotComing, 0, 0, 0, ""),
        Content.ChatPhoto(PhotoNote(STORED_ID, 1_280, 1, 90_000), "Camp 🏔️\nआशा", "Asha आशा", MessageId(-5, 6, 7)),
        Content.ChatPhoto(PhotoNote(STORED_ID, 1, 1_280, 1), "", ""),
        Content.ChatPlace(-28.6139391, 77.2090212, 4.5f, "Left path", "Ravi", MessageId(1, 2, 3)),
        Content.ChatPlace(90.0, -180.0, null, "", ""),
        Content.ChatPhotoData(ByteArray(500) { it.toByte() }),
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
        assertFailsWith<MalformedContentException> { decodeContent(MessageType.TrekStart, byteArrayOf(0, 1, 9)) }
        assertFailsWith<MalformedContentException> { decodeContent(MessageType.TrekNote, ByteArray(18)) }
    }

    @Test
    fun `the largest photo and its note fit into what the server takes for them`() {
        val name = "x".repeat(MAX_NAME_BYTES)
        val words = "आ".repeat(MAX_CHAT_TEXT)
        val id = MessageId(1, 2, 3)
        val note = Content.ChatPhoto(PhotoNote(STORED_ID, 1_280, 1_280, MAX_PHOTO_BYTES), words, name, id)
        for (content in listOf(note, Content.ChatPlace(1.0, 2.0, 3f, words, name, id))) {
            val bytes = encodeContent(content).size + MessageLayout.OVERHEAD_BYTES
            assertTrue((bytes + 2) / 3 * 4 <= 6_000, "${content.type} must count as written")
        }
        val photo = encodeContent(Content.ChatPhotoData(ByteArray(MAX_PHOTO_BYTES))).size + MessageLayout.OVERHEAD_BYTES
        assertTrue(photo <= MAX_PHOTO_MESSAGE_BYTES && (photo + 2) / 3 * 4 <= 125_000)
    }

    @Test
    fun `photos and places outside the limits are neither made nor accepted`() {
        val note = PhotoNote(STORED_ID, 10, 10, 10)
        val place = Content.ChatPlace(1.0, 2.0, 3f, "", "")
        val long = "x".repeat(MAX_CHAT_TEXT + 1)
        val wrong = listOf(
            Content.ChatPhoto(note.copy(width = 0), "", ""), Content.ChatPhoto(note.copy(height = 1_281), "", ""),
            Content.ChatPhoto(note.copy(bytes = 0), "", ""), Content.ChatPhoto(note.copy(bytes = 90_001), "", ""),
            Content.ChatPhoto(note.copy(storedId = "not an ID"), "", ""),
            Content.ChatPhoto(note, long, ""), Content.ChatPhoto(note, " \n", ""), Content.ChatPhoto(note, "", long),
            place.copy(latitude = 90.1), place.copy(longitude = Double.NaN), place.copy(text = long),
            Content.ChatPhotoData(ByteArray(0)), Content.ChatPhotoData(ByteArray(MAX_PHOTO_BYTES + 1)),
        )
        for (content in wrong) assertFailsWith<IllegalArgumentException> { encodeContent(content) }

        val good = encodeContent(Content.ChatPhoto(note, "", ""))
        fun assertRefused(type: MessageType, bytes: ByteArray) {
            assertFailsWith<MalformedContentException> { decodeContent(type, bytes) }
        }
        // Width, height and size are the last three numbers.
        for (field in 0..2) {
            for (value in listOf(0, -1, 127)) {
                val start = good.size - 12 + field * 4
                val bad = good.copyOf()
                bad[start] = value.toByte()
                if (value == 0) bad[start + 3] = 0
                assertRefused(MessageType.ChatPhoto, bad)
            }
        }
        for (size in 0 until good.size) assertRefused(MessageType.ChatPhoto, good.copyOf(size))
        assertRefused(MessageType.ChatPhoto, good + long.encodeToByteArray())
        assertRefused(MessageType.ChatPhoto, good + 32)
        assertRefused(MessageType.ChatPhoto, good + -1)
        val goodPlace = encodeContent(place)
        for (size in 0 until goodPlace.size) assertRefused(MessageType.ChatPlace, goodPlace.copyOf(size))
        assertRefused(MessageType.ChatPlace, goodPlace.copyOf().also { it[2] = 127 })
        assertRefused(MessageType.ChatPhotoData, ByteArray(0))
        assertRefused(MessageType.ChatPhotoData, ByteArray(MAX_PHOTO_BYTES + 1))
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
