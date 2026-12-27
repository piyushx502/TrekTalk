package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.EventKind
import com.trektalk.shared.domain.chat.MAX_CHAT_TEXT
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageSender
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.VoiceMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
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

private const val DAY = 24 * 60 * 60L

/** Chats between two and three simulated phones. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    /** A long time in which none of these phones is connected. Every connected day costs seconds of real time. */
    private fun TestScope.pass(time: Long, vararg phones: Phone) {
        val connected = phones.filter { it.active.value }
        connected.forEach { it.disconnect() }
        seconds(time)
        connected.forEach { it.connect() }
        seconds(5)
    }

    private fun Phone.room() = squads.roomIds.single()
    private suspend fun Phone.content(room: String = room()) = chat.content(room).first()
    private suspend fun Phone.messages(room: String = room()) =
        content(room).entries.filterIsInstance<ChatEntry.Message>()

    private fun ChatEntry.Message.text() = when (val body = body) {
        is ChatBody.Text -> body.text
        is ChatBody.Voice -> if (body.isLiveTalk) "(talk)" else "(voice)"
        ChatBody.Deleted -> "(deleted)"
        is ChatBody.Photo -> "(photo)"
        is ChatBody.Place -> "(place)"
    }

    private suspend fun Phone.texts() = messages().map { it.text() }
    private suspend fun Phone.message(text: String) = messages().single { it.text() == text }
    private suspend fun Phone.say(text: String, replyTo: MessageId? = null) = chat.send(room(), text, replyTo)
    private suspend fun Phone.events() = content().entries.filterIsInstance<ChatEntry.Event>()
    private suspend fun Phone.seeAll() = chat.seen(room(), messages().last().id)
    private fun Phone.disconnect() {
        active.value = false
    }

    private fun Phone.connect() {
        active.value = true
    }

    /** Live talk belongs to a trek. */
    private fun TestScope.trekWithoutEvents(vararg phones: Phone) {
        phones.forEach { it.trekTogether() }
        seconds(1)
    }

    private fun Phone.outbox() = database.messageDao().outbox(room())
    private fun sound(packets: Int, size: Int = 40) =
        List(packets) { i -> OpusPacket(ByteArray(size) { (it + i).toByte() }) }

    private fun FakeServer.count(type: MessageType) = stored.count { checkNotNull(it.third.message)[1] == type.code }

    /** Sends something that this app would never send, as a member who has changed their app could. */
    private fun FakeServer.inject(message: ByteArray) = live.forEach { it.queue.trySend(message) }

    @Test
    fun `text, reply and reaction arrive in both directions`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.say("  Wait at the bridge \n")
        seconds(1)
        val first = ravi.messages().single()
        assertEquals("Wait at the bridge", first.text())
        assertEquals("Asha" to false, first.person.name to first.person.isMe)
        assertNull("only for own messages", first.state)
        ravi.say("We are there", replyTo = first.id)
        ravi.chat.react(ravi.room(), first.id, Reaction.Sun)
        seconds(1)
        val answer = asha.message("We are there")
        assertEquals(first.id, answer.quote?.id)
        assertEquals(ChatBody.Text("Wait at the bridge"), answer.quote?.body)
        assertTrue(answer.quote?.person?.isMe == true)
        fun reactions(message: ChatEntry.Message) =
            message.reactions.map { shown -> shown.reaction to shown.people.map { it.name }.sorted() }
        assertEquals(listOf(Reaction.Sun to listOf("Ravi")), reactions(asha.message("Wait at the bridge")))

        // A person has one reaction. A new one replaces it, and none takes it away.
        ravi.chat.react(ravi.room(), first.id, Reaction.Heart)
        asha.chat.react(asha.room(), first.id, Reaction.Heart)
        seconds(1)
        assertEquals(
            listOf(Reaction.Heart to listOf("Asha", "Ravi")),
            reactions(asha.message("Wait at the bridge")),
        )
        ravi.chat.react(ravi.room(), first.id, null)
        seconds(1)
        assertEquals(listOf(Reaction.Heart to listOf("Asha")), reactions(ravi.message("Wait at the bridge")))
    }

    @Test
    fun `a text is cut only between whole letters, and an empty one is not sent`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.say(" \n ")
        asha.say("x".repeat(MAX_CHAT_TEXT - 1) + "🏔️")
        seconds(1)
        assertEquals(listOf("x".repeat(MAX_CHAT_TEXT - 1)), ravi.texts())
        assertEquals(asha.texts(), ravi.texts())
    }

    @Test
    fun `the ticks tell what became of a message`() = runTest {
        val server = server()
        val (asha, ravi, _) = squadOf(server, "Ravi", "Meera")
        server.loseSignal()
        runCurrent()
        asha.say("Hello")
        assertEquals(SendState.Waiting, asha.message("Hello").state)
        server.signal = true
        seconds(20)
        assertEquals(SendState.Sent, asha.message("Hello").state)
        val id = asha.message("Hello").id
        assertEquals(1, ravi.content().unread)
        assertEquals(id, ravi.content().firstUnread)
        ravi.seeAll()
        assertEquals(0, ravi.content().unread)
        seconds(11)
        assertEquals(SendState.Read, asha.message("Hello").state)
        val readBy = asha.chat.readBy(asha.room(), id).first()
        assertEquals(listOf("Ravi") to listOf("Meera"), readBy.read.map { it.name } to readBy.notYet.map { it.name })
    }

    @Test
    fun `what was read is told at most every ten seconds`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        repeat(30) {
            asha.say("Message $it")
            seconds(1)
            ravi.seeAll()
        }
        seconds(15)
        assertTrue("${server.count(MessageType.ChatRead)} notes", server.count(MessageType.ChatRead) in 3..5)
        assertTrue(asha.messages().all { it.state == SendState.Read })
        ravi.seeAll()
        val before = server.count(MessageType.ChatRead)
        seconds(30)
        assertEquals("nothing new, so nothing to tell", before, server.count(MessageType.ChatRead))
    }

    @Test
    fun `an older message that arrives late is unread, and nobody thinks that it was read`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        asha.disconnect()
        runCurrent()
        asha.say("Late")
        seconds(60)
        meera.say("Newer")
        seconds(1)
        ravi.seeAll()
        seconds(15)
        asha.connect()
        seconds(5)
        assertEquals(listOf("Late", "Newer"), ravi.texts())
        assertEquals(ravi.message("Late").id, ravi.content().firstUnread)
        assertEquals("Ravi has read what came later, but not this", SendState.Sent, asha.message("Late").state)
        ravi.seeAll()
        seconds(12)
        assertEquals(SendState.Read, asha.message("Late").state)
    }

    @Test
    fun `messages without signal arrive once, also after both apps were closed`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.disconnect()
        server.loseSignal()
        runCurrent()
        asha.say("One")
        asha.say("Two")
        asha.restart()
        assertEquals(listOf("One", "Two"), asha.texts())
        seconds(3 * 3600)
        server.signal = true
        server.failStoreReplies = 1
        seconds(60)
        ravi.restart()
        ravi.connect()
        seconds(5)
        assertEquals(listOf("One", "Two"), ravi.texts())
        ravi.store.setSyncedUntil(ravi.room(), null)
        ravi.restart()
        seconds(5)
        assertEquals("read again from the beginning", listOf("One", "Two"), ravi.texts())
        assertTrue(asha.messages().all { it.state == SendState.Sent })
    }

    @Test
    fun `closing the app at any moment loses nothing and doubles nothing`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 1_000 // Sending one takes about a tenth of a second.
        val said = mutableListOf<String>()
        for (millis in 0L..300L step 20) {
            for (part in 1..2) {
                said += "$millis $part"
                asha.say(said.last())
            }
            advanceTimeBy(millis)
            asha.restart()
            if (millis % 40 == 0L) ravi.restart()
            seconds(4)
        }
        seconds(60)
        assertEquals(said.sorted(), ravi.texts().sorted())
        assertEquals(said.sorted(), asha.texts().sorted())
        assertTrue(asha.messages().all { it.state == SendState.Sent })
        assertTrue(asha.outbox().isEmpty())
    }

    @Test
    fun `a message that was written during a slow answer of the server is saved at once`() = runTest {
        val server = server()
        val (asha, _) = squadOf(server, "Ravi")
        server.loseSignal()
        val sending = backgroundScope.launch { asha.say("Quick") }
        runCurrent()
        assertTrue(sending.isCompleted)
        assertEquals(listOf("Quick"), asha.texts())
    }

    @Test
    fun `reaction, reading and deletion may arrive before their message, twice, and in the wrong order`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        val room = asha.room()
        val key = MessageCrypto(asha.key())
        val sender = MessageSender(key, asha.store.senderId(room), session = 9)
        val time = asha.now()
        val text = sender.seal(Content.ChatText("Meet at noon", "Asha"), time)
        val id = checkNotNull(Header.read(text)).id
        val other = sender.seal(Content.ChatText("Wrong", "Asha"), time)
        val otherId = checkNotNull(Header.read(other)).id
        val fromMeera = MessageSender(key, meera.store.senderId(room), session = 8)
        val heart = fromMeera.seal(Content.ChatReaction(id, Reaction.Heart), time)
        val flag = fromMeera.seal(Content.ChatReaction(id, Reaction.Flag), time)
        val deletion = sender.seal(Content.ChatDelete(otherId.session, otherId.seq), time)
        asha.disconnect()
        meera.disconnect()
        runCurrent()
        for (message in listOf(flag, heart, deletion, flag, deletion, other, text, other, heart, text)) {
            server.inject(message)
        }
        runCurrent()
        assertEquals(setOf("Meet at noon", "(deleted)"), ravi.texts().toSet())
        assertEquals(listOf(Reaction.Flag), ravi.message("Meet at noon").reactions.map { it.reaction })
        assertTrue("the words are gone", ravi.chat.search("wrong").isEmpty())
    }

    @Test
    fun `deleting for everyone leaves a trace on every phone, and only the sender can do it`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        asha.say("Oops")
        asha.say("Fine")
        seconds(1)
        meera.disconnect()
        runCurrent()
        val oops = asha.message("Oops").id
        assertTrue(asha.message("Oops").canDeleteForAll)
        assertFalse(ravi.message("Oops").canDeleteForAll)
        ravi.say("Really?", replyTo = oops)
        ravi.chat.react(ravi.room(), oops, Reaction.Smile)
        ravi.chat.deleteForAll(ravi.room(), oops)
        // The same as somebody with a changed app: a deletion that names the place of Asha's message.
        val key = MessageCrypto(ravi.key())
        val forger = MessageSender(key, ravi.store.senderId(ravi.room()), session = 5)
        server.inject(forger.seal(Content.ChatDelete(oops.session, oops.seq), ravi.now()))
        seconds(1)
        assertTrue("Oops" in asha.texts() && "Oops" in ravi.texts())

        asha.chat.deleteForAll(asha.room(), oops)
        seconds(1)
        for (phone in listOf(asha, ravi)) {
            assertEquals(listOf("(deleted)", "Fine", "Really?"), phone.texts())
            assertTrue(phone.message("(deleted)").reactions.isEmpty())
            assertEquals(ChatBody.Deleted, phone.message("Really?").quote?.body)
        }
        assertEquals(SendState.Sent, asha.message("(deleted)").state)
        assertTrue("without signal it is still there", "Oops" in meera.texts())
        meera.connect()
        seconds(2)
        assertFalse("Oops" in meera.texts())
    }

    @Test
    fun `after a day a message can no longer be deleted for everyone`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.say("Old")
        pass(DAY + 1, asha, ravi)
        assertFalse(asha.message("Old").canDeleteForAll)
        asha.chat.deleteForAll(asha.room(), asha.message("Old").id)
        seconds(1)
        assertEquals(listOf("Old"), ravi.texts())
    }

    @Test
    fun `deleting a waiting message takes it back`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.loseSignal()
        runCurrent()
        asha.say("Never sent")
        asha.say("Also not")
        asha.say("Sent")
        asha.chat.deleteForAll(asha.room(), asha.message("Never sent").id)
        asha.chat.deleteForMe(asha.room(), asha.message("Also not").id)
        assertEquals(listOf("Sent"), asha.texts())
        server.signal = true
        seconds(40)
        assertEquals(listOf("Sent"), ravi.texts())
        assertEquals("not even a deletion", 1, server.stored.size)
    }

    @Test
    fun `a message whose answer was lost is also deleted where it may have arrived`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.failStoreReplies = 1
        asha.say("Maybe there")
        runCurrent()
        assertEquals("stored, but this phone does not know it", 1, server.stored.size)
        assertEquals(SendState.Waiting, asha.message("Maybe there").state)
        asha.chat.deleteForAll(asha.room(), asha.message("Maybe there").id)
        ravi.restart()
        seconds(40)
        assertEquals(listOf("(deleted)"), ravi.texts())
        assertEquals(listOf("(deleted)"), asha.texts())
    }

    @Test
    fun `what was deleted for me never comes back`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.say("Secret")
        asha.chat.sendVoice(asha.room(), sound(50))
        seconds(2)
        for (message in ravi.messages()) ravi.chat.deleteForMe(ravi.room(), message.id)
        assertTrue(ravi.messages().isEmpty())
        ravi.store.setSyncedUntil(ravi.room(), null)
        ravi.restart()
        seconds(5)
        assertTrue(ravi.messages().isEmpty())
        assertEquals("the others keep it", 2, asha.messages().size)
        asha.say("Again?", replyTo = asha.message("Secret").id)
        seconds(1)
        assertNull("not available", checkNotNull(ravi.message("Again?").quote).body)
    }

    @Test
    fun `an SOS leaves at once while chat waits, also while a voice message is on its way`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.disconnect()
        runCurrent()
        repeat(100) { asha.say("Chat $it") }
        repeat(3) { asha.chat.sendVoice(asha.room(), sound(3_000)) }
        server.bytesPerSecond = 2_000
        asha.connect()
        advanceTimeBy(1_500)
        assertTrue("the chat is far from done", asha.outbox().size > 30)
        asha.sos.start()
        advanceTimeBy(300)
        assertEquals("Asha", ravi.sos.alerts.value.single().name)
        assertTrue("the chat still waits", asha.outbox().size > 30)
        asha.sos.end()
        server.bytesPerSecond = null
        seconds(120)
        assertEquals(103, ravi.messages().size)
        assertTrue(asha.outbox().isEmpty())
    }

    @Test
    fun `text never waits behind voice`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 10_000
        repeat(3) { asha.chat.sendVoice(asha.room(), sound(3_000)) }
        asha.say("Quick")
        seconds(1)
        assertEquals(listOf("Quick"), ravi.texts())
        seconds(60)
        assertEquals(4, ravi.messages().size)
        val voice = ravi.messages().first { it.text() == "(voice)" }
        val body = voice.body as ChatBody.Voice
        assertEquals(60, body.seconds)
        assertEquals(40, body.bars.size)
        assertTrue(body.isNew && !body.isMissing)
        assertEquals(sound(3_000), ravi.chat.sound(ravi.room(), voice.id))
        ravi.chat.played(ravi.room(), voice.id)
        assertFalse((ravi.messages().single { it.id == voice.id }.body as ChatBody.Voice).isNew)
    }

    @Test
    fun `the largest recording arrives whole, also after hours without signal`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        // 148,000 bytes with the lengths of the packets, the most that a recording can have.
        val largest = sound(2_999, 47) + sound(1, 1_047)
        assertEquals(148_000, largest.sumOf { it.bytes.size + 2 })
        asha.say("Before")
        ravi.disconnect()
        server.loseSignal()
        runCurrent()
        val voice = RealChatVoice(
            asha.microphone, asha.loudspeaker, asha.turns, { asha.chat }, { asha.squads.roomIds }, emptyFlow(),
            backgroundScope,
        )
        asha.chat.sendVoice(asha.room(), largest, replyTo = asha.message("Before").id)
        asha.microphone.packetBytes = 47
        voice.start(asha.room())
        advanceTimeBy(61_000)
        assertTrue(voice.send())
        seconds(5 * 3600)
        server.signal = true
        seconds(40)
        ravi.connect()
        seconds(5)
        val voices = ravi.messages().filter { it.text() == "(voice)" }
        assertEquals(listOf(largest, asha.microphone.spoken), voices.map { ravi.chat.sound(ravi.room(), it.id) })
        assertEquals("Before", (voices.first().quote?.body as ChatBody.Text).text)
        for (message in server.stored) assertTrue(checkNotNull(message.third.message).size <= 150_000)
    }

    @Test
    fun `written and voice messages have an allowance of their own`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        repeat(61) { asha.chat.sendVoice(asha.room(), sound(1)) }
        seconds(5)
        assertEquals(1, asha.messages().count { it.state == SendState.WaitingForAllowance })
        asha.say("Text still works")
        seconds(1)
        assertTrue("Text still works" in ravi.texts())
        repeat(200) { asha.say("Text $it") }
        seconds(5)
        assertEquals(SendState.WaitingForAllowance, asha.message("Text 199").state)
        asha.sos.start()
        seconds(1)
        assertEquals(1, ravi.sos.alerts.value.size)
        asha.sos.end()
        // The pauses between two tries grow to an hour.
        seconds(5000)
        assertTrue(asha.messages().all { it.state == SendState.Sent })
        assertEquals(262, ravi.messages().size)
    }

    @Test
    fun `a refused message can be tried again and stays the same one`() = runTest {
        val server = server()
        server.knowsChat = false
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.chat.sendVoice(asha.room(), sound(3_000))
        seconds(5)
        val refused = asha.messages().single()
        assertEquals("too large for a server without chat.sql", SendState.Failed, refused.state)
        assertTrue(asha.chat.isServerOld.value)
        server.knowsChat = true
        seconds(60)
        assertFalse(asha.chat.isServerOld.value)
        asha.chat.tryAgain(asha.room(), refused.id)
        seconds(5)
        assertEquals(refused.id to SendState.Sent, asha.messages().single().let { it.id to it.state })
        assertEquals(refused.id, ravi.messages().single().id)
    }

    @Test
    fun `without the server file the chat works within the old limits`() = runTest {
        val server = server()
        server.knowsChat = false
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.say("Hello")
        seconds(1)
        assertEquals(listOf("Hello"), ravi.texts())
        ravi.disconnect()
        runCurrent()
        asha.say("Missed")
        seconds(3600)
        ravi.connect()
        seconds(5)
        assertEquals(listOf("Hello", "Missed"), ravi.texts())
        ravi.disconnect()
        pass(2 * DAY, asha)
        ravi.connect()
        seconds(5)
        assertEquals("the server forgets after a day", listOf(EventKind.Gap), ravi.events().map { it.kind })
    }

    @Test
    fun `live talks are in the chat once, new only if they were missed`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        meera.disconnect()
        runCurrent()
        trekWithoutEvents(asha, ravi)
        asha.voice.startTalking()
        advanceTimeBy(3_000)
        asha.voice.stopTalking()
        seconds(5)
        meera.connect()
        seconds(5)
        for (phone in listOf(asha, ravi, meera)) {
            phone.restart()
            seconds(5)
            val body = phone.messages().single().body as ChatBody.Voice
            assertTrue(body.isLiveTalk)
            assertEquals(phone.userName, phone === meera, body.isNew)
        }
        assertEquals(asha.microphone.spoken, meera.chat.sound(meera.room(), meera.messages().single().id))
        assertEquals(SendState.Sent, asha.messages().single().state)
        // Voice forgets its talks after 24 hours. The chat keeps them, and what became of them.
        pass(2 * DAY, asha, ravi, meera)
        assertFalse((ravi.messages().single().body as ChatBody.Voice).isNew)
        assertNotNull(ravi.chat.sound(ravi.room(), ravi.messages().single().id))
    }

    @Test
    fun `a chat is written only when something became of a live talk`() = runTest {
        val asha = creator(server())
        val database = asha.database
        val id = MessageId(5, 1, 1)
        database.chatDao().add(ChatRow(asha.room(), id, ChatKind.LiveTalk, asha.now(), asha.now() + DAY, talkId = 7))
        var changes = 0
        backgroundScope.launch { database.invalidationTracker.createFlow("chat_messages").collect { changes++ } }
        seconds(1)
        fun talk(state: RecordingState) = VoiceMessage(asha.room(), 5, 7, "Ravi", asha.now(), 100, byteArrayOf(), state)
        val before = changes
        database.voiceDao().replace(talk(RecordingState.New))
        seconds(1)
        assertEquals("it was new before", before, changes)
        database.voiceDao().replace(talk(RecordingState.Heard))
        seconds(1)
        assertTrue(changes > before)
        assertFalse((asha.messages().single().body as ChatBody.Voice).isNew)
    }

    @Test
    fun `a live talk that waited too long is not sent, and can be tried again`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        trekWithoutEvents(asha, ravi)
        server.loseSignal()
        runCurrent()
        asha.voice.startTalking()
        advanceTimeBy(2_000)
        asha.voice.stopTalking()
        seconds(31 * 60)
        assertEquals(SendState.Failed, asha.messages().single().state)
        server.signal = true
        seconds(40)
        assertTrue(ravi.messages().isEmpty())
        asha.chat.tryAgain(asha.room(), asha.messages().single().id)
        seconds(5)
        assertEquals(SendState.Sent, asha.messages().single().state)
        assertEquals(listOf("(talk)"), ravi.texts())
    }

    @Test
    fun `somebody leaves twice while a phone is offline, and it can still read everything`() = runTest {
        val server = server()
        val (asha, ravi, meera, kiran) = squadOf(server, "Ravi", "Meera", "Kiran")
        ravi.disconnect()
        runCurrent()
        asha.say("Before")
        seconds(1)
        meera.leave()
        seconds(60)
        kiran.say("Between")
        seconds(1)
        kiran.leave()
        seconds(60)
        asha.say("After")
        pass(9 * DAY, asha)
        ravi.connect()
        seconds(5)
        assertEquals(listOf("Before", "Between", "After"), ravi.texts())
        assertEquals("Kiran", ravi.message("Between").person.name)
        val left = ravi.events().filter { it.kind == EventKind.Left }.mapNotNull { it.name }
        assertEquals(listOf("Kiran", "Meera"), left.sorted())
    }

    @Test
    fun `a live message with a key that this phone does not have yet is not lost`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        seconds(10)
        // Ravi hears nothing of the change, except by the first message after it.
        asha.squads.remove(asha.members().getValue("Meera"))
        asha.say("New key")
        seconds(70)
        assertEquals(listOf("New key"), ravi.texts())
        assertTrue(meera.squads.roomIds.isEmpty())
    }

    @Test
    fun `everything is gone after 15 days, on the server and on both phones`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.room()
        asha.say("Old")
        asha.chat.sendVoice(room, sound(50))
        seconds(2)
        ravi.chat.react(room, ravi.message("Old").id, Reaction.Thumb)
        ravi.seeAll()
        ravi.disconnect()
        pass(8 * DAY, asha)
        asha.say("Newer")
        pass(7 * DAY - 3600, asha)
        assertTrue("Old" in asha.texts())
        seconds(2 * 3600)
        ravi.connect()
        seconds(700)
        for (phone in listOf(asha, ravi)) {
            assertEquals(phone.userName, listOf("Newer"), phone.texts())
            for (table in listOf("chat_sounds", "chat_reactions", "chat_receipts")) {
                phone.database.query("SELECT COUNT(*) FROM $table", null).use {
                    it.moveToFirst()
                    assertEquals("${phone.userName} $table", 0, it.getInt(0))
                }
            }
        }
        phoneReadsAgain(ravi)
        assertEquals(listOf("Newer"), ravi.texts())
        server.cleanUp()
        assertEquals(1, server.count(MessageType.ChatText))
    }

    private fun TestScope.phoneReadsAgain(phone: Phone) {
        phone.store.setSyncedUntil(phone.room(), null)
        phone.restart()
        seconds(5)
    }

    @Test
    fun `a fast clock cannot make a message stay longer`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.clockError = 100 * DAY
        asha.say("From the future")
        seconds(1)
        assertEquals(ravi.now() - 1, ravi.message("From the future").time)
        asha.clockError = 0
        pass(15 * DAY - 3600, asha, ravi)
        assertEquals(1, ravi.messages().size)
        seconds(2 * 3600)
        assertTrue(ravi.messages().isEmpty())
        assertTrue("also on the phone with the wrong clock", asha.messages().isEmpty())
        phoneReadsAgain(ravi)
        assertTrue(ravi.messages().isEmpty())
    }

    @Test
    fun `nothing is lost while this phone's own clock is far ahead`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.disconnect()
        runCurrent()
        asha.say("Hello")
        seconds(60)
        ravi.clockError = 400 * DAY
        ravi.connect()
        seconds(5)
        assertTrue("taken for too old", ravi.texts().isEmpty())
        ravi.disconnect()
        runCurrent()
        ravi.clockError = 0
        ravi.connect()
        seconds(5)
        assertEquals(listOf("Hello"), ravi.texts())
    }

    @Test
    fun `a phone that was away for too long says that messages are gone`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        seconds(60)
        ravi.disconnect()
        runCurrent()
        asha.say("Never seen")
        pass(10 * DAY, asha)
        asha.say("Still there")
        pass(6 * DAY, asha)
        ravi.connect()
        seconds(5)
        val kinds = ravi.content().entries.map { (it as? ChatEntry.Event)?.kind ?: "message" }
        assertEquals(listOf(EventKind.Gap, "message"), kinds)
        ravi.restart()
        seconds(60)
        assertEquals("said once", 1, ravi.events().size)
        assertTrue(asha.events().none { it.kind == EventKind.Gap })
    }

    @Test
    fun `what was stored but not heard live arrives soon, also that somebody is safe`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.sos.start()
        seconds(2)
        server.losesLive = true
        asha.sos.end()
        asha.say("Lost on the way")
        seconds(130)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
        seconds(300)
        assertEquals(listOf("Lost on the way"), ravi.texts())
    }

    @Test
    fun `a voice message is never sent live, and arrives at once`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        seconds(5)
        asha.chat.sendVoice(asha.room(), sound(3_000))
        seconds(3)
        assertEquals(listOf("(voice)"), ravi.texts())
        assertTrue(server.messages.none { it[1] == MessageType.ChatVoice.code })
    }

    @Test
    fun `a quiet chat does not load the last recording again and again`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.chat.sendVoice(asha.room(), sound(3_000))
        seconds(1_300)
        server.fetched.clear()
        seconds(3_600)
        assertEquals(0, server.fetched.sumOf { it.second })
        asha.chat.sendVoice(asha.room(), sound(50))
        seconds(3)
        assertEquals(2, ravi.messages().size)
    }

    @Test
    fun `reading a lively chat does not use up what may be written`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        repeat(180) {
            asha.say("Message $it")
            seconds(1)
            ravi.seeAll()
            seconds(19)
        }
        val notes = server.count(MessageType.ChatRead)
        assertTrue("$notes notes", notes in 40..100)
        seconds(300)
        assertTrue(asha.messages().all { it.state == SendState.Read })
    }

    @Test
    fun `a gap is also shown if the server file was run during the absence`() = runTest {
        val server = server()
        server.knowsChat = false
        val (asha, ravi) = squadOf(server, "Ravi")
        seconds(60)
        ravi.disconnect()
        runCurrent()
        asha.say("Never seen")
        seconds(2)
        pass(2 * DAY, asha)
        server.cleanUp()
        server.knowsChat = true
        asha.say("Still there")
        pass(3 * DAY, asha)
        ravi.connect()
        seconds(5)
        val kinds = ravi.content().entries.map { (it as? ChatEntry.Event)?.kind ?: "message" }
        assertEquals(listOf(EventKind.Gap, "message"), kinds)
        ravi.disconnect()
        pass(3 * DAY, asha)
        ravi.connect()
        seconds(5)
        assertEquals("the new server keeps everything for longer", 1, ravi.events().size)
    }

    @Test
    fun `a clock that is set back keeps the order`() = runTest {
        val (asha, _) = squadOf(server(), "Ravi")
        val said = List(5) { "Message $it" }
        for (text in said) {
            asha.say(text)
            seconds(30)
        }
        asha.clockError = -3 * 3600
        seconds(700)
        assertEquals(said, asha.texts())
        asha.clockError = 0
        seconds(700)
        assertEquals(said, asha.texts())
    }

    @Test
    fun `many large messages are read in small pages, after the SOS and the text`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.rowsInPage = 50
        ravi.disconnect()
        runCurrent()
        repeat(12) { asha.chat.sendVoice(asha.room(), sound(3_000)) }
        repeat(60) { asha.say("Text $it") }
        seconds(5)
        asha.sos.start()
        seconds(5)
        server.fetched.clear()
        server.bytesPerSecond = 50_000
        ravi.connect()
        advanceTimeBy(500)
        assertEquals(1, ravi.sos.alerts.value.size)
        assertEquals("does not wait for the chat", LinkState.Connected, ravi.link())
        seconds(5)
        assertEquals(60, ravi.texts().count { it.startsWith("Text") })
        assertTrue(ravi.texts().count { it == "(voice)" } < 12)
        seconds(60)
        assertEquals(12, ravi.texts().count { it == "(voice)" })
        assertEquals(5, server.fetched.filter { it.first == Lane.Voice }.maxOf { it.second })
    }

    @Test
    fun `leaving or being removed deletes the chat`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val room = asha.room()
        asha.say("Hello")
        asha.chat.sendVoice(room, sound(50))
        seconds(1)
        meera.disconnect()
        runCurrent()
        ravi.leave()
        asha.squads.remove(asha.members().getValue("Meera"))
        meera.connect()
        seconds(5)
        for (phone in listOf(ravi, meera)) {
            assertFalse(phone.content(room).isKnown)
            assertTrue(phone.content(room).entries.isEmpty())
            assertTrue(room !in phone.chat.previews.value)
            assertTrue(phone.chat.search("hello").isEmpty())
        }
        assertEquals("their messages stay with the others", 2, asha.messages().size)
        assertEquals(
            listOf("Meera", "Ravi"),
            asha.events().filter { it.kind == EventKind.Left }.mapNotNull { it.name }.sorted(),
        )
    }

    @Test
    fun `new people are announced, but not those who were there before`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        fun List<ChatEntry.Event>.joined() = filter { it.kind == EventKind.Joined }.map { it.name }
        assertEquals(listOf("Ravi", "Meera"), asha.events().joined())
        assertEquals(listOf("Meera"), ravi.events().joined())
        assertTrue(meera.events().isEmpty())
        asha.say("Hello")
        seconds(1)
        val id = asha.message("Hello").id
        assertEquals(2, asha.chat.readBy(asha.room(), id).first().notYet.size)
    }

    @Test
    fun `the squad hears that a trek starts and ends, also if the app is closed in between`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.trekTogether()
        seconds(1)
        asha.restart()
        seconds(60)
        val trekKinds = setOf(EventKind.TrekStarted, EventKind.TrekEnded)
        fun List<ChatEntry.Event>.treks() = filter { it.kind in trekKinds }
        assertEquals(listOf(EventKind.TrekStarted to "Asha"), ravi.events().treks().map { it.kind to it.name })
        asha.squads.chooseCompany(null)
        asha.isRecording.value = false
        seconds(1)
        assertEquals(listOf(EventKind.TrekStarted, EventKind.TrekEnded), ravi.events().treks().map { it.kind })
        assertEquals(listOf(null, null), asha.events().treks().map { it.name })
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        asha.isRecording.value = true
        seconds(1)
        assertEquals("a trek alone is nobody's business", 2, ravi.events().treks().size)
    }

    @Test
    fun `the words never leave the phone in readable form`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.say("Treffpunkt Hütte")
        seconds(1)
        ravi.chat.react(ravi.room(), ravi.messages().single().id, Reaction.Heart)
        ravi.seeAll()
        seconds(12)
        val words = "Treffpunkt".encodeToByteArray().toList()
        assertTrue(server.sent.isNotEmpty())
        for (bytes in server.sent) assertFalse(bytes.toList().windowed(words.size).any { it == words })
    }

    @Test
    fun `the unsent text stays, and goes away together with sending it`() = runTest {
        val (asha, _) = squadOf(server(), "Ravi")
        asha.chat.saveDraft(asha.room(), "Half a sen")
        asha.restart()
        assertEquals("Half a sen", asha.content().draft)
        asha.say("Something else")
        assertEquals("Half a sen", asha.content().draft)
        asha.chat.saveDraft(asha.room(), "Done ")
        asha.say("Done ")
        assertEquals("", asha.content().draft)
    }

    @Test
    fun `the list shows the last message and how many are unread, and the squad moves up`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val room = asha.room()
        seconds(100)
        asha.say("One")
        asha.say("Two")
        seconds(1)
        val preview = ravi.chat.previews.value.getValue(room)
        assertEquals("Two", (preview.last as ChatEntry.Message).text())
        assertEquals(2, preview.unread)
        assertEquals(asha.message("Two").time, ravi.summary()?.lastEvent)
        assertEquals(0, asha.chat.previews.value.getValue(room).unread)
        ravi.seeAll()
        runCurrent()
        assertEquals(0, ravi.chat.previews.value.getValue(room).unread)
    }

    @Test
    fun `damaged messages change nothing and the next one still arrives`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val crypto = MessageCrypto(asha.key())
        for (type in 9..20) {
            val header = Header(1, type.toByte(), 77, 1, type, asha.now())
            val seal = MessageCrypto::class.java.methods.single { it.name.startsWith("seal") }
            server.inject(seal.invoke(crypto, header, ByteArray(30) { -1 }) as ByteArray)
        }
        asha.say("Works")
        seconds(1)
        assertEquals(listOf("Works"), ravi.texts())
        assertEquals(LinkState.Connected, ravi.link())
    }
}
