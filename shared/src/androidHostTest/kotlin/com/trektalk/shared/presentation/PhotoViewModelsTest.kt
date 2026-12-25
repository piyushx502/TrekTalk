package com.trektalk.shared.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trektalk.shared.data.chat.Chats
import com.trektalk.shared.data.chat.PhotoAlbums
import com.trektalk.shared.data.chat.PhotoSaver
import com.trektalk.shared.data.chat.PlaceFinder
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPerson
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.LeftChat
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotoToSave
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.presentation.chat.ChatViewModel
import com.trektalk.shared.presentation.chat.PlaceViewModel
import com.trektalk.shared.presentation.chat.SavePhotosViewModel
import com.trektalk.shared.presentation.chat.SavingState
import com.trektalk.shared.presentation.chat.deletedSoon
import com.trektalk.shared.presentation.chat.directionTo
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import org.junit.After

private const val NOW = 100L * 24 * 60 * 60
private const val DAY = 24 * 60 * 60L

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoViewModelsTest {
    private val viewModels = mutableListOf<ViewModel>()
    private val done = mutableListOf<String>()
    private val content = MutableStateFlow(ChatContent())
    private val toSave = mutableListOf<PhotoToSave>()
    private val saved = mutableMapOf<MessageId, String>()
    private var refused = emptyList<Int>()
    private var isInSquad = true
    private var room = Int.MAX_VALUE
    private var isSlow: CompletableDeferred<Unit>? = null

    private fun id(seq: Int) = MessageId(7, 1, seq)

    private val chats = object : Chats {
        override val previews = MutableStateFlow(emptyMap<String, ChatPreview>())
        override val leftChats = flowOf(listOf(LeftChat("left", "College friends", 2)))
        override fun content(roomId: String): Flow<ChatContent> = content
        override fun readBy(roomId: String, id: MessageId) = flowOf(ReadBy(emptyList(), emptyList()))
        override suspend fun send(roomId: String, text: String, replyTo: MessageId?) = Unit
        override suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId?) = Unit
        override suspend fun tryAgain(roomId: String, id: MessageId) = Unit
        override suspend fun react(roomId: String, id: MessageId, reaction: Reaction?) = Unit
        override suspend fun deleteForMe(roomId: String, id: MessageId) = Unit
        override suspend fun deleteForAll(roomId: String, id: MessageId) = Unit
        override suspend fun seen(roomId: String, id: MessageId) = Unit
        override suspend fun saveDraft(roomId: String, text: String) = Unit
        override suspend fun search(words: String): List<ChatHit> = emptyList()
        override suspend fun sound(roomId: String, id: MessageId): List<OpusPacket>? = null
        override suspend fun played(roomId: String, id: MessageId) = Unit

        override suspend fun sendPhotos(
            roomId: String, photos: List<OutgoingPhoto>, text: String, replyTo: MessageId?, draft: String,
        ): PhotosSent {
            done += "photos ${photos.size} '$text' ${replyTo?.seq} $draft"
            return PhotosSent(refused, isInSquad)
        }

        override suspend fun sendPlace(
            roomId: String, place: FoundPlace, text: String, replyTo: MessageId?, draft: String,
        ): PlaceSent {
            if (!isInSquad) return PlaceSent.NotInSquad
            if (place.time < NOW - 60) return PlaceSent.TooOld
            done += "place ${place.latitude} '$text' ${replyTo?.seq} $draft"
            return PlaceSent.Sent
        }

        override suspend fun photo(roomId: String, id: MessageId): ByteArray? =
            if (toSave.any { it.id == id && it.isHere }) ByteArray(3) else null

        override suspend fun loadPhoto(roomId: String, id: MessageId) {
            done += "load ${id.seq}"
        }

        override suspend fun photosToSave(roomId: String) = toSave.filter { it.id !in saved }
        override suspend fun photoSaved(roomId: String, id: MessageId, saved: String) {
            this@PhotoViewModelsTest.saved[id] = saved
        }

        override suspend fun savedPhoto(roomId: String, id: MessageId): String? = saved[id]
        override suspend fun forgetLeftChat(roomId: String) {
            done += "forget $roomId"
        }
    }

    private val albums = object : PhotoAlbums {
        override suspend fun save(album: String, jpeg: ByteArray, time: Long): String? {
            isSlow?.await()
            if (room == 0) return null
            room--
            done += "$album $time"
            return "saved $time"
        }

        override suspend fun has(saved: String) = true
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            body()
        } finally {
            viewModels.forEach { it.viewModelScope.cancel() }
        }
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun add(seq: Int, daysOld: Double, isHere: Boolean = true) {
        toSave += PhotoToSave(id(seq), NOW - (daysOld * DAY).toLong(), isHere)
    }

    private fun TestScope.saving(albums: PhotoAlbums? = this@PhotoViewModelsTest.albums) =
        SavePhotosViewModel(chats, albums, this) { NOW }.also { viewModels += it }

    // Sending

    private fun TestScope.chat() = ChatViewModel("a", chats, null, this, EmptyCoroutineContext).also { model ->
        viewModels += model
        model.viewModelScope.launch { model.state.collect {} }
    }

    private fun photos(count: Int) = List(count) { OutgoingPhoto(ByteArray(1), 4, 3, isFromGallery = true) }

    @Test
    fun `photos take the words and the answer with them, and are never more than five`() = test {
        val message = ChatEntry.Message(id(3), NOW, ChatPerson(2, "Meera"), ChatBody.Text("Where?"))
        content.value = ChatContent(listOf(message))
        val chat = chat()
        runCurrent()
        chat.reply(id(3))
        runCurrent()
        // What had no room is told, like what the chat refuses.
        assertEquals(PhotosSent(listOf(5, 6)), chat.sendPhotos(photos(7), "  ${"a".repeat(1_200)} ", "one"))
        assertEquals(PhotosSent(emptyList()), chat.sendPhotos(photos(1), "", "two"))
        assertEquals(PhotosSent(emptyList()), chat.sendPhotos(emptyList(), "nothing", "three"))
        runCurrent()
        assertEquals(listOf("photos 5 '${"a".repeat(1_000)}' 3 one", "photos 1 '' null two"), done)
        assertNull(chat.state.value.reply)
    }

    @Test
    fun `a place goes out with its words, and a tap loads a photo`() = test {
        val chat = chat()
        runCurrent()
        assertEquals(PlaceSent.Sent, chat.sendPlace(FoundPlace(18.5, 73.8, 8f, NOW), " Camp ", "one"))
        chat.loadPhoto(id(4))
        runCurrent()
        assertEquals(listOf("place 18.5 'Camp' null one", "load 4"), done)
        add(4, 0.0)
        assertEquals(3, chat.photo(id(4))?.size)
        assertNull(chat.photo(id(5)))
    }

    @Test
    fun `what the chat refuses is told, and the answer stays while nothing was sent`() = test {
        val message = ChatEntry.Message(id(3), NOW, ChatPerson(2, "Meera"), ChatBody.Text("Where?"))
        content.value = ChatContent(listOf(message))
        val chat = chat()
        runCurrent()
        chat.reply(id(3))
        runCurrent()
        assertEquals(PlaceSent.TooOld, chat.sendPlace(FoundPlace(18.5, 73.8, 8f, NOW - 61), "Camp", "one"))
        refused = listOf(0, 1)
        isInSquad = false
        assertEquals(PlaceSent.NotInSquad, chat.sendPlace(FoundPlace(18.5, 73.8, 8f, NOW), "Camp", "one"))
        assertEquals(PhotosSent(listOf(0, 1), isInSquad = false), chat.sendPhotos(photos(2), "", "two"))
        runCurrent()
        assertEquals(id(3), chat.state.value.reply?.id)
        refused = listOf(1)
        isInSquad = true
        assertEquals(PhotosSent(listOf(1, 5)), chat.sendPhotos(photos(6), "", "two"))
        runCurrent()
        assertNull(chat.state.value.reply)
    }

    // Saving

    @Test
    fun `soon is the end of tomorrow, as in the notification`() {
        val zone = TimeZone.of("Asia/Kolkata")
        // At 05:30 there, so 42.5 hours are left until then.
        assertEquals(NOW + 42 * 60 * 60 + 30 * 60 - KEEP_CHAT_SECONDS, deletedSoon(NOW, zone))
        assertEquals(deletedSoon(NOW, zone), deletedSoon(NOW + 18 * 60 * 60, zone))
    }

    @Test
    fun `a second tap on the same photo does nothing while it is being saved`() = test {
        add(1, 1.0)
        val wait = CompletableDeferred<Unit>()
        isSlow = wait
        val saving = saving()
        val results = mutableListOf<Boolean?>()
        repeat(2) { launch { results += saving.save("a", "Family", id(1), 5) } }
        runCurrent()
        assertEquals(listOf<Boolean?>(null), results)
        wait.complete(Unit)
        runCurrent()
        assertEquals(listOf(null, true), results)
        assertEquals(1, done.size)
    }

    @Test
    fun `only what is deleted soon is asked about`() = test {
        add(1, daysOld = 14.5)
        add(2, daysOld = 13.0)
        val saving = saving()
        saving.look("a", onlySoon = true)
        assertNull(saving.state.value.photos)
        runCurrent()
        assertEquals(listOf(id(1)), saving.state.value.photos?.map { it.id })
        saving.saveAll("Family")
        runCurrent()
        assertEquals(listOf("TrekTalk Family ${NOW - 14 * DAY - DAY / 2}"), done)
        assertEquals(PhotoSaver.Result(1, 0), saving.state.value.result)
        assertEquals(emptyList(), saving.state.value.photos)
        assertTrue(KEEP_CHAT_SECONDS == 15 * DAY)
    }

    @Test
    fun `it says how many had no room, and the rest can be saved later`() = test {
        repeat(3) { add(it + 1, daysOld = 1.0 + it) }
        room = 1
        val saving = saving()
        saving.look("a", onlySoon = false)
        runCurrent()
        saving.saveAll("Family")
        runCurrent()
        assertEquals(PhotoSaver.Result(1, 2), saving.state.value.result)
        assertEquals(2, saving.state.value.photos?.size)
        room = 9
        saving.saveAll("Family")
        runCurrent()
        assertEquals(PhotoSaver.Result(2, 0), saving.state.value.result)
        assertEquals(3, done.size)
    }

    @Test
    fun `a photo that cannot be loaded is not counted as saved`() = test {
        add(1, 1.0, isHere = false)
        val saving = saving()
        saving.look("a", onlySoon = false)
        saving.saveAll("Family")
        runCurrent()
        assertEquals(PhotoSaver.Result(0, 1), saving.state.value.result)
        assertEquals(listOf("load 1"), done)
    }

    @Test
    fun `a second tap saves nothing twice, and what was begun goes on after the sheet is gone`() = test {
        add(1, 1.0)
        val wait = CompletableDeferred<Unit>()
        isSlow = wait
        val saving = saving()
        saving.look("a", onlySoon = false)
        runCurrent()
        saving.saveAll("Family")
        saving.saveAll("Family")
        runCurrent()
        // The same sheet after a turn of the phone.
        saving.look("a", onlySoon = false)
        assertTrue(saving.state.value.isSaving)
        saving.close()
        assertEquals(SavingState(), saving.state.value)
        wait.complete(Unit)
        runCurrent()
        assertEquals(1, done.size)
        assertNull(saving.state.value.result)
    }

    @Test
    fun `without a gallery there is nothing to offer`() = test {
        add(1, 1.0)
        val saving = saving(albums = null)
        saving.look("a", onlySoon = false)
        runCurrent()
        assertFalse(saving.canSave)
        assertEquals(emptyList(), saving.state.value.photos)
        assertEquals(false, saving.save("a", "Family", id(1), 5))
    }

    @Test
    fun `the chat of a squad that removed this phone goes only when it is told to`() = test {
        val saving = saving()
        saving.viewModelScope.launch { saving.leftChats.collect {} }
        assertNull(saving.leftChats.value)
        runCurrent()
        assertEquals(listOf("College friends"), saving.leftChats.value?.map { it.title })
        assertTrue(done.isEmpty())
        saving.forget("left")
        runCurrent()
        assertEquals(listOf("forget left"), done)
    }

    // Looking for the place

    private val answers = ArrayDeque<PlaceFinder.Result>()
    private var asked = 0
    private var clock = NOW

    private fun place() = PlaceViewModel(
        object : PlaceFinder {
            override suspend fun find(): PlaceFinder.Result {
                asked++
                return answers.removeFirst()
            }
        },
    ) { clock }.also { viewModels += it }

    private fun found(latitude: Double, time: Long = clock) =
        PlaceFinder.Result.Found(FoundPlace(latitude, 73.8, 8f, time))

    @Test
    fun `the place stays new as long as the sheet is open`() = test {
        answers += found(1.0)
        answers += found(2.0, NOW + 40)
        val place = place()
        place.look()
        // The phone was turned.
        place.look()
        assertNull(place.found.value)
        runCurrent()
        assertEquals(found(1.0, NOW), place.found.value)
        advanceTimeBy(39_000)
        assertEquals(1, asked)
        clock = NOW + 40
        advanceTimeBy(2_000)
        assertEquals(found(2.0, NOW + 40), place.found.value)
        place.stop()
        assertNull(place.found.value)
        advanceTimeBy(500_000)
        assertEquals(2, asked)
    }

    @Test
    fun `an old place goes away while the phone looks for a new one`() = test {
        answers += found(1.0)
        answers += PlaceFinder.Result.NotFound
        answers += found(3.0)
        val place = place()
        place.look()
        runCurrent()
        place.lookAgain()
        assertNull(place.found.value)
        runCurrent()
        assertEquals(PlaceFinder.Result.NotFound, place.found.value)
        advanceTimeBy(500_000)
        assertEquals(2, asked)
        place.look()
        runCurrent()
        assertEquals(found(3.0), place.found.value)
        place.stop()
    }

    @Test
    fun `the eight directions, and none for a place next to me`() {
        fun to(latitude: Double, longitude: Double, accuracy: Float? = 8f) =
            FoundPlace(18.5, 73.8, accuracy, NOW).directionTo(latitude, longitude)
        val step = 0.01
        assertEquals(
            listOf(0, 1, 2, 3, 4, 5, 6, 7),
            listOf(
                to(18.5 + step, 73.8), to(18.5 + step, 73.8 + step), to(18.5, 73.8 + step),
                to(18.5 - step, 73.8 + step), to(18.5 - step, 73.8), to(18.5 - step, 73.8 - step),
                to(18.5, 73.8 - step), to(18.5 + step, 73.8 - step),
            ),
        )
        assertNull(to(18.5, 73.8001))
        // The own position may be wrong by more than the whole way.
        assertNull(to(18.51, 73.8, accuracy = 3_000f))
        assertEquals(2, FoundPlace(0.0, 179.999, null, NOW).directionTo(0.0, -179.999))
    }
}
