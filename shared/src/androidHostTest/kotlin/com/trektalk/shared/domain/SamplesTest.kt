package com.trektalk.shared.domain

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.storedMessageId
import com.trektalk.shared.domain.message.AcceptedMessages
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.Link
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageReceiver
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.PhotoNote
import com.trektalk.shared.domain.message.ReceiveResult
import com.trektalk.shared.domain.message.ReceivedMessage
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * Made by version 0.8.0, and the photos and places by the first version with them. Every later version must still open
 * them, or phones could not talk to each other.
 */
class SamplesTest {
    private fun String.hex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private val lines = checkNotNull(javaClass.getResourceAsStream("/samples-0.8.0.txt")).bufferedReader().readLines()
        .map { it.split(" ") }

    private fun value(name: String) = lines.single { it[0] == name }[1]

    private val location = Content.Location(32.2432001, -77.1892007, 4.5f, 1.25f, 359.5f, 81)
    private val packets = List(3) { i -> OpusPacket(ByteArray(40) { (it + i).toByte() }) }
    private val contents = listOf(
        location, Content.Location(-90.0, 180.0, null, null, null, null),
        Content.Presence("आशा é", 100, setOf(Link.Internet, Link.Radio)),
        Content.VoiceChunk(Long.MIN_VALUE, 29, true, packets), Content.VoiceClip(5, packets),
        Content.Sos(9, location, "Leg", 65), Content.Sos(10, null, ""), Content.SosAck(-3, 9), Content.SosClear(9),
        Content.Text("Wait at the bridge"),
    )

    private val photoContents = listOf(
        Content.ChatPhotoData(ByteArray(60) { (it * 7).toByte() }),
        Content.ChatPhoto(
            PhotoNote("01234567-89ab-4def-8123-456789abcdef", 1_280, 720, 68_000), "Camp है 🏔️", "आशा é",
            MessageId(-5, 6, -7),
        ),
        Content.ChatPhoto(PhotoNote("01234567-89ab-4def-8123-456789abcdef", 1, 1_280, 90_000), "", ""),
        Content.ChatPlace(32.2432001, -77.1892007, 12.5f, "Left path", "Ravi", MessageId(1, 2, 3)),
        Content.ChatPlace(-90.0, 180.0, null, "", ""),
    )

    private object EveryMessageIsNew : AcceptedMessages {
        override fun ifNew(id: MessageId, time: Long, keepSeconds: Long, action: () -> Unit): Boolean {
            action()
            return true
        }
    }

    @Test
    fun `messages of every type are still understood`() {
        val receiver = MessageReceiver(MessageCrypto(value("key").hex()), 1, EveryMessageIsNew)
        val received = mutableListOf<ReceivedMessage>()
        for (line in lines.filter { it[0] == "message" }) {
            assertEquals(ReceiveResult.Accepted, receiver.receive(line[1].hex(), 4_000_000_100, handle = received::add))
        }
        val expected = contents.mapIndexed { i, content ->
            ReceivedMessage(MessageId(-1234567890123456789, -77, i), 4_000_000_000 + i, content)
        }
        assertEquals(expected, received)
    }

    @Test
    fun `photos and places are still understood`() {
        val samples = checkNotNull(javaClass.getResourceAsStream("/samples-photos.txt")).bufferedReader().readLines()
            .map { it.split(" ") }
        val receiver = MessageReceiver(MessageCrypto(value("key").hex()), 1, EveryMessageIsNew)
        val received = mutableListOf<ReceivedMessage>()
        for ((message, id) in samples) {
            assertEquals(id, storedMessageId(message.hex()))
            assertEquals(ReceiveResult.Accepted, receiver.receive(message.hex(), 4_000_000_100, handle = received::add))
        }
        val expected = photoContents.mapIndexed { i, content ->
            ReceivedMessage(MessageId(-1234567890123456789, -77, i), 4_000_000_000 + i, content)
        }
        assertEquals(expected, received)
    }

    @Test
    fun `a message is stored under the same ID on every phone`() {
        for ((_, message, id) in lines.filter {
            it[0] == "message"
        }) {
            assertEquals(id, storedMessageId(message.hex()))
        }
    }

    @Test
    fun `invites, cards, phone keys and locked squad keys still open`() {
        val invite = checkNotNull(Invite.find(value("invite")))
        val keys = checkNotNull(PhoneKeys.parse(value("phoneKeys")))
        val lock = InviteLock(invite)
        val card = checkNotNull(lock.openCard(value("card").hex()))
        assertEquals(-42L to "आशा é", card.senderId to card.name)
        assertContentEquals(keys.publicKey, card.publicKey)
        assertEquals(lines.single { it[0] == "card" }[2], card.checkNumber)
        assertContentEquals(value("key").hex(), lock.openSquadKey(value("squadKey").hex(), 3, keys))
        assertEquals(value("invite") to value("phoneKeys"), invite.toLink() to keys.toText())
    }
}
