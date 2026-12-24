package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.toBytes
import com.trektalk.shared.domain.voice.TalkStatus
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class Sent(val roomId: String, val packets: List<OpusPacket>, val replyTo: MessageId?)

private class FakeChats : Chats {
    val sent = mutableListOf<Sent>()
    val sounds = mutableMapOf<MessageId, List<OpusPacket>>()
    val played = mutableListOf<MessageId>()
    var isFull = false

    override suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId?) {
        delay(50)
        if (isFull) throw IOException("no space")
        sent += Sent(roomId, packets, replyTo)
    }

    override suspend fun sound(roomId: String, id: MessageId) = sounds[id]
    override suspend fun played(roomId: String, id: MessageId) {
        played += id
    }

    override val previews = MutableStateFlow(emptyMap<String, ChatPreview>())
    override fun content(roomId: String): Flow<ChatContent> = emptyFlow()
    override fun readBy(roomId: String, id: MessageId): Flow<ReadBy> = emptyFlow()
    override suspend fun send(roomId: String, text: String, replyTo: MessageId?) = Unit
    override suspend fun tryAgain(roomId: String, id: MessageId) = Unit
    override suspend fun react(roomId: String, id: MessageId, reaction: Reaction?) = Unit
    override suspend fun deleteForMe(roomId: String, id: MessageId) = Unit
    override suspend fun deleteForAll(roomId: String, id: MessageId) = Unit
    override suspend fun seen(roomId: String, id: MessageId) = Unit
    override suspend fun saveDraft(roomId: String, text: String) = Unit
    override suspend fun search(words: String) = emptyList<ChatHit>()
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatVoiceTest : PhonesTest() {
    private inner class Chat(val phone: Phone, scope: CoroutineScope) {
        val chats = FakeChats()
        val room = phone.squads.roomIds.first()
        val voice = RealChatVoice(
            phone.microphone, phone.loudspeaker, phone.turns, { chats }, { phone.squads.roomIds },
            phone.sos.starts(), scope,
        )
        val recording get() = voice.recording.value
        val playing get() = voice.playing.value

        fun addSound(number: Int, seconds: Int): MessageId {
            val id = MessageId(9, 1, number)
            chats.sounds[id] = List(seconds * 50) { OpusPacket("sound $number, $it".toByteArray()) }
            return id
        }
    }

    /** Like in the app, one failure does not end everything else. */
    private fun TestScope.chat(phone: Phone): Chat {
        val context = backgroundScope.coroutineContext
        return Chat(phone, CoroutineScope(context + SupervisorJob(context.job))).also { runCurrent() }
    }

    /** Two phones on a trek, and the chat of the second. */
    private suspend fun TestScope.trek(server: FakeServer = server()): Pair<Phone, Chat> {
        val (asha, ravi) = squadOf(server, "Ravi").onEach { it.trekTogether() }
        return asha to chat(ravi)
    }

    private suspend fun TestScope.alone(): Chat = chat(creator(server()))

    private fun assertKept(chat: Chat, seconds: Int) {
        val kept = checkNotNull(chat.recording)
        assertTrue(kept.isStopped)
        assertEquals(seconds, kept.seconds)
        assertEquals(0f, kept.level)
        assertTrue("never sent by itself", chat.chats.sent.isEmpty())
    }

    @Test
    fun `a message is recorded and sent without a trek`() = runTest {
        val chat = alone()
        val reply = MessageId(1, 2, 3)
        chat.voice.start(chat.room)
        advanceTimeBy(3_100)
        assertEquals(Recording(chat.room, 3, 0.5f, isLocked = false, isStopped = false), chat.recording)
        assertTrue(chat.voice.send(reply))
        assertNull(chat.recording)
        val sent = chat.chats.sent.single()
        assertEquals(chat.room, sent.roomId)
        assertEquals(reply, sent.replyTo)
        assertEquals(chat.phone.microphone.spoken, sent.packets)
        assertFalse(chat.voice.microphoneFailed.value)
    }

    @Test
    fun `less than half a second is not sent`() = runTest {
        val chat = alone()
        for (millis in listOf(0L, 10L, 450L)) {
            chat.voice.start(chat.room)
            advanceTimeBy(millis)
            assertFalse(chat.voice.send())
            assertNull(chat.recording)
        }
        assertTrue(chat.chats.sent.isEmpty())
        assertFalse("a short touch is no problem of the microphone", chat.voice.microphoneFailed.value)
    }

    @Test
    fun `a recording ends after a minute and waits`() = runTest {
        val chat = alone()
        chat.voice.start(chat.room)
        chat.voice.lock()
        advanceTimeBy(30_000)
        assertTrue(chat.recording!!.isLocked)
        advanceTimeBy(40_000)
        assertKept(chat, 60)
        assertTrue(chat.voice.send())
        assertEquals(3_000, chat.chats.sent.single().packets.size)
    }

    @Test
    fun `a recording ends before it is too large for the server`() = runTest {
        val chat = alone()
        val microphone = chat.phone.microphone
        // 16 kbit/s is 40 bytes for each packet, so a normal minute fits. 24 kbit/s does not.
        for ((bytes, seconds) in listOf(40 to 60, 60 to 47, 1_275 to 2)) {
            microphone.packetBytes = bytes
            microphone.spoken.clear()
            chat.chats.sent.clear()
            chat.voice.start(chat.room)
            advanceTimeBy(61_000)
            assertKept(chat, seconds)
            assertTrue(chat.voice.send())
            val packets = chat.chats.sent.single().packets
            assertTrue(packets.toBytes().size <= MAX_VOICE_MESSAGE_BYTES)
            assertEquals("no gap", microphone.spoken.take(packets.size), packets)
        }
    }

    @Test
    fun `a recording can be stopped, thrown away, and is sent once`() = runTest {
        val chat = alone()
        chat.voice.start(chat.room)
        advanceTimeBy(2_010)
        chat.voice.discard()
        assertNull(chat.recording)
        chat.voice.start(chat.room)
        advanceTimeBy(2_050)
        chat.voice.stop()
        advanceTimeBy(5_000)
        assertKept(chat, 2)
        chat.voice.start(chat.room)
        assertKept(chat, 2)
        val taps = List(2) { async { chat.voice.send() } }
        assertEquals(listOf(true, true), taps.map { it.await() })
        assertEquals(1, chat.chats.sent.size)
        assertFalse(chat.voice.send())
    }

    @Test
    fun `a message is sent although its screen closes, and kept if it cannot be saved`() = runTest {
        val chat = alone()
        chat.chats.isFull = true
        chat.voice.start(chat.room)
        advanceTimeBy(2_010)
        assertTrue(runCatching { chat.voice.send() }.isFailure)
        assertKept(chat, 2)
        chat.chats.isFull = false
        val screen = launch { chat.voice.send() }
        runCurrent()
        screen.cancel()
        advanceTimeBy(1_000)
        assertEquals(1, chat.chats.sent.size)
        assertNull(chat.recording)
    }

    @Test
    fun `a waiting recording of a squad that is gone makes room`() = runTest {
        val chat = alone()
        chat.voice.start(chat.room)
        advanceTimeBy(2_010)
        chat.voice.stop()
        chat.phone.leave()
        assertNull(chat.phone.create())
        val next = chat.phone.squads.roomIds.single()
        chat.voice.start(next)
        advanceTimeBy(1_010)
        assertEquals(next, chat.recording?.roomId)
        assertFalse(chat.recording!!.isStopped)
    }

    @Test
    fun `microphone problems are shown and what was said is kept`() = runTest {
        val chat = alone()
        chat.phone.microphone.isBroken = true
        chat.voice.start(chat.room)
        advanceTimeBy(100)
        assertNull(chat.recording)
        assertTrue(chat.voice.microphoneFailed.value)
        chat.voice.microphoneFailureSeen()
        chat.phone.microphone.isBroken = false
        chat.phone.microphone.failAfter = 100
        chat.voice.start(chat.room)
        advanceTimeBy(3_000)
        assertKept(chat, 2)
        assertTrue(chat.voice.microphoneFailed.value)
    }

    @Test
    fun `a phone call stops the recording and keeps it`() = runTest {
        val chat = alone()
        chat.voice.start(chat.room)
        advanceTimeBy(4_010)
        chat.phone.microphone.isInCall = true
        advanceTimeBy(1_000)
        assertKept(chat, 4)
        assertFalse(chat.voice.microphoneFailed.value)
        chat.voice.discard()
        chat.voice.start(chat.room)
        advanceTimeBy(1_000)
        assertNull(chat.recording)
        assertTrue("says that it does not work now", chat.voice.microphoneFailed.value)
    }

    @Test
    fun `an own SOS and the alarm of another stop the recording and the message that plays`() = runTest {
        val (asha, chat) = trek()
        val id = chat.addSound(1, 60)
        val ravi = chat.phone
        chat.voice.start(chat.room)
        advanceTimeBy(3_010)
        ravi.sos.start()
        advanceTimeBy(100)
        assertKept(chat, 3)
        advanceTimeBy(1_000)
        assertNotNull("the SOS was sent at once", ravi.sos.own.value?.sentAt)
        // Somebody in need may want to say more.
        chat.voice.discard()
        chat.voice.start(chat.room)
        advanceTimeBy(40_000)
        assertFalse("not stopped by each repetition", chat.recording!!.isStopped)
        chat.voice.discard()
        ravi.sos.end()
        advanceTimeBy(5_000)

        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNotNull(chat.playing)
        asha.sos.start()
        advanceTimeBy(2_000)
        assertTrue(ravi.sos.alarm.first())
        assertNull(chat.playing)
    }

    @Test
    fun `a message that cannot be played says so`() = runTest {
        val chat = alone()
        val id = chat.addSound(1, 10)
        runCurrent()
        chat.phone.loudspeaker.isInCall = true
        chat.voice.playOrStop(chat.room, id)
        runCurrent()
        assertTrue(chat.voice.playingFailed.value)
        assertNull(chat.playing)
    }

    @Test
    fun `a message plays with its progress, is marked, and can be stopped`() = runTest {
        val chat = alone()
        val id = chat.addSound(1, 10)
        runCurrent()
        assertNull("nothing plays by itself", chat.playing)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(5_010)
        assertEquals(0.5f, chat.playing!!.progress, 0.02f)
        assertEquals(listOf(id), chat.chats.played)
        advanceTimeBy(6_000)
        assertNull(chat.playing)
        assertEquals(chat.chats.sounds[id], chat.phone.loudspeaker.heard)
        assertEquals(1, chat.phone.loudspeaker.finished)

        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNull(chat.playing)
        assertEquals(1, chat.phone.loudspeaker.cutOff)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNotNull("a third tap plays again", chat.playing)
    }

    @Test
    fun `a second message replaces the first`() = runTest {
        val chat = alone()
        val (first, second) = listOf(chat.addSound(1, 10), chat.addSound(2, 1))
        chat.voice.playOrStop(chat.room, first)
        advanceTimeBy(1_000)
        chat.voice.playOrStop(chat.room, second)
        advanceTimeBy(100)
        assertEquals(second, chat.playing?.id)
        advanceTimeBy(2_000)
        assertNull(chat.playing)
        assertEquals(chat.chats.sounds[second], chat.phone.loudspeaker.heard.takeLast(50))
    }

    @Test
    fun `nothing plays in a call or without its sound, and it stays new`() = runTest {
        val chat = alone()
        val id = chat.addSound(1, 10)
        chat.phone.loudspeaker.isInCall = true
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNull(chat.playing)
        chat.phone.loudspeaker.isInCall = false
        chat.voice.playOrStop(chat.room, MessageId(5, 5, 5))
        advanceTimeBy(1_000)
        assertNull(chat.playing)
        assertTrue(chat.chats.played.isEmpty())
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNotNull(chat.playing)
    }

    @Test
    fun `recording stops the message that plays, and nothing plays into a recording`() = runTest {
        val chat = alone()
        val id = chat.addSound(1, 10)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        chat.voice.start(chat.room)
        advanceTimeBy(1_000)
        assertNull(chat.playing)
        val heard = chat.phone.loudspeaker.heard.size
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_050)
        assertNull(chat.playing)
        assertEquals(heard, chat.phone.loudspeaker.heard.size)
        assertFalse(chat.recording!!.isStopped)
        chat.voice.stop()
        advanceTimeBy(100)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNotNull("a waiting recording is not in the way", chat.playing)
        assertKept(chat, 2)
    }

    @Test
    fun `a live talk stops the message that plays and is heard whole`() = runTest {
        val (asha, chat) = trek()
        val id = chat.addSound(1, 60)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(2_000)
        asha.voice.startTalking()
        advanceTimeBy(3_000)
        assertNull(chat.playing)
        assertTrue(chat.phone.voice.busy.value)
        // Nothing of the chat starts while somebody talks.
        chat.voice.playOrStop(chat.room, id)
        chat.voice.start(chat.room)
        advanceTimeBy(1_000)
        assertNull(chat.playing)
        assertNull(chat.recording)
        asha.voice.stopTalking()
        advanceTimeBy(5_000)
        val spoken = asha.microphone.spoken
        assertEquals(spoken, chat.phone.loudspeaker.heard.takeLast(spoken.size))
        assertNull("it does not go on by itself", chat.playing)
        chat.voice.playOrStop(chat.room, id)
        advanceTimeBy(1_000)
        assertNotNull(chat.playing)
    }

    @Test
    fun `a live talk stops a recording, which is kept, and is heard whole`() = runTest {
        val (asha, chat) = trek()
        chat.voice.start(chat.room)
        chat.voice.lock()
        advanceTimeBy(5_010)
        asha.voice.startTalking()
        advanceTimeBy(3_000)
        asha.voice.stopTalking()
        advanceTimeBy(5_000)
        val kept = checkNotNull(chat.recording)
        assertTrue(kept.isStopped && kept.seconds in 5..6)
        assertEquals(asha.microphone.spoken, chat.phone.loudspeaker.heard)
        assertTrue(chat.chats.sent.isEmpty())
        assertTrue(chat.voice.send())
    }

    @Test
    fun `holding to talk live stops the message that plays or is recorded`() = runTest {
        val (asha, chat) = trek()
        val ravi = chat.phone
        chat.voice.playOrStop(chat.room, chat.addSound(1, 60))
        advanceTimeBy(1_000)
        ravi.voice.startTalking()
        advanceTimeBy(2_000)
        assertNull(chat.playing)
        assertNotNull(ravi.voice.secondsLeft.value)
        ravi.voice.stopTalking()
        advanceTimeBy(4_000)
        assertEquals(TalkStatus.Sent, ravi.voice.status.value)
        assertEquals(ravi.microphone.spoken, asha.loudspeaker.heard)

        ravi.microphone.spoken.clear()
        asha.loudspeaker.heard.clear()
        chat.voice.start(chat.room)
        advanceTimeBy(2_010)
        ravi.voice.startTalking()
        advanceTimeBy(2_000)
        assertKept(chat, 2)
        ravi.voice.stopTalking()
        advanceTimeBy(4_000)
        assertTrue(chat.voice.send())
        val recorded = chat.chats.sent.single().packets
        assertEquals("no word is in both", ravi.microphone.spoken, recorded + asha.loudspeaker.heard)
    }

    @Test
    fun `a build without a server sends and plays nothing`() = runTest {
        val phone = Phone(this, server(), "Asha")
        val voice = RealChatVoice(
            phone.microphone, phone.loudspeaker, phone.turns, { null }, { listOf("room") }, emptyFlow(),
            backgroundScope,
        )
        voice.playOrStop("room", MessageId(1, 1, 1))
        voice.start("room")
        advanceTimeBy(2_010)
        assertFalse(voice.send())
        assertNotNull(voice.recording.value)
        assertTrue(phone.loudspeaker.heard.isEmpty())
    }
}
