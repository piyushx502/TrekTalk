package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.crypto.FORMAT_VERSION
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.MAX_MESSAGE_BYTES
import com.trektalk.shared.domain.crypto.MessageCrypto
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageReceiverTest {
    private class Memory : AcceptedMessages {
        private val ids = mutableSetOf<MessageId>()
        override fun ifNew(id: MessageId, time: Long, keepSeconds: Long, action: () -> Unit): Boolean {
            if (id in ids) return false
            action()
            return ids.add(id)
        }
    }

    private val now = 1_800_000_000L
    private val crypto = MessageCrypto(ByteArray(16) { 1 })
    private val sender = MessageSender(crypto, senderId = 100, session = 5)
    private val receiver = MessageReceiver(crypto, ownSenderId = 200, Memory())
    private val handled = mutableListOf<ReceivedMessage>()
    private val hello = Content.Text("hello")

    private fun receive(message: ByteArray, at: Long = now) = receiver.receive(message, at) {
        handled += it
    }

    @Test
    fun `a genuine message is handled once, however often it arrives`() {
        val message = sender.seal(hello, now)
        assertEquals(ReceiveResult.Accepted, receive(message))
        assertEquals(ReceiveResult.Duplicate, receive(message))
        assertEquals(listOf(ReceivedMessage(MessageId(100, 5, 0), now, hello)), handled)
    }

    @Test
    fun `messages that arrive in the wrong order are all handled`() {
        val messages = List(3) { sender.seal(hello, now) }
        assertTrue(messages.reversed().all { receive(it) == ReceiveResult.Accepted })
    }

    @Test
    fun `bad messages are dropped with a reason and the next one still works`() {
        val good = sender.seal(hello, now)
        val otherKey = MessageSender(MessageCrypto(ByteArray(16) { 2 }), 100, 5).seal(hello, now)
        val own = MessageSender(crypto, 200, 5).seal(hello, now)
        fun raw(version: Byte, type: Byte, content: ByteArray) =
            crypto.seal(Header(version, type, 100, 5, 99, now), content)

        assertEquals(ReceiveResult.Malformed, receive(ByteArray(0)))
        assertEquals(ReceiveResult.Malformed, receive(good.copyOf(49)))
        assertEquals(ReceiveResult.Malformed, receive(ByteArray(MAX_MESSAGE_BYTES + 1)))
        assertEquals(ReceiveResult.NotGenuine, receive(good.copyOf(good.size - 1)))
        assertEquals(ReceiveResult.NotGenuine, receive(otherKey))
        assertEquals(ReceiveResult.OwnMessage, receive(own))
        assertEquals(ReceiveResult.UnknownVersion, receive(raw(2, 8, ByteArray(3))))
        assertEquals(ReceiveResult.UnknownType, receive(raw(FORMAT_VERSION, 77, ByteArray(3))))
        assertEquals(ReceiveResult.Malformed, receive(raw(FORMAT_VERSION, MessageType.SosClear.code, ByteArray(3))))
        assertTrue(handled.isEmpty())
        assertEquals(ReceiveResult.Accepted, receive(good))
    }

    @Test
    fun `random junk never stops the receiver`() {
        val random = Random(1)
        repeat(20_000) {
            receive(random.nextBytes(random.nextInt(300)).also { if (it.isNotEmpty()) it[0] = 1 })
        }
        assertTrue(handled.isEmpty())
        assertEquals(ReceiveResult.Accepted, receive(sender.seal(hello, now)))
    }

    @Test
    fun `a message is refused only after 48 hours`() {
        assertEquals(ReceiveResult.Accepted, receive(sender.seal(hello, now - 48 * 3600)))
        assertEquals(ReceiveResult.TooOld, receive(sender.seal(hello, now - 48 * 3600 - 1)))
    }

    @Test
    fun `a time in the future becomes the arrival time`() {
        receive(sender.seal(hello, now + 1_000_000))
        assertEquals(now, handled.single().time)
    }

    @Test
    fun `an SOS is old after 10 minutes`() {
        receive(sender.seal(Content.Sos(1, null, ""), now - 600))
        assertFalse(handled.single().isOldSos(now))
        assertTrue(handled.single().isOldSos(now + 1))
    }

    @Test
    fun `an older position is never newer`() {
        // Same run of the app: only the counter matters, even if the clock was changed.
        assertTrue(Moment(1, 11, 50).isNewerThan(Moment(1, 10, 90)))
        assertFalse(Moment(1, 9, 99).isNewerThan(Moment(1, 10, 90)))
        assertFalse(Moment(1, 10, 90).isNewerThan(Moment(1, 10, 90)))
        // After the sender restarts the app, the counter starts again and the time matters.
        assertTrue(Moment(2, 0, 91).isNewerThan(Moment(1, 10, 90)))
        assertFalse(Moment(2, 0, 89).isNewerThan(Moment(1, 10, 90)))
    }

    @Test
    fun `a sender whose clock was fast does not stay stuck at an old position`() {
        receive(MessageSender(crypto, 100, 1).seal(hello, now + 9_999), at = now)
        receive(MessageSender(crypto, 100, 2).seal(hello, now + 60), at = now + 60)
        assertTrue(handled[1].moment.isNewerThan(handled[0].moment))
    }

    @Test
    fun `a message is not used up if handling it fails`() {
        val message = sender.seal(hello, now)
        assertFailsWith<IllegalStateException> {
            receiver.receive(message, now) { error("disk full") }
        }
        assertEquals(ReceiveResult.Accepted, receive(message))
    }
}
