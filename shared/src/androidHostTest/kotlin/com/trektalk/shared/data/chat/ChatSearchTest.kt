package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.chat.ChatBody
import com.trektalk.shared.domain.chat.ChatContent
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.ChatWords
import com.trektalk.shared.storage.inTransaction
import kotlin.time.measureTime
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatSearchTest : PhonesTest() {
    private suspend fun Phone.find(words: String) =
        chat.search(words).map { (it.message.body as ChatBody.Text).text }

    @Test
    fun `words are found in every script, whatever their case`() = runTest {
        val asha = creator(server())
        val room = asha.squads.roomIds.single()
        val texts = listOf(
            "Gehen wir über den ÄTNA", "Встреча у Моста", "ΟΔΟΣ προς το βουνό", "पुल पर मिलो", "İstanbul",
            "100% sure_thing",
        )
        for (text in texts) asha.chat.send(room, text)
        assertEquals(listOf(texts[0]), asha.find("ätna ÜBER"))
        assertEquals(listOf(texts[1]), asha.find("моста"))
        assertEquals(listOf(texts[2]), asha.find("οδοσ"))
        assertEquals(listOf(texts[3]), asha.find("पुल"))
        assertEquals(listOf(texts[4]), asha.find("istan"))
        assertEquals("signs have no special meaning", listOf(texts[5]), asha.find("0% _"))
        assertTrue(asha.find("%").size == 1 && asha.find("  ").isEmpty())
        assertEquals(listOf(texts[0]), asha.find("wir den gehen über ätna"))
        assertTrue(asha.find("wir den gehen über etna").isEmpty())
    }

    @Test
    fun `ten thousand messages open and are searched quickly`() = runTest {
        val asha = creator(server())
        val room = asha.squads.roomIds.single()
        val now = asha.now()
        asha.database.inTransaction {
            val dao = asha.database.chatDao()
            for (i in 0 until 10_000) {
                val id = MessageId(5, 1, i)
                val text = "Message $i about the way over the pass and the hut behind it"
                dao.add(ChatRow(room, id, ChatKind.Text, now - 10_000 + i, now + 1_000, text = text))
                dao.add(ChatWords(room, id, text.lowercase()))
            }
        }
        runCurrent()
        val search = measureTime { assertEquals(1, asha.chat.search("MESSAGE 7777 hut").size) }
        val common = measureTime { assertEquals(200, asha.chat.search("hut").size) }
        val found = mutableListOf<ChatContent>()
        val opening = measureTime { asha.chat.content(room).take(2).toList(found) }
        assertEquals("the newest first, then all", listOf(200, 10_000), found.map { it.entries.size })
        println("10,000 messages: search $search, common word $common, open $opening")
        assertTrue("$search $common", search.inWholeMilliseconds < 500 && common.inWholeMilliseconds < 500)
    }

    @Test
    fun `the search finds nothing in a chat that is gone`() = runTest {
        val asha = creator(server())
        asha.chat.send(asha.squads.roomIds.single(), "Hello")
        assertEquals(1, asha.chat.search("hello").size)
        asha.leave()
        runCurrent()
        assertTrue(asha.chat.search("hello").isEmpty())
        assertTrue(asha.chat.previews.first().isEmpty())
    }
}
