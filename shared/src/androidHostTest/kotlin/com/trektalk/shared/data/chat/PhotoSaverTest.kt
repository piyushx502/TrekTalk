package com.trektalk.shared.data.chat

import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.chat.ChatHit
import com.trektalk.shared.domain.chat.ChatPreview
import com.trektalk.shared.domain.chat.PhotoToSave
import com.trektalk.shared.domain.chat.Reaction
import com.trektalk.shared.domain.chat.ReadBy
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSaverTest {
    private fun id(number: Int) = MessageId(1, 1, number)

    /** Every photo was sent at the second of its number. */
    private class FakeChats(
        val here: MutableMap<MessageId, ByteArray>, val onServer: Map<MessageId, ByteArray>,
    ) : Chats {
        val saved = mutableMapOf<MessageId, String>()
        var reads = 0
        override val previews = MutableStateFlow(emptyMap<String, ChatPreview>())
        override fun content(roomId: String) = emptyFlow<ChatContent>()
        override fun readBy(roomId: String, id: MessageId) = emptyFlow<ReadBy>()
        override suspend fun send(roomId: String, text: String, replyTo: MessageId?) = Unit
        override suspend fun sendVoice(roomId: String, packets: List<OpusPacket>, replyTo: MessageId?) = Unit
        override suspend fun tryAgain(roomId: String, id: MessageId) = Unit
        override suspend fun react(roomId: String, id: MessageId, reaction: Reaction?) = Unit
        override suspend fun deleteForMe(roomId: String, id: MessageId) = Unit
        override suspend fun deleteForAll(roomId: String, id: MessageId) = Unit
        override suspend fun seen(roomId: String, id: MessageId) = Unit
        override suspend fun saveDraft(roomId: String, text: String) = Unit
        override suspend fun search(words: String) = emptyList<ChatHit>()
        override suspend fun sound(roomId: String, id: MessageId): List<OpusPacket>? = null
        override suspend fun played(roomId: String, id: MessageId) = Unit
        override suspend fun photo(roomId: String, id: MessageId): ByteArray? {
            reads++
            return here[id]
        }

        override suspend fun loadPhoto(roomId: String, id: MessageId) {
            onServer[id]?.let { here[id] = it }
        }

        override suspend fun photosToSave(roomId: String) = (here.keys + onServer.keys + MessageId(1, 1, 9))
            .filter { it !in saved }.sortedBy { it.seq }.map { PhotoToSave(it, it.seq.toLong(), isHere = it in here) }

        override suspend fun photoSaved(roomId: String, id: MessageId, saved: String) {
            this.saved[id] = saved
        }

        override suspend fun savedPhoto(roomId: String, id: MessageId) = saved[id]
    }

    private class FakeAlbums(var room: Int = Int.MAX_VALUE) : PhotoAlbums {
        val all = mutableListOf<Triple<String, List<Byte>, Long>>()
        val deleted = mutableSetOf<String>()

        override suspend fun save(album: String, jpeg: ByteArray, time: Long): String? {
            delay(100)
            if (all.size >= room) return null
            all += Triple(album, jpeg.toList(), time)
            return "${all.size}"
        }

        override suspend fun has(saved: String) = saved !in deleted
    }

    private val chats = FakeChats(
        mutableMapOf(id(1) to byteArrayOf(1), id(2) to byteArrayOf(2)), mapOf(id(3) to byteArrayOf(3)),
    )

    @Test
    fun `all are saved into the album of the squad, and those on the server are loaded before`() = runTest {
        val albums = FakeAlbums()
        val saver = PhotoSaver(chats, albums)
        assertEquals("the ninth is nowhere", PhotoSaver.Result(3, 1), saver.saveAll("room", "Hampta: 2026"))
        val expected = (1..3).map { Triple("TrekTalk Hampta 2026", listOf(it.toByte()), it.toLong()) }
        assertEquals(expected, albums.all)
        assertEquals(PhotoSaver.Result(0, 1), saver.saveAll("room", "Hampta"))
    }

    @Test
    fun `only older ones, and as many as the phone has room for`() = runTest {
        assertEquals(PhotoSaver.Result(1, 0), PhotoSaver(chats, FakeAlbums()).saveAll("room", "A", until = 2))
        assertEquals(PhotoSaver.Result(1, 2), PhotoSaver(chats, FakeAlbums(room = 1)).saveAll("room", "A"))
        assertEquals("the rest can be saved later", 2, chats.saved.size)
    }

    @Test
    fun `saving twice makes no second copy, unless the first was deleted`() = runTest {
        val albums = FakeAlbums()
        val saver = PhotoSaver(chats, albums)
        repeat(2) { assertTrue(saver.save("room", "A", id(1), 1)) }
        assertEquals(1, albums.all.size)
        albums.deleted += "1"
        assertTrue(saver.save("room", "A", id(1), 1))
        assertEquals(2, albums.all.size)
        assertFalse(PhotoSaver(chats, NoAlbums).save("room", "A", id(2), 1))
    }

    @Test
    fun `a photo that is on the phone is read only once`() = runTest {
        assertTrue(PhotoSaver(chats, FakeAlbums()).save("room", "A", id(1), 1))
        assertEquals(1, chats.reads)
    }

    @Test
    fun `saving all and one of them at the same moment makes one copy of each`() = runTest {
        val albums = FakeAlbums()
        val saver = PhotoSaver(chats, albums)
        launch { saver.save("room", "A", id(2), 2) }
        val all = async { saver.saveAll("room", "A") }
        launch { saver.saveAll("room", "A") }
        assertEquals(PhotoSaver.Result(3, 1), all.await())
        testScheduler.advanceUntilIdle()
        assertEquals(3, albums.all.size)
    }

    @Test
    fun `the name of an album can be the name of a folder`() {
        assertEquals("TrekTalk Sahyadri group", PhotoSaver.albumOf("Sahyadri group"))
        assertEquals("TrekTalk a b", PhotoSaver.albumOf(" a/\\ b.. "))
        assertEquals("TrekTalk", PhotoSaver.albumOf("..."))
        assertEquals("TrekTalk", PhotoSaver.albumOf(""))
    }
}
