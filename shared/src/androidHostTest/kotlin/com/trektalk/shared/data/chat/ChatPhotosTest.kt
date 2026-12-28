package com.trektalk.shared.data.chat

import com.trektalk.shared.data.settings.PhotoLoading
import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.Fetched
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.ExpiringPhotos
import com.trektalk.shared.domain.chat.FoundPlace
import com.trektalk.shared.domain.chat.MAX_PHOTO_BYTES
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.PhotoState
import com.trektalk.shared.domain.chat.PhotosSent
import com.trektalk.shared.domain.chat.PlaceSent
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.SendState
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.crypto.storedMessageId
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.MessageSender
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.message.PhotoNote
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.storage.Lane
import kotlin.random.Random
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DAY = 24 * 60 * 60L

/** Photos and places between two and three simulated phones. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatPhotosTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    /** A long time in which none of these phones is connected. */
    private fun TestScope.pass(time: Long, vararg phones: Phone) {
        phones.forEach { it.active.value = false }
        seconds(time)
        phones.forEach { it.active.value = true }
        seconds(5)
    }

    /** Only the header is real. */
    private fun jpeg(number: Int, size: Int = 2_000): ByteArray {
        val header = byteArrayOf(-1, 0xD8.toByte(), -1, 0xC0.toByte(), 0, 11, 8, 3, 0xC0.toByte(), 5, 0, 1, 1, 17, 0)
        return header + Random(number).nextBytes(size - header.size)
    }

    private fun photo(number: Int, size: Int = 2_000, isFromGallery: Boolean = false) =
        OutgoingPhoto(jpeg(number, size), 1_280, 960, isFromGallery)

    private fun Phone.room() = squads.roomIds.single()
    private suspend fun Phone.messages(room: String = room()) =
        chat.content(room).first().entries.filterIsInstance<ChatEntry.Message>()

    private suspend fun Phone.bodies() = messages().map { it.body }
    private suspend fun Phone.photos() = messages().filter { it.body is ChatBody.Photo }
    private val ChatEntry.Message.photo get() = body as ChatBody.Photo
    private suspend fun Phone.states() = photos().map { it.photo.state }
    private var drafts = 0

    /** Every call is a draft of its own. */
    private fun newDraft() = "draft ${drafts++}"
    private suspend fun Phone.show(
        vararg photos: OutgoingPhoto, text: String = "", replyTo: MessageId? = null, room: String = room(),
        draft: String = newDraft(),
    ) = chat.sendPhotos(room, photos.toList(), text, replyTo, draft).refused

    private suspend fun Phone.showPlace(text: String = "", place: FoundPlace = camp, age: Long = 0) =
        chat.sendPlace(room(), place.copy(time = now() - age), text, null, newDraft())

    private suspend fun Phone.say(text: String) = chat.send(room(), text)
    private suspend fun Phone.jpegs() = photos().map { chat.photo(room(), it.id)?.toList() }
    private fun Phone.outbox() = database.messageDao().outbox(room())
    private fun FakeServer.count(type: MessageType) = stored.count { checkNotNull(it.third.message)[1] == type.code }
    private fun FakeServer.inject(message: ByteArray) = live.forEach { it.queue.trySend(message) }
    private fun sound(packets: Int, size: Int = 40) =
        List(packets) { i -> OpusPacket(ByteArray(size) { (it + i).toByte() }) }

    private val camp = FoundPlace(32.2432001, 77.1892007, 12f, 0)

    // Sending and arriving

    @Test
    fun `five photos arrive once, whole and in order, with words and reply at the first`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.say("Where are you?")
        seconds(1)
        val question = asha.messages().single().id
        val photos = List(6) { photo(it, if (it == 0) MAX_PHOTO_BYTES else 2_000) }
        val refused = asha.show(*photos.toTypedArray(), text = " Camp is here ", replyTo = question)
        assertEquals(listOf(5), refused)
        seconds(10)
        assertEquals("at most five", photos.take(5).map { it.jpeg.toList() }, ravi.jpegs())
        assertEquals(asha.photos().map { it.id }, ravi.photos().map { it.id })
        assertEquals(listOf("Camp is here", "", "", "", ""), ravi.photos().map { it.photo.text })
        assertEquals(listOf(question, null, null, null, null), ravi.photos().map { it.quote?.id })
        assertEquals(ChatBody.Photo("Camp is here", 1_280, 960, 90_000, PhotoState.Here), ravi.photos().first().body)
        assertTrue(asha.photos().all { it.state == SendState.Sent && it.photo.state == PhotoState.Here })
        assertEquals(5, server.count(MessageType.ChatPhotoData))
        assertEquals(5, server.count(MessageType.ChatPhoto))
        assertTrue("never sent live", server.messages.none { it[1] == MessageType.ChatPhotoData.code })
        assertTrue(asha.outbox().isEmpty())
        assertEquals("each is loaded once", 5, server.photosRead.size)
        assertEquals(ravi.photos().first().id, ravi.chat.search("CAMP here").single().message.id)
    }

    @Test
    fun `reply, reaction, ticks and preview work as for a text`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.show(photo(1), text = "Look")
        seconds(2)
        val id = ravi.photos().single().id
        assertEquals("Look", (ravi.chat.previews.value.getValue(ravi.room()).last as ChatEntry.Message).photo.text)
        assertEquals(1, ravi.chat.previews.value.getValue(ravi.room()).unread)
        ravi.chat.react(ravi.room(), id, Reaction.Heart)
        ravi.chat.send(ravi.room(), "Nice", id)
        ravi.chat.seen(ravi.room(), id)
        seconds(12)
        val own = asha.photos().single()
        assertEquals(Reaction.Heart, own.reactions.single().reaction)
        assertEquals(SendState.Read, own.state)
        val quoted = asha.messages().last().quote?.body as ChatBody.Photo
        assertEquals("Look" to PhotoState.Here, quoted.text to quoted.state)
    }

    @Test
    fun `a place arrives as it was, with its words, and nothing else about the phone`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        assertEquals(PlaceSent.Sent, asha.showPlace(" Camp for tonight "))
        assertEquals(PlaceSent.Sent, asha.showPlace(place = camp.copy(accuracy = null)))
        assertEquals(PlaceSent.TooOld, asha.showPlace("nowhere", camp.copy(latitude = Double.NaN)))
        seconds(2)
        val expected = listOf(
            ChatBody.Place("Camp for tonight", 32.2432001, 77.1892007, 12f),
            ChatBody.Place("", 32.2432001, 77.1892007, null),
        )
        assertEquals(expected, ravi.bodies())
        assertEquals(1, ravi.chat.search("tonight").size)
        assertEquals("counted as written", 2, server.stored.size)
        asha.chat.deleteForAll(asha.room(), asha.messages().first().id)
        seconds(1)
        assertEquals(ChatBody.Deleted, ravi.bodies().first())
        assertTrue(ravi.chat.search("tonight").isEmpty())
    }

    @Test
    fun `everything waits without signal, also when both apps are closed, and arrives once`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.loseSignal()
        runCurrent()
        asha.show(photo(1), photo(2), text = "Two")
        asha.showPlace("Here")
        assertTrue(asha.messages().all { it.state == SendState.Waiting })
        asha.restart()
        ravi.restart()
        seconds(5 * 3600)
        server.failStoreReplies = 3
        server.signal = true
        seconds(120)
        assertEquals(listOf(photo(1), photo(2)).map { it.jpeg.toList() }, ravi.jpegs())
        assertEquals(3, ravi.messages().size)
        assertTrue(asha.messages().all { it.state == SendState.Sent })
        assertEquals("a lost answer stores nothing twice", 5, server.stored.size)
        ravi.store.setSyncedUntil(ravi.room(), null)
        ravi.restart()
        seconds(10)
        assertEquals("read again from the beginning", 3, ravi.messages().size)
        assertEquals(2, server.photosRead.size)
    }

    @Test
    fun `closing the app at any moment between photo and note loses nothing and doubles nothing`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 10_000 // A photo takes 200 thousandths of a second, and its note about 15.
        val sent = mutableListOf<List<Byte>>()
        for (millis in 0L..460L step 20) {
            val photo = photo(sent.size)
            sent += photo.jpeg.toList()
            backgroundScope.launch { asha.show(photo) }
            advanceTimeBy(millis)
            runCurrent()
            asha.restart()
            seconds(150)
        }
        assertEquals(sent, asha.jpegs())
        assertEquals(sent, ravi.jpegs())
        assertTrue(asha.photos().all { it.state == SendState.Sent })
        assertTrue(asha.outbox().isEmpty())
        assertEquals(sent.size, server.count(MessageType.ChatPhoto))
        assertEquals(sent.size, server.count(MessageType.ChatPhotoData))
    }

    @Test
    fun `photos that were saved but not in the outbox yet are sent after a restart`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.active.value = false
        runCurrent()
        asha.show(photo(1), photo(2))
        // As if the app was closed right after the first step.
        asha.database.messageDao().clearOutbox(asha.room())
        asha.database.openHelper.writableDatabase.execSQL("UPDATE chat_messages SET state = 'NoKey', outboxId = NULL")
        asha.restart()
        asha.active.value = true
        seconds(10)
        assertEquals(listOf(photo(1), photo(2)).map { it.jpeg.toList() }, ravi.jpegs())
    }

    @Test
    fun `what is sent before the squad key is there goes out later, once`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        letIn(ravi, asha, asha.invite())
        // As right after joining.
        val squad = checkNotNull(ravi.squad())
        ravi.active.value = false
        runCurrent()
        ravi.store.save(squad.withoutKeys())
        ravi.restart()
        ravi.show(photo(1), text = "First")
        ravi.showPlace("Second")
        assertEquals(listOf(SendState.Waiting, SendState.Waiting), ravi.messages().map { it.state })
        ravi.active.value = true
        seconds(10)
        assertEquals(2, asha.messages().size)
        assertArrayEquals(photo(1).jpeg, asha.chat.photo(asha.room(), asha.photos().single().id))
        assertEquals(2, server.count(MessageType.ChatPhoto) + server.count(MessageType.ChatPlace))
    }

    private fun Squad.withoutKeys() = Squad(invite, phoneKeys, senderId)

    @Test
    fun `an SOS and a text leave at once while five photos wait, and while others load`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 10_000
        asha.show(*Array(5) { photo(it, 80_000) })
        advanceTimeBy(1_000)
        asha.say("Quick")
        advanceTimeBy(500)
        assertEquals(listOf(ChatBody.Text("Quick")), ravi.bodies())
        asha.sos.start()
        advanceTimeBy(500)
        assertEquals("Asha", ravi.sos.alerts.value.single().name)
        assertEquals(5, asha.outbox().count { it.type == MessageType.ChatPhotoData.code })
        asha.sos.end()
        // The second photo is on its way while Ravi loads the first.
        while (ravi.states() != listOf(PhotoState.Loading)) advanceTimeBy(100)
        ravi.sos.start()
        ravi.say("Coming")
        advanceTimeBy(500)
        assertEquals("Ravi", asha.sos.alerts.value.single { it.endedAt == null }.name)
        assertTrue(asha.messages().any { it.body == ChatBody.Text("Coming") })
        ravi.sos.end()
        seconds(200)
        assertEquals(List(5) { photo(it, 80_000).jpeg.toList() }, ravi.jpegs())
    }

    @Test
    fun `photos wait for voice messages`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 20_000
        asha.active.value = false
        runCurrent()
        asha.show(photo(1, 60_000))
        asha.chat.sendVoice(asha.room(), sound(1_000))
        asha.active.value = true
        seconds(2)
        seconds(30)
        assertEquals(2, ravi.messages().size)
        val order = server.stored.map { checkNotNull(it.third.message)[1] }
        val voiceAt = order.indexOf(MessageType.ChatVoice.code)
        assertTrue(voiceAt < order.indexOf(MessageType.ChatPhotoData.code))
    }

    @Test
    fun `a new squad key between photo and note, and while a photo waits, changes nothing`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        ravi.show(photo(1))
        seconds(5)
        ravi.active.value = false
        runCurrent()
        ravi.show(photo(2), text = "Waits")
        asha.show(photo(3))
        seconds(2)
        assertNull(asha.squads.remove(asha.members().getValue("Meera")))
        seconds(2)
        ravi.active.value = true
        seconds(40)
        for (phone in listOf(asha, ravi)) {
            assertEquals(
                listOf(1, 2, 3).map { photo(it).jpeg.toList() }.toSet(), phone.jpegs().toSet(),
            )
        }
        assertTrue(ravi.photos().filter { it.person.isMe }.all { it.state == SendState.Sent })
        assertTrue(meera.squads.roomIds.isEmpty())
        assertEquals("the note names what is really stored", 3, server.count(MessageType.ChatPhoto))
    }

    @Test
    fun `a photo that is on its way while the key changes keeps the place where it was stored`() = runTest {
        val server = server()
        val (asha, ravi, _) = squadOf(server, "Ravi", "Meera")
        server.bytesPerSecond = 2_000
        ravi.show(photo(1, 20_000))
        seconds(4)
        assertNull(asha.squads.remove(asha.members().getValue("Meera")))
        seconds(3)
        assertEquals("the new key came first", 0, server.count(MessageType.ChatPhotoData))
        assertEquals(2, checkNotNull(ravi.squad()).squadKeys.size)
        seconds(60)
        assertEquals(photo(1, 20_000).jpeg.toList(), asha.jpegs().single())
        assertEquals(SendState.Sent, ravi.photos().single().state)
    }

    // Deleting

    @Test
    fun `a photo that is taken back before its note is never heard of`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 1_000
        asha.show(photo(1), photo(2), photo(3))
        advanceTimeBy(1_000)
        val (first, second, third) = asha.photos().map { it.id }
        asha.chat.deleteForAll(asha.room(), first)
        asha.chat.deleteForMe(asha.room(), second)
        seconds(60)
        assertEquals(listOf(third), ravi.messages().map { it.id })
        assertEquals(listOf(third), asha.messages().map { it.id })
        assertEquals(1, server.count(MessageType.ChatPhoto))
        assertEquals(0, server.count(MessageType.ChatDelete))
    }

    @Test
    fun `a photo whose note may have arrived is deleted everywhere, with its picture`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        asha.show(photo(1), photo(2), text = "Oops")
        seconds(5)
        meera.active.value = false
        runCurrent()
        for (photo in asha.photos()) asha.chat.deleteForAll(asha.room(), photo.id)
        seconds(2)
        for (phone in listOf(asha, ravi)) {
            assertEquals(listOf(ChatBody.Deleted, ChatBody.Deleted), phone.bodies())
            assertEquals(0, phone.rows("chat_photos"))
            assertTrue(phone.chat.search("oops").isEmpty())
        }
        meera.active.value = true
        seconds(5)
        assertEquals(0, meera.rows("chat_photos"))
    }

    private fun Phone.rows(table: String) = database.query("SELECT COUNT(*) FROM $table", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    @Test
    fun `note, deletion and copies in any order`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.room()
        val sender = MessageSender(MessageCrypto(asha.key()), asha.store.senderId(room), session = 9)
        val time = asha.now()
        suspend fun note(number: Int): Pair<ByteArray, ByteArray> {
            val data = sender.seal(Content.ChatPhotoData(photo(number).jpeg), time)
            server.live.first().store(storedMessageId(data), data)
            val note = PhotoNote(storedMessageId(data), 1_280, 960, 2_000)
            val message = sender.seal(Content.ChatPhoto(note, "", "Asha"), time)
            val id = checkNotNull(Header.read(message)).id
            return message to sender.seal(Content.ChatDelete(id.session, id.seq), time)
        }
        asha.active.value = false
        runCurrent()
        val (kept, _) = note(1)
        val (gone, deletion) = note(2)
        val (late, lateDeletion) = note(3)
        for (message in listOf(kept, deletion, gone, kept, late, lateDeletion, late, gone)) server.inject(message)
        seconds(5)
        assertEquals(listOf(PhotoState.Here), ravi.states())
        assertEquals(2, ravi.bodies().count { it == ChatBody.Deleted })
        assertEquals(1, ravi.rows("chat_photos"))
    }

    @Test
    fun `photos are gone after 15 days on the server and on every phone, also with a wrong clock`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.clockError = 100 * DAY
        asha.show(photo(1))
        asha.showPlace("Old")
        seconds(3)
        asha.clockError = 0
        pass(15 * DAY - 3600, asha, ravi)
        assertEquals(1, ravi.photos().size)
        seconds(2 * 3600)
        for (phone in listOf(asha, ravi)) {
            assertTrue(phone.messages().isEmpty())
            assertEquals(0, phone.rows("chat_photos") + phone.rows("chat_places"))
        }
        server.cleanUp()
        assertTrue(server.stored.isEmpty())
    }

    @Test
    fun `a photo that waited for 15 days is not sent any more`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.active.value = false
        ravi.active.value = false
        runCurrent()
        asha.show(photo(1))
        asha.showPlace("")
        seconds(15 * DAY + 1200)
        assertTrue(asha.outbox().isEmpty())
        asha.active.value = true
        ravi.active.value = true
        seconds(5)
        assertTrue(ravi.messages().isEmpty())
    }

    // Limits and servers

    @Test
    fun `photos have an allowance of their own`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        repeat(9) { round -> asha.show(*Array(5) { photo(round * 5 + it, 500) }, text = "Round $round") }
        seconds(30)
        assertEquals(40, ravi.photos().size)
        assertEquals(5, asha.photos().count { it.state == SendState.WaitingForAllowance })
        asha.say("Text")
        asha.chat.sendVoice(asha.room(), sound(50))
        asha.sos.start()
        seconds(3)
        assertEquals(42, ravi.messages().size)
        assertEquals(1, ravi.sos.alerts.value.size)
        asha.sos.end()
        // The pauses between two tries grow to an hour.
        seconds(5_000)
        assertEquals(45, ravi.photos().size)
        assertTrue(asha.messages().all { it.state == SendState.Sent })
    }

    private fun FakeServer.tries(type: MessageType) = offered.count { it.first == type.code }

    @Test
    fun `without an allowance, a photo is uploaded again only after growing pauses`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        repeat(8) { round -> asha.show(*Array(5) { photo(round * 5 + it, 500) }) }
        seconds(30)
        asha.show(photo(99, 70_000))
        seconds(1)
        server.offered.clear()
        val tries = listOf(50L, 20L, 5 * 60L, 15 * 60L, 30 * 60L).map {
            seconds(it)
            server.tries(MessageType.ChatPhotoData)
        }
        assertEquals("after 1, 5 and 15 minutes", listOf(0, 1, 2, 3, 3), tries)
        assertEquals(SendState.WaitingForAllowance, asha.photos().last().state)
        seconds(1_800)
        assertEquals("within the hour after there is room", 41, ravi.photos().size)
    }

    @Test
    fun `hours without an allowance cost little, and a weak signal does not shorten the pauses`() = runTest {
        val server = server()
        val asha = creator(server)
        server.storeLimit = 0
        asha.show(photo(1, 70_000))
        asha.chat.sendVoice(asha.room(), sound(50))
        // The pauses stop growing after 81 minutes, so more hours would only repeat the last ones.
        repeat(8 * 20) {
            seconds(175)
            server.loseSignal()
            seconds(1)
            server.signal = true
            seconds(4)
        }
        val photos = server.tries(MessageType.ChatPhotoData)
        assertTrue("$photos", photos in 10..12)
        val voices = server.tries(MessageType.ChatVoice)
        assertTrue("a live talk is given up after half an hour: $voices", voices in 85..97)
    }

    @Test
    fun `opening the app and a tap on try again end the pause`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.storeLimit = 0
        asha.show(photo(1))
        seconds(3_000)
        server.offered.clear()
        asha.isVisible.value = false
        seconds(5)
        assertEquals(0, server.tries(MessageType.ChatPhotoData))
        asha.isVisible.value = true
        seconds(5)
        assertEquals(1, server.tries(MessageType.ChatPhotoData))
        seconds(60)
        assertEquals("from the beginning", 2, server.tries(MessageType.ChatPhotoData))
        server.storeLimit = Int.MAX_VALUE
        asha.chat.tryAgain(asha.room(), asha.photos().single().id)
        seconds(5)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    @Test
    fun `texts are still tried each minute`() = runTest {
        val server = server()
        val (asha, _) = squadOf(server, "Ravi")
        server.storeLimit = 0
        asha.say("Hello")
        seconds(601)
        assertTrue(server.tries(MessageType.ChatText) >= 10)
    }

    @Test
    fun `voice messages without an allowance do not hold up photos`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        repeat(61) { asha.chat.sendVoice(asha.room(), sound(1)) }
        seconds(5)
        asha.show(photo(1))
        seconds(5)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    @Test
    fun `before the server file is run, photos and places work and count as voice`() = runTest {
        val server = server()
        server.knowsPhotos = false
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.show(photo(1), text = "Old server")
        asha.showPlace("")
        seconds(5)
        assertEquals(listOf(PhotoState.Here), ravi.states())
        assertEquals(2, ravi.messages().size)
        ravi.active.value = false
        runCurrent()
        asha.show(photo(2))
        asha.chat.sendVoice(asha.room(), sound(50))
        seconds(5)
        ravi.active.value = true
        seconds(10)
        assertEquals(4, ravi.messages().size)
        assertEquals("the pictures are not messages", 4, ravi.chat.previews.value.getValue(ravi.room()).unread)
        assertEquals(LinkState.Connected, ravi.link())
        // A full allowance for voice must not stop texts.
        repeat(60) { asha.showPlace("$it") }
        seconds(5)
        assertEquals(6, asha.messages().count { it.state == SendState.WaitingForAllowance })
        asha.say("Still works")
        seconds(1)
        assertTrue(ravi.bodies().any { it == ChatBody.Text("Still works") })

        // The file is run while things wait.
        server.knowsPhotos = true
        seconds(120)
        assertTrue(asha.messages().all { it.state == SendState.Sent })
        assertEquals(65, ravi.messages().size)
    }

    @Test
    fun `photos are never read together, and an old server is never asked to leave them out`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.appSettings.setPhotoLoading(PhotoLoading.AfterTap)
        ravi.active.value = false
        runCurrent()
        asha.show(photo(1), photo(2))
        seconds(5)
        server.fetched.clear()
        // Woken by a signal, without a connection.
        ravi.restart()
        val lanes = listOf(Lane.Urgent, Lane.Written, Lane.Voice, Lane.Photo)
        assertEquals(Fetched.Everything, ravi.squads.fetchOnce(lanes))
        assertEquals(listOf(PhotoState.NotLoaded, PhotoState.NotLoaded), ravi.states())
        ravi.active.value = true
        seconds(700)
        val asked = server.fetched.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val others = listOf(asked[Lane.Voice], asked[Lane.Photo], asked[null])
        assertEquals("nothing but notes", listOf(0, null, null), others)
        assertTrue(asked.getValue(Lane.Written) >= 2)
        assertTrue(server.photosRead.isEmpty())
    }

    @Test
    fun `a refused photo can be tried again and stays the same one`() = runTest {
        val server = server()
        server.knowsChat = false
        server.knowsPhotos = false
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.show(photo(1, 90_000), text = "Big")
        seconds(5)
        val refused = asha.photos().single()
        assertEquals("too large for the oldest server", SendState.Failed, refused.state)
        server.knowsChat = true
        server.knowsPhotos = true
        seconds(60)
        twice { asha.chat.tryAgain(asha.room(), refused.id) }
        seconds(5)
        assertEquals(refused.id to SendState.Sent, asha.photos().single().let { it.id to it.state })
        assertEquals("Big", ravi.photos().single().photo.text)
        assertEquals(1, server.count(MessageType.ChatPhotoData))
    }

    /** A second tap comes before the first is done. */
    private suspend fun TestScope.twice(action: suspend () -> Unit) {
        val first = async { action() }
        action()
        first.await()
    }

    @Test
    fun `after an update, what the version before ignored is read again`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        asha.show(photo(1))
        asha.showPlace("")
        seconds(120)
        // The version before has seen them, could not use them, and went on.
        val newest = server.stored.maxOf { it.third.storedAt }
        for (lane in Lane.entries) ravi.store.setSyncedUntil(ravi.room(), lane, newest)
        ravi.settings.setText("newestType", "14")
        ravi.restart()
        ravi.active.value = true
        seconds(10)
        assertEquals(2, ravi.messages().size)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    @Test
    fun `an old place is not sent as if it were new`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        for (age in listOf(61L, 3_600L, -11L)) {
            assertEquals(PlaceSent.TooOld, asha.showPlace("Here", age = age))
        }
        for (age in listOf(60L, 0L, -10L)) {
            assertEquals(PlaceSent.Sent, asha.showPlace("Here", age = age))
        }
        val elsewhere = asha.chat.sendPlace("elsewhere", camp.copy(time = asha.now()), "Here", null, "d")
        assertEquals(PlaceSent.NotInSquad, elsewhere)
        seconds(3)
        assertEquals(3, asha.messages().size)
        assertEquals(3, ravi.messages().size)
    }

    @Test
    fun `what cannot be sent is named, and the words go with the first photo that is sent`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val noJpeg = OutgoingPhoto(Random(1).nextBytes(500), 1_280, 960, false)
        val otherSize = OutgoingPhoto(jpeg(2), 960, 1_280, false)
        val refused = asha.show(noJpeg, photo(3), otherSize, photo(4, MAX_PHOTO_BYTES + 1), photo(5), text = "Look")
        assertEquals(listOf(0, 2, 3), refused)
        assertEquals(listOf(0), asha.show(noJpeg, text = "Nothing"))
        val elsewhere = asha.chat.sendPhotos("elsewhere", listOf(photo(1), photo(2)), "", null, "d")
        assertEquals(PhotosSent(listOf(0, 1), isInSquad = false), elsewhere)
        seconds(5)
        assertEquals(listOf("Look", ""), ravi.photos().map { it.photo.text })
        assertEquals(listOf(photo(3), photo(5)).map { it.jpeg.toList() }, ravi.jpegs())
    }

    // Drafts

    @Test
    fun `the same draft is sent once, also at the same moment and after a restart`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val photos = arrayOf(photo(1), photo(2), photo(1))
        val time = asha.now()
        suspend fun place() = asha.chat.sendPlace(asha.room(), camp.copy(time = time), "Here", null, "place")
        twice { assertEquals(emptyList<Int>(), asha.show(*photos, text = "Look", draft = "one")) }
        twice { assertEquals(PlaceSent.Sent, place()) }
        asha.restart()
        seconds(100)
        assertEquals(emptyList<Int>(), asha.show(*photos, text = "Look", draft = "one"))
        assertEquals("sent, although it would be too old by now", PlaceSent.Sent, place())
        seconds(5)
        for (phone in listOf(asha, ravi)) {
            assertEquals("twice the same photo is meant so", photos.map { it.jpeg.toList() }, phone.jpegs())
            assertEquals(listOf("Look", "", ""), phone.photos().map { it.photo.text })
            assertEquals(4, phone.messages().size)
        }
        asha.show(photo(1), draft = "two")
        seconds(5)
        assertEquals("another draft is another message", 4, ravi.photos().size)
    }

    @Test
    fun `the server cannot see that two drafts or two squads got the same photo`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val first = asha.room()
        val second = secondSquad(asha, ravi)
        for (room in listOf(first, first, second)) asha.show(photo(1), room = room)
        seconds(10)
        assertEquals(3, ravi.messages(first).size + ravi.messages(second).size)
        val notes = server.stored.mapNotNull { it.third.message }.filter { it[1] == MessageType.ChatPhoto.code }
            .map { checkNotNull(Header.read(it)).id }
        assertEquals(3, notes.size)
        assertEquals(3, notes.map { it.session }.toSet().size)
        assertEquals(3, notes.map { it.seq and 0x0FFF_FFFF }.toSet().size)
    }

    @Test
    fun `a draft that was saved, but was not in the outbox when the app was closed, is sent once`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.active.value = false
        runCurrent()
        asha.show(photo(1), photo(2), draft = "one")
        asha.database.messageDao().clearOutbox(asha.room())
        asha.database.openHelper.writableDatabase.execSQL("UPDATE chat_messages SET state = 'NoKey', outboxId = NULL")
        asha.restart()
        asha.show(photo(1), photo(2), draft = "one")
        asha.active.value = true
        seconds(10)
        assertEquals(listOf(photo(1), photo(2)).map { it.jpeg.toList() }, ravi.jpegs())
    }

    @Test
    fun `a refused photo of a draft can be replaced, and the words are not repeated`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.say("Where?")
        seconds(1)
        val question = asha.messages().single().id
        val bad = OutgoingPhoto(Random(1).nextBytes(500), 1_280, 960, false)
        suspend fun send(vararg photos: OutgoingPhoto) =
            asha.show(*photos, text = "Look", replyTo = question, draft = "d")
        assertEquals(listOf(0), send(bad))
        assertTrue(asha.photos().isEmpty())
        assertEquals(listOf(1), send(photo(1), bad, photo(2)))
        // Once with only the new one, and once with all of them.
        assertEquals(emptyList<Int>(), send(photo(3)))
        assertEquals(emptyList<Int>(), send(photo(1), photo(3), photo(2), photo(4)))
        seconds(5)
        assertEquals(listOf(1, 2, 3, 4).map { photo(it).jpeg.toList() }, ravi.jpegs())
        assertEquals(listOf("Look", "", "", ""), ravi.photos().map { it.photo.text })
        assertEquals(listOf(question, null, null, null), ravi.photos().map { it.quote?.id })
    }

    // Loading

    @Test
    fun `bytes that are no JPEG of the announced size are not taken as a photo`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val sender = MessageSender(MessageCrypto(asha.key()), asha.store.senderId(asha.room()), session = 9)
        val photos = listOf(Random(1).nextBytes(500) to 1_280, jpeg(2, 500) to 1_279, jpeg(3, 500) to 1_280)
        for ((bytes, width) in photos) {
            val data = sender.seal(Content.ChatPhotoData(bytes), asha.now())
            server.live.first().store(storedMessageId(data), data)
            val note = PhotoNote(storedMessageId(data), width, 960, 500)
            server.inject(sender.seal(Content.ChatPhoto(note, "", "Asha"), asha.now()))
        }
        seconds(10)
        assertEquals(listOf(PhotoState.Gone, PhotoState.Gone, PhotoState.Here), ravi.states())
    }

    @Test
    fun `photos do not load by themselves while the phone is not connected`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        seconds(5)
        asha.show(photo(1))
        seconds(5)
        // Woken by a notification.
        ravi.squads.fetchOnce(listOf(Lane.Urgent, Lane.Written))
        seconds(5)
        assertEquals(listOf(PhotoState.NotLoaded), ravi.states())
        assertTrue(server.photosRead.isEmpty())
        ravi.active.value = true
        seconds(5)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    /** Asha and Ravi share two squads. Returns the room of the second. */
    private suspend fun TestScope.secondSquad(asha: Phone, ravi: Phone): String {
        val room = checkNotNull(asha.squads.create("Second", 1).roomId)
        letIn(ravi, asha, asha.inSquad(room).invite)
        return room
    }

    @Test
    fun `photos in all squads stop while missed SOS messages are read in one`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val first = asha.room()
        val second = secondSquad(asha, ravi)
        server.bytesPerSecond = 5_000
        asha.show(photo(1, 80_000), photo(2, 80_000), room = first)
        while (!server.movesPhoto(ravi.server) || !server.movesPhoto(asha.server)) advanceTimeBy(100)
        server.urgentDelayMillis = 3_000
        // Only the connection of the second squad breaks off, on both phones.
        server.live.filter { it.roomId() == second }.forEach { it.queue.close() }
        var looked = 0
        repeat(80) {
            advanceTimeBy(100)
            if (ravi.inSquad(second).link == LinkState.Connected) return@repeat
            for (phone in listOf(asha, ravi)) {
                if (!server.isReadingUrgent(phone.server)) continue
                looked++
                assertFalse(phone.userName, server.movesPhoto(phone.server))
            }
        }
        assertTrue("$looked", looked > 20)
        seconds(120)
        assertEquals(listOf(PhotoState.Here, PhotoState.Here), ravi.messages(first).map { it.photo.state })
    }

    @Test
    fun `the look for an SOS each minute does not keep a photo from ever arriving`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 500
        server.urgentDelayMillis = 2_000
        asha.show(photo(1, 80_000))
        // 160 seconds for each way.
        seconds(400)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    @Test
    fun `photos load once all connected squads have caught up, and a lost one does not count`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val first = asha.room()
        val second = secondSquad(asha, ravi)
        ravi.active.value = false
        runCurrent()
        asha.show(photo(1), room = first)
        repeat(30) { asha.chat.send(second, "Text $it") }
        seconds(5)
        server.bytesPerSecond = 1_000
        ravi.active.value = true
        while (server.photosRead.isEmpty() && !server.movesPhoto(ravi.server)) advanceTimeBy(100)
        assertEquals("the texts of the other squad came first", 30, ravi.messages(second).size)
        seconds(20)

        server.broken += second
        ravi.restart()
        asha.show(photo(2), room = first)
        seconds(60)
        assertEquals(listOf(PhotoState.Here, PhotoState.Here), ravi.messages(first).map { it.photo.state })
    }

    @Test
    fun `a squad whose missed SOS cannot be read does not keep photos of others from arriving`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val first = asha.room()
        val second = secondSquad(asha, ravi)
        server.brokenLane = second to Lane.Urgent
        server.urgentDelayMillis = 4_000
        server.live.filter { it.roomId() == second }.forEach { it.queue.close() }
        seconds(5)
        server.bytesPerSecond = 5_000
        val before = server.attempts.size
        asha.show(photo(1, 80_000), room = first)
        seconds(600)
        assertEquals(listOf(PhotoState.Here), ravi.messages(first).map { it.photo.state })
        assertTrue("it does not connect each second", server.attempts.size - before < 200)

        // Within the longest pause after it works again.
        server.brokenLane = null
        server.urgentDelayMillis = 0
        seconds(21)
        assertEquals(LinkState.Connected, asha.inSquad(second).link)
        assertEquals(LinkState.Connected, ravi.inSquad(second).link)
    }

    @Test
    fun `an SOS leaves a squad whose missed messages cannot be read within the longest pause`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.active.value = false
        runCurrent()
        server.brokenLane = asha.room() to Lane.Urgent
        server.urgentDelayMillis = 1_000
        // Only Asha connects anew.
        asha.active.value = true
        seconds(300)
        asha.sos.start()
        seconds(18)
        assertEquals("Asha", ravi.sos.alerts.value.single().name)
    }

    @Test
    fun `a squad whose voice messages cannot be read holds up photos only for a few minutes`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val first = asha.room()
        val second = secondSquad(asha, ravi)
        server.brokenLane = second to Lane.Voice
        ravi.restart()
        seconds(5)
        asha.show(photo(1), room = first)
        asha.show(photo(2), room = second)
        seconds(20)
        assertTrue(server.photosRead.isEmpty())
        seconds(160)
        for (room in listOf(first, second)) {
            assertEquals(listOf(PhotoState.Here), ravi.messages(room).map { it.photo.state })
        }
    }

    @Test
    fun `after a tap on try again and after opening the app, voice goes before photos`() = runTest {
        val server = server()
        val (asha, _) = squadOf(server, "Ravi")
        for (opens in listOf(true, false)) {
            server.bytesPerSecond = null
            server.storeLimit = 0
            asha.chat.sendVoice(asha.room(), sound(1_000))
            asha.show(photo(1, 60_000))
            seconds(400)
            server.storeLimit = Int.MAX_VALUE
            server.bytesPerSecond = 20_000
            server.offered.clear()
            if (opens) {
                asha.isVisible.value = false
                runCurrent()
                asha.isVisible.value = true
            } else {
                asha.chat.tryAgain(asha.room(), asha.photos().last().id)
            }
            advanceTimeBy(500)
            assertFalse(server.movesPhoto(asha.server))
            assertEquals(listOf(MessageType.ChatVoice.code), server.offered.map { it.first })
            seconds(20)
            assertTrue(asha.messages().all { it.state == SendState.Sent })
        }
    }

    @Test
    fun `photos do not wait for a voice message that was refused and then deleted`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.storeLimit = 0
        asha.chat.sendVoice(asha.room(), sound(50))
        seconds(5)
        asha.chat.deleteForAll(asha.room(), asha.messages().single().id)
        seconds(400)
        server.storeLimit = Int.MAX_VALUE
        asha.isVisible.value = false
        runCurrent()
        asha.isVisible.value = true
        asha.show(photo(1))
        seconds(10)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    @Test
    fun `photos stop while a live talk is sent and while it arrives`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.trekTogether()
        server.bytesPerSecond = 5_000
        asha.show(photo(1, 80_000), photo(2, 80_000))
        while (!server.movesPhoto(ravi.server) || !server.movesPhoto(asha.server)) advanceTimeBy(100)
        asha.voice.startTalking()
        advanceTimeBy(1_000)
        repeat(50) {
            advanceTimeBy(100)
            assertFalse(server.movesPhoto(asha.server) || server.movesPhoto(ravi.server))
        }
        asha.voice.stopTalking()
        seconds(120)
        assertEquals(asha.microphone.spoken, ravi.loudspeaker.heard)
        assertEquals(listOf(PhotoState.Here, PhotoState.Here), ravi.states())
    }

    @Test
    fun `a new squad key that is made while a photo loads is always announced`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        asha.appSettings.setPhotoLoading(PhotoLoading.OnlyWifi)
        asha.isFree.value = false
        ravi.show(photo(1))
        seconds(5)
        // The server does not have the photo, so Asha asks for the squad, in which a new key is due after Meera left.
        server.stored.removeAll { checkNotNull(it.third.message)[1] == MessageType.ChatPhotoData.code }
        meera.leave()
        runCurrent()
        var isRenewing = false
        server.beforeChange = {
            isRenewing = true
            delay(1_000)
        }
        val before = asha.key().toList()
        asha.isFree.value = true
        runCurrent()
        assertTrue(isRenewing)
        asha.isFree.value = false
        seconds(2)
        assertTrue(asha.key().toList() != before)
        assertArrayEquals("Ravi heard of it at once", asha.key(), ravi.key())
    }

    @Test
    fun `the newest photo loads first, and only one at a time`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        repeat(4) {
            asha.show(photo(it, 20_000))
            seconds(2)
        }
        server.bytesPerSecond = 10_000
        ravi.active.value = true
        val seen = mutableListOf<List<PhotoState>>()
        repeat(120) {
            advanceTimeBy(100)
            seen += ravi.states()
        }
        assertTrue(seen.all { states -> states.count { it == PhotoState.Loading } <= 1 })
        val steps = seen.map { states -> states.map { it == PhotoState.Here } }.distinct().filter { it.isNotEmpty() }
        assertEquals(List(5) { here -> List(4) { it >= 4 - here } }, steps.filter { it.size == 4 })
    }

    @Test
    fun `the three settings, and a change from Wi-Fi to mobile data in the middle`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.appSettings.setPhotoLoading(PhotoLoading.OnlyWifi)
        server.bytesPerSecond = 10_000
        asha.show(photo(1, 20_000))
        while (ravi.states() != listOf(PhotoState.Loading)) advanceTimeBy(100)
        ravi.isFree.value = false
        runCurrent()
        assertEquals("stops in the middle", listOf(PhotoState.NotLoaded), ravi.states())
        seconds(120)
        assertEquals(listOf(PhotoState.NotLoaded), ravi.states())
        ravi.isFree.value = true
        seconds(5)
        assertEquals(listOf(PhotoState.Here), ravi.states())

        ravi.appSettings.setPhotoLoading(PhotoLoading.AfterTap)
        asha.show(photo(2, 20_000))
        asha.showPlace("Always loads")
        seconds(60)
        assertEquals(listOf(PhotoState.Here, PhotoState.NotLoaded), ravi.states())
        assertEquals(3, ravi.messages().size)
        ravi.chat.loadPhoto(ravi.room(), ravi.photos().last().id)
        assertEquals(listOf(PhotoState.Here, PhotoState.Here), ravi.states())

        ravi.isFree.value = false
        asha.show(photo(3, 20_000))
        seconds(20)
        ravi.appSettings.setPhotoLoading(PhotoLoading.Always)
        seconds(5)
        assertEquals("also on mobile data", PhotoState.Here, ravi.states().last())
    }

    @Test
    fun `a tapped photo goes before those that load by themselves`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        repeat(3) {
            asha.show(photo(it, 50_000))
            seconds(2)
        }
        server.bytesPerSecond = 10_000
        ravi.active.value = true
        while (PhotoState.Loading !in ravi.states()) advanceTimeBy(100)
        val oldest = ravi.photos().first().id
        val tapped = backgroundScope.launch { ravi.chat.loadPhoto(ravi.room(), oldest) }
        advanceTimeBy(5_200)
        assertTrue(tapped.isCompleted)
        assertEquals(PhotoState.Here, ravi.states().first())
        seconds(30)
        assertEquals(List(3) { PhotoState.Here }, ravi.states())
    }

    @Test
    fun `without signal a photo is only not loaded, and comes by itself later`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.bytesPerSecond = 10_000
        asha.show(photo(1, 50_000))
        while (ravi.states() != listOf(PhotoState.Loading)) advanceTimeBy(100)
        server.loseSignal()
        seconds(300)
        assertEquals(listOf(PhotoState.NotLoaded), ravi.states())
        ravi.chat.loadPhoto(ravi.room(), ravi.photos().single().id)
        assertEquals("a tap fails too", listOf(PhotoState.NotLoaded), ravi.states())
        ravi.restart()
        server.signal = true
        seconds(60)
        assertEquals(listOf(PhotoState.Here), ravi.states())
    }

    @Test
    fun `one photo that the server cannot give does not hold up the others`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        asha.show(photo(1), photo(2), photo(3))
        seconds(5)
        val newest = server.stored.last { checkNotNull(it.third.message)[1] == MessageType.ChatPhotoData.code }.second
        server.brokenPhotos += newest
        ravi.active.value = true
        seconds(60)
        assertEquals(1, ravi.states().count { it != PhotoState.Here })
        server.brokenPhotos.clear()
        seconds(120)
        assertEquals(List(3) { PhotoState.Here }, ravi.states())
    }

    @Test
    fun `a photo that is not on the server any more is gone`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.appSettings.setPhotoLoading(PhotoLoading.AfterTap)
        asha.show(photo(1))
        seconds(5)
        server.stored.removeAll { checkNotNull(it.third.message)[1] == MessageType.ChatPhotoData.code }
        val id = ravi.photos().single().id
        ravi.chat.loadPhoto(ravi.room(), id)
        assertEquals(listOf(PhotoState.Gone), ravi.states())
        assertTrue("nothing to save", ravi.chat.photosToSave(ravi.room()).isEmpty())
        ravi.restart()
        assertEquals(listOf(PhotoState.Gone), ravi.states())
    }

    @Test
    fun `only the right photo of the right sender is accepted`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        val room = asha.room()
        val key = MessageCrypto(asha.key())
        val fromAsha = MessageSender(key, asha.store.senderId(room), session = 9)
        val fromMeera = MessageSender(key, meera.store.senderId(room), session = 8)
        val line = server.live.first()
        val time = asha.now()
        val real = fromAsha.seal(Content.ChatPhotoData(photo(1).jpeg), time)
        val text = fromAsha.seal(Content.ChatText("x", "Asha"), time)
        val strange = MessageSender(MessageCrypto(ByteArray(16)), asha.store.senderId(room), 7)
            .seal(Content.ChatPhotoData(photo(2).jpeg), time)
        for (message in listOf(real, text, strange)) line.store(storedMessageId(message), message)
        val wrongPlace = "00000000-0000-4000-8000-000000000001"
        line.store(wrongPlace, fromAsha.seal(Content.ChatPhotoData(photo(3).jpeg), time))
        fun note(id: String, bytes: Int = 2_000) = Content.ChatPhoto(PhotoNote(id, 1_280, 960, bytes), "", "x")
        val wrong = listOf(
            fromMeera.seal(note(storedMessageId(real)), time), fromAsha.seal(note(storedMessageId(text)), time),
            fromAsha.seal(note(storedMessageId(strange)), time), fromAsha.seal(note(wrongPlace), time),
            fromAsha.seal(note(storedMessageId(real), bytes = 1_999), time),
        )
        for (message in wrong) server.inject(message)
        seconds(30)
        assertEquals(List(5) { PhotoState.Gone }, ravi.states())
        server.inject(fromAsha.seal(note(storedMessageId(real)), time))
        seconds(5)
        assertEquals(1, ravi.states().count { it == PhotoState.Here })
        assertEquals(LinkState.Connected, ravi.link())
    }

    // Saving

    @Test
    fun `what can be saved, and what is deleted soon`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val room = asha.room()
        ravi.appSettings.setPhotoLoading(PhotoLoading.AfterTap)
        asha.show(photo(1, isFromGallery = true), photo(2))
        seconds(5)
        val (gallery, camera) = asha.photos().map { it.id }
        assertEquals(listOf(camera), asha.chat.photosToSave(room).map { it.id })
        assertEquals(listOf(gallery, camera), ravi.chat.photosToSave(room).map { it.id })
        assertTrue(ravi.chat.photosToSave(room).none { it.isHere })
        assertTrue(asha.chat.photosToSave(room).all { it.isHere })
        assertTrue(ravi.chat.expiringPhotos.first().isEmpty())
        pass(14 * DAY, asha, ravi)
        val expiring = ravi.chat.expiringPhotos.first().single()
        assertEquals(ExpiringPhotos(room, 2, ravi.photos().first().time + 15 * DAY, today = 0), expiring)
        assertEquals(1, asha.chat.expiringPhotos.first().single().count)

        ravi.chat.photoSaved(room, gallery, "content://1")
        assertEquals("content://1", ravi.chat.savedPhoto(room, gallery))
        assertNull(ravi.chat.savedPhoto(room, camera))
        ravi.restart()
        assertEquals(1, ravi.chat.expiringPhotos.first().single().count)
        assertEquals(listOf(camera), ravi.chat.photosToSave(room).map { it.id })
        asha.chat.deleteForMe(room, camera)
        assertTrue(asha.chat.expiringPhotos.first().isEmpty())
    }

    @Test
    fun `it is counted how many photos are deleted today already`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.show(photo(1))
        asha.active.value = false
        ravi.active.value = false
        seconds(DAY)
        asha.show(photo(2), photo(3), photo(4))
        // One hour before the first is deleted.
        seconds(14 * DAY - 3_600)
        assertEquals(4 to 1, asha.chat.expiringPhotos.first().single().run { count to today })
    }

    /** START is a Friday, 15 January 2027 at 8:00 in UTC. */
    @Test
    fun `photos that are deleted tomorrow evening are announced from midnight on`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.zone = TimeZone.of("Asia/Kolkata")
        asha.restart()
        val time = asha.now()
        asha.show(photo(1))
        seconds(5)
        // Deleted on 30 January at about 13:30 in India, so the day before begins 37.5 hours earlier.
        val deleteAt = time + 15 * DAY
        val zone = asha.zone
        val yesterday = LocalDate(2027, 1, 29).atStartOfDayIn(zone).epochSeconds
        assertEquals(LocalDate(2027, 1, 30), Instant.fromEpochSeconds(deleteAt).toLocalDateTime(zone).date)
        val seen = mutableListOf<Pair<Long, Int>>()
        asha.active.value = false
        ravi.active.value = false
        seconds(yesterday - asha.now() - 3_000)
        backgroundScope.launch { asha.chat.expiringPhotos.collect { seen += asha.now() to it.size } }
        seconds(2_999)
        assertEquals("not a second too early", listOf(0), seen.map { it.second })
        seconds(2)
        assertEquals("at midnight, not up to ten minutes later", yesterday to 1, seen.last())
        seconds(deleteAt - asha.now() + 700)
        assertEquals("deleted", 0, seen.last().second)
    }

    @Test
    fun `a day of 23 or 25 hours is a day`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val zone = TimeZone.of("Europe/Berlin")
        asha.zone = zone
        asha.active.value = false
        ravi.active.value = false
        fun start(year: Int, month: Int, day: Int) = LocalDate(year, month, day).atStartOfDayIn(zone).epochSeconds

        // Waiting for months would take too long.
        fun jumpTo(time: Long) {
            asha.clockError += time - asha.now()
        }
        suspend fun count() = asha.chat.expiringPhotos.first().sumOf { it.count }
        suspend fun today() = asha.chat.expiringPhotos.first().sumOf { it.today }
        // The clocks change in the night to 28 March and to 31 October 2027. The photo is deleted in the last or first
        // hour of the day around the end of that day.
        for ((day, month, hours) in listOf(Triple(28, 3, 23L), Triple(31, 10, 25L))) {
            val endOfDay = start(2027, month, day) + hours * 3600
            val next = Instant.fromEpochSeconds(endOfDay).toLocalDateTime(zone)
            assertEquals(0 to 0, next.hour to next.minute)
            jumpTo(endOfDay - 1800 - 15 * DAY)
            asha.show(photo(1)) // Deleted half an hour before the end of that day.
            jumpTo(endOfDay + 1800 - 15 * DAY)
            asha.show(photo(2)) // And half an hour after it.
            jumpTo(start(2027, month, day - 1) - 1)
            assertEquals(0, count())
            jumpTo(start(2027, month, day - 1))
            assertEquals("the day before", 1 to 0, count() to today())
            jumpTo(start(2027, month, day))
            assertEquals("on the day itself", 2 to 1, count() to today())
        }
    }

    @Test
    fun `after being removed, a chat with unsaved photos stays until the user has chosen`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        val room = asha.room()
        asha.show(photo(1), text = "View")
        ravi.say("Nice")
        seconds(5)
        meera.active.value = false
        runCurrent()
        meera.say("Never sent")
        meera.chat.saveDraft(room, "Half")
        assertNull(asha.squads.remove(asha.members().getValue("Meera")))
        meera.active.value = true
        seconds(5)
        repeat(2) {
            assertTrue(meera.squads.roomIds.isEmpty())
            val left = meera.chat.leftChats.first().single()
            assertEquals(Triple(room, "Friends", 1), left.run { Triple(roomId, title, photos) })
            val content = meera.chat.content(room).first()
            assertTrue(content.isKnown)
            assertEquals(0 to "", content.unread to content.draft)
            assertEquals(3, content.entries.filterIsInstance<ChatEntry.Message>().size)
            val names = meera.messages(room).map { it.person.name }
            assertEquals(setOf("Asha", "Ravi", "Meera"), names.toSet())
            assertArrayEquals(photo(1).jpeg, meera.chat.photo(room, meera.chat.photosToSave(room).single().id))
            assertTrue(room !in meera.chat.previews.value)
            assertTrue(meera.database.chatDao().observeUnread().first().isEmpty())
            meera.chat.seen(room, meera.messages(room).last().id)
            meera.chat.send(room, "Hello?")
            meera.show(photo(9), room = room)
            meera.restart()
            seconds(30)
        }
        meera.chat.forgetLeftChat(room)
        assertTrue(meera.chat.leftChats.first().isEmpty())
        assertFalse(meera.chat.content(room).first().isKnown)
        assertEquals(0, meera.rows("chat_photos") + meera.rows("chat_messages") + meera.rows("chat_rooms"))
    }

    /** Ravi has one photo here, one that was not loaded, and three messages of their own that wait. */
    private suspend fun TestScope.halfDone(asha: Phone, ravi: Phone) {
        asha.show(photo(1))
        seconds(5)
        ravi.appSettings.setPhotoLoading(PhotoLoading.AfterTap)
        runCurrent()
        asha.show(photo(2))
        seconds(5)
        ravi.active.value = false
        runCurrent()
        ravi.show(photo(3))
        ravi.say("Waiting")
        ravi.showPlace("Waiting too")
    }

    private suspend fun Phone.looks(room: String) = messages(room).map { message ->
        (message.body as? ChatBody.Photo)?.state to message.state.takeIf { message.person.isMe }
    }

    private val hopeless = listOf(
        PhotoState.Here to null, PhotoState.Gone to null, PhotoState.Here to SendState.Failed,
        null to SendState.Failed, null to SendState.Failed,
    )

    @Test
    fun `in a left chat nothing loads or waits, and joining again brings it back`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val room = asha.room()
        val invite = asha.invite()
        halfDone(asha, ravi)
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        ravi.active.value = true
        seconds(10)
        assertTrue(ravi.squads.roomIds.isEmpty())
        assertEquals(hopeless.toSet(), ravi.looks(room).toSet())
        val missing = ravi.messages(room).single { (it.body as? ChatBody.Photo)?.state == PhotoState.Gone }.id
        ravi.chat.loadPhoto(room, missing)
        ravi.chat.tryAgain(room, ravi.messages(room).last { it.person.isMe }.id)
        ravi.restart()
        seconds(5)
        assertEquals(hopeless.toSet(), ravi.looks(room).toSet())
        assertEquals("only those that can be saved", 2, ravi.chat.photosToSave(room).size)

        letIn(ravi, asha, invite)
        assertTrue(PhotoState.Gone to null !in ravi.looks(room))
        for (message in ravi.messages(room).filter { it.state == SendState.Failed }) {
            ravi.chat.tryAgain(room, message.id)
        }
        seconds(10)
        assertTrue(ravi.messages(room).filter { it.person.isMe }.all { it.state == SendState.Sent })
        assertEquals(5, asha.messages(room).size)
    }

    @Test
    fun `in the chat of a deleted squad nothing loads or waits`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.room()
        halfDone(asha, ravi)
        server.rooms.clear()
        ravi.active.value = true
        seconds(10)
        assertEquals(LinkState.SquadGone, ravi.link())
        assertEquals(hopeless.toSet(), ravi.looks(room).toSet())
        assertEquals(listOf(0), ravi.show(photo(4)))
        assertEquals(PlaceSent.NotInSquad, ravi.showPlace())
        assertEquals("only those that can be saved", 2, ravi.chat.photosToSave(room).size)
    }

    @Test
    fun `a left chat with photos that are deleted soon is among the expiring ones`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val room = asha.room()
        halfDone(asha, ravi)
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        ravi.active.value = true
        seconds(10)
        asha.active.value = false
        seconds(14 * DAY)
        val expiring = ravi.chat.expiringPhotos.first().single()
        assertEquals(room to 2, expiring.roomId to expiring.count)
    }

    @Test
    fun `a chat without unsaved photos is deleted at once, also when the user leaves`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val room = asha.room()
        meera.appSettings.setPhotoLoading(PhotoLoading.AfterTap)
        asha.show(photo(1))
        seconds(5)
        ravi.leave()
        assertNull(asha.squads.remove(asha.members().getValue("Meera")))
        seconds(40)
        for (phone in listOf(ravi, meera)) {
            assertTrue(phone.squads.roomIds.isEmpty())
            assertTrue(phone.chat.leftChats.first().isEmpty())
            assertFalse(phone.chat.content(room).first().isKnown)
            assertEquals(0, phone.rows("chat_photos"))
        }
    }

    @Test
    fun `joining the squad again before choosing keeps the chat, and it works as before`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val room = asha.room()
        val invite = asha.invite()
        asha.show(photo(1))
        seconds(5)
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        seconds(5)
        assertEquals(1, ravi.chat.leftChats.first().size)
        letIn(ravi, asha, invite)
        assertTrue(ravi.chat.leftChats.first().isEmpty())
        // A choice that comes too late.
        ravi.chat.forgetLeftChat(room)
        ravi.restart()
        seconds(5)
        asha.show(photo(2))
        ravi.say("Back")
        seconds(5)
        assertEquals(listOf(photo(1), photo(2)).map { it.jpeg.toList() }, ravi.jpegs())
        assertEquals(listOf(PhotoState.Here, PhotoState.Here), ravi.states())
        assertTrue(asha.messages().any { it.body == ChatBody.Text("Back") })
        val events = ravi.chat.content(room).first().entries.filterIsInstance<ChatEntry.Event>()
        assertTrue("the others were there before", events.isEmpty())
        assertNotNull(ravi.chat.previews.value[room])
    }

    @Test
    fun `the chat of a lost squad is deleted after 15 days without a choice`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.show(photo(1))
        seconds(5)
        asha.squads.remove(asha.members().getValue("Ravi"))
        seconds(5)
        assertEquals(1, ravi.chat.leftChats.first().size)
        asha.active.value = false
        seconds(14 * DAY + 3600)
        assertEquals(1, ravi.chat.expiringPhotos.first().single().count)
        seconds(DAY)
        assertTrue(ravi.chat.leftChats.first().isEmpty())
        assertEquals(0, ravi.rows("chat_rooms"))
    }

    @Test
    fun `photos and words never leave the phone in readable form`() = runTest {
        val server = server()
        val (asha, _) = squadOf(server, "Ravi")
        asha.show(photo(1), text = "Treffpunkt")
        asha.showPlace("Treffpunkt")
        seconds(5)
        val secrets = listOf("Treffpunkt".encodeToByteArray().toList(), photo(1).jpeg.takeLast(12))
        for (bytes in server.sent) {
            for (secret in secrets) assertFalse(bytes.toList().windowed(secret.size).any { it == secret })
        }
    }
}
