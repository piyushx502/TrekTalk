package com.trektalk.shared.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.chat.*
import com.trektalk.shared.domain.chat.*
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.presentation.chat.*
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import kotlinx.datetime.TimeZone
import org.junit.After

private const val DAY = 24 * 60 * 60L

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelsTest {
    private val viewModels = mutableListOf<ViewModel>()
    private val done = mutableListOf<String>()
    private val content = MutableStateFlow(ChatContent(isKnown = false))
    private val me = ChatPerson(1, "Asha", isMe = true)

    /** Nothing can be saved. */
    private var isFull = false
    private fun save(what: String) {
        check(!isFull) { "full" }
        done += what
    }
    private val meera = ChatPerson(2, "Meera")

    private fun id(seq: Int) = MessageId(7, 1, seq)

    private fun message(seq: Int, person: ChatPerson = meera, time: Long = 10 * DAY + seq) =
        ChatEntry.Message(id(seq), time, person, ChatBody.Text("Number $seq"))

    private val chats = object : Chats {
        override val previews = MutableStateFlow(mapOf("a" to ChatPreview("a", unread = 2)))
        override fun content(roomId: String): Flow<ChatContent> = content
        override fun readBy(roomId: String, id: MessageId) = flowOf(ReadBy(listOf(meera), emptyList()))
        override suspend fun send(roomId: String, text: String, replyTo: MessageId?) {
            save("send $text ${replyTo?.seq}")
        }

        override suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId?) = Unit
        override suspend fun tryAgain(roomId: String, id: MessageId) = Unit
        override suspend fun react(roomId: String, id: MessageId, reaction: Reaction?) = Unit
        override suspend fun deleteForMe(roomId: String, id: MessageId) = save("delete")
        override suspend fun deleteForAll(roomId: String, id: MessageId) = Unit
        override suspend fun seen(roomId: String, id: MessageId) {
            save("seen ${id.seq}")
        }

        override suspend fun saveDraft(roomId: String, text: String) {
            save("draft $text")
        }

        override suspend fun search(words: String): List<ChatHit> {
            done += "search $words"
            return listOf(ChatHit("a", message(1)))
        }

        override suspend fun sound(roomId: String, id: MessageId): List<OpusPacket>? = null
        override suspend fun played(roomId: String, id: MessageId) = Unit
    }

    private val voice = object : ChatVoice {
        override val recording = MutableStateFlow<Recording?>(null)
        override val playing = MutableStateFlow<Playing?>(null)
        override val microphoneFailed = MutableStateFlow(false)
        override val playingFailed = MutableStateFlow(false)
        var isLongEnough = true

        override fun playingFailureSeen() {
            playingFailed.value = false
        }

        override fun microphoneFailureSeen() {
            microphoneFailed.value = false
        }

        override fun start(roomId: String) {
            // Another one stays, unless its squad is gone.
            if (recording.value.let { it == null || it.roomId == "gone" }) done += "start $roomId"
            if (recording.value?.roomId == "gone") recording.value = Recording(roomId, 0, 0f, false, false)
        }

        override fun lock() {
            done += "lock"
        }

        override fun stop() {
            done += "stop"
        }

        override fun discard() {
            done += "discard"
        }

        override suspend fun send(replyTo: MessageId?): Boolean {
            done += "voice ${replyTo?.seq}"
            return isLongEnough
        }

        override fun playOrStop(roomId: String, id: MessageId) = Unit
    }

    private fun recorded(roomId: String = "a", isLocked: Boolean = false, isStopped: Boolean = false) =
        Recording(roomId, 3, 0f, isLocked, isStopped)

    private fun runModels(test: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            test()
        } finally {
            viewModels.forEach { it.viewModelScope.cancel() }
        }
    }

    @After
    fun reset() = Dispatchers.resetMain()

    private fun <T> TestScope.show(flow: Flow<T>): List<T> {
        val seen = mutableListOf<T>()
        backgroundScope.launch { flow.collect { seen += it } }
        runCurrent()
        return seen
    }

    private fun TestScope.chat(work: CoroutineScope = backgroundScope) =
        ChatViewModel("a", chats, voice, work, EmptyCoroutineContext) { TimeZone.UTC }.also {
            viewModels += it
            show(it.state)
        }

    private fun known(count: Int, firstUnread: Int? = null) = ChatContent(
        List(count) { message(it + 1) }, firstUnread?.let(::id),
        if (firstUnread == null) 0 else count - firstUnread + 1,
    )

    // The lines

    @Test
    fun `days, the new line and the first of several messages are found`() {
        val entries = listOf(
            message(1, time = 5), message(2, time = 6), message(3, me, 7), message(4, time = DAY + 1),
            message(5, time = DAY + 2), ChatEntry.Event(DAY + 3, EventKind.Joined, "Bo"),
            ChatEntry.Event(DAY + 3, EventKind.Joined, "Bo"), message(6, time = DAY + 4),
            ChatEntry.Sos(DAY + 5, "room", 7, 1, "Bo"), ChatEntry.Sos(DAY + 5, "room", 7, 2, "Bo"),
        )
        val lines = chatLines(entries, NewMark(id(5), 2), TimeZone.UTC)
        val kinds = lines.map {
            when (it) {
                ChatLine.Start -> "start"
                is ChatLine.Day -> "day"
                is ChatLine.New -> "new ${it.count}"
                is ChatLine.Event -> "event"
                is ChatLine.Sos -> "sos"
                is ChatLine.Message -> "${it.message.id.seq} ${it.isFirst}"
            }
        }
        assertEquals(
            listOf(
                "start", "day", "1 true", "2 false", "3 true", "day", "4 true", "new 2", "5 true", "event", "event",
                "6 true", "sos", "sos",
            ),
            kinds,
        )
        assertEquals(lines.size, lines.map { it.key }.toSet().size)
    }

    @Test
    fun `an identity survives as text`() {
        val id = MessageId(-5, 3, 9)
        assertEquals(id, messageIdOf(id.key()))
        for (wrong in listOf(null, "", "1.2", "a.1.2", "1.2.3.4")) assertNull(messageIdOf(wrong))
    }

    // Reading

    @Test
    fun `a message is read only when it is visible and the chat is in front`() = runModels {
        val model = chat()
        content.value = known(5, firstUnread = 3)
        runCurrent()
        model.setVisible(id(4))
        runCurrent()
        assertTrue(done.isEmpty())
        model.setOnScreen(true)
        runCurrent()
        assertEquals(listOf("seen 4"), done)
        model.setVisible(id(2))
        model.setVisible(id(4))
        runCurrent()
        assertFalse("seen 2" in done)
        model.setOnScreen(false)
        model.setVisible(id(5))
        runCurrent()
        assertFalse("seen 5" in done)
    }

    @Test
    fun `the new line stays while the chat is read, and moves after a pause`() = runModels {
        val model = chat()
        fun new() = model.state.value.lines.filterIsInstance<ChatLine.New>().singleOrNull()?.count
        model.setOnScreen(true)
        content.value = known(5, firstUnread = 3)
        runCurrent()
        assertEquals(3, new())
        content.value = known(5)
        runCurrent()
        assertEquals(3, new())
        model.setOnScreen(false)
        content.value = known(6, firstUnread = 6)
        runCurrent()
        model.setOnScreen(true)
        runCurrent()
        assertEquals(1, new())
    }

    // Writing

    @Test
    fun `sending trims, answers once and empties the draft`() = runModels {
        val model = chat()
        content.value = known(3)
        model.reply(id(2))
        runCurrent()
        assertEquals(id(2), model.state.value.reply?.id)
        model.saveDraft("Hel")
        model.send("  Hello \n")
        model.send("   ")
        model.send("Again")
        advanceTimeBy(5000)
        assertEquals(listOf("send Hello 2", "draft ", "send Again null", "draft "), done)
        done.clear()
        model.send("x".repeat(2000))
        runCurrent()
        assertEquals("send ${"x".repeat(1000)} null", done.first())
    }

    @Test
    fun `an answer to a message that was deleted meanwhile is no answer`() = runModels {
        val model = chat()
        content.value = known(3)
        model.reply(id(3))
        runCurrent()
        content.value = ChatContent(listOf(message(1), message(3).copy(body = ChatBody.Deleted)))
        runCurrent()
        assertNull(model.state.value.reply)
    }

    @Test
    fun `the draft waits for a pause, but not when the chat is left`() = runModels {
        val model = chat()
        model.saveDraft("H")
        advanceTimeBy(300)
        model.saveDraft("He")
        advanceTimeBy(300)
        assertTrue(done.isEmpty())
        advanceTimeBy(300)
        assertEquals(listOf("draft He"), done)
        model.saveDraft("Hel", isLeaving = true)
        runCurrent()
        assertEquals("draft Hel", done.last())
    }

    // Voice

    @Test
    fun `lifting the finger sends only what still records under it`() = runModels {
        val model = chat()
        val effects = show(model.effects)
        voice.recording.value = recorded()
        model.release()
        runCurrent()
        assertEquals(listOf("voice null"), done)
        for (kept in listOf(recorded(isStopped = true), recorded(isLocked = true), recorded("b"))) {
            voice.recording.value = kept
            model.release()
            runCurrent()
        }
        assertEquals(1, done.size)
        voice.recording.value = null
        model.release()
        runCurrent()
        assertEquals("discard", done.last())
        assertEquals(listOf<ChatEffect>(ChatEffect.HoldToRecord), effects)
    }

    @Test
    fun `a message that cannot be played is said once`() = runModels {
        val effects = show(chat().effects)
        voice.playingFailed.value = true
        runCurrent()
        assertEquals(listOf<ChatEffect>(ChatEffect.PlayingFailed), effects)
        assertFalse(voice.playingFailed.value)
    }

    @Test
    fun `after a microphone that failed, lifting the finger says nothing more`() = runModels {
        val model = chat()
        val effects = show(model.effects)
        model.record()
        voice.microphoneFailed.value = true
        runCurrent()
        model.release()
        runCurrent()
        assertEquals(listOf<ChatEffect>(ChatEffect.MicrophoneFailed), effects)
        assertFalse(voice.microphoneFailed.value)
    }

    @Test
    fun `a recording that waits elsewhere blocks a new one and is not touched from here`() = runModels {
        val model = chat()
        val effects = show(model.effects)
        show(model.waitingIn)
        voice.recording.value = recorded("b", isStopped = true)
        runCurrent()
        assertEquals("b", model.waitingIn.value)
        assertNull(model.recording.value)
        model.record()
        model.sendRecording()
        model.discardRecording()
        runCurrent()
        assertTrue(done.isEmpty())
        assertEquals(listOf<ChatEffect>(ChatEffect.RecordingElsewhere), effects)
        voice.recording.value = recorded("gone", isStopped = true)
        model.record()
        runCurrent()
        assertEquals(listOf("start a"), done)
        assertEquals(1, effects.size)
    }

    @Test
    fun `too short is said, and the answer is kept for the next try`() = runModels {
        val model = chat()
        val effects = show(model.effects)
        content.value = known(2)
        model.reply(id(1))
        runCurrent()
        voice.recording.value = recorded()
        voice.isLongEnough = false
        model.sendRecording()
        model.sendRecording()
        runCurrent()
        assertEquals(listOf("voice 1"), done)
        assertEquals(listOf<ChatEffect>(ChatEffect.HoldToRecord), effects)
        assertEquals(id(1), model.state.value.reply?.id)
        voice.isLongEnough = true
        model.sendRecording()
        runCurrent()
        assertNull(model.state.value.reply)
    }

    @Test
    fun `recording without a finger is locked at once`() = runModels {
        chat().record(isFree = true)
        assertEquals(listOf("start a", "lock"), done)
    }

    // The list

    @Test
    fun `the search waits for a pause and knows its words`() = runModels {
        val model = ChatListViewModel(chats, voice).also { viewModels += it }
        show(model.state)
        assertEquals(2, model.state.value.previews["a"]?.unread)
        model.search("br")
        advanceTimeBy(100)
        model.search(" bridge ")
        advanceTimeBy(300)
        assertEquals(listOf("search bridge"), done)
        assertEquals("bridge", model.state.value.found?.words)
        model.search("")
        runCurrent()
        assertNull(model.state.value.found)
        voice.recording.value = recorded("b", isStopped = true)
        runCurrent()
        assertEquals("b", model.state.value.recordingIn)
    }

    @Test
    fun `without a server nothing breaks`() = runModels {
        val model = ChatViewModel("a", null, null, backgroundScope, EmptyCoroutineContext).also { viewModels += it }
        show(model.state)
        model.send("Hello")
        model.record()
        model.release()
        model.saveDraft("a")
        runCurrent()
        assertTrue(model.state.value.isEmpty)
    }

    @Test
    fun `an older message that arrives late is read too, if the chat is in front`() = runModels {
        val model = chat()
        model.setOnScreen(true)
        content.value = known(5, firstUnread = 5)
        model.setVisible(id(5))
        runCurrent()
        assertEquals(listOf("seen 5"), done)
        content.value = known(5)
        runCurrent()
        content.value = known(5, firstUnread = 4)
        runCurrent()
        assertEquals(listOf("seen 5", "seen 5"), done)
    }

    @Test
    fun `with full storage the words come back and nothing closes the app`() = runModels {
        val model = chat()
        val effects = show(model.effects)
        model.setOnScreen(true)
        content.value = known(5, firstUnread = 3)
        model.setVisible(id(5))
        isFull = true
        model.reply(id(2))
        runCurrent()
        model.saveDraft("Hello")
        model.send("Hello ")
        model.deleteForMe(id(1))
        advanceTimeBy(5000)
        runCurrent()
        assertEquals(listOf<ChatEffect>(ChatEffect.NotSaved("Hello"), ChatEffect.NotSaved()), effects)
        assertEquals(id(2), model.state.value.reply?.id)
        assertTrue(done.isEmpty())
    }
}
