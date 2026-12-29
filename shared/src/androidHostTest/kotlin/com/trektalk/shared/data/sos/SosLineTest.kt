package com.trektalk.shared.data.sos

import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.data.squad.Watching
import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.squad.TrekCompany
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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

/** The line about an SOS in the chat of a squad. */
@OptIn(ExperimentalCoroutinesApi::class)
class SosLineTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private fun Phone.room() = squads.roomIds.single()
    private suspend fun Phone.entries(room: String = room()) = chat.content(room).first().entries
    private suspend fun Phone.lines(room: String = room()) = entries(room).filterIsInstance<ChatEntry.Sos>()
    private suspend fun Phone.rings() = sos.alarm.first()

    @Test
    fun `one line in every chat, which changes when the person is safe`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val began = asha.now()
        asha.sos.start()
        seconds(200)
        val line = ravi.lines().single()
        assertEquals("Asha" to null, line.name to line.endedAt)
        assertEquals("when it began, not the newest copy", began, line.time)
        assertTrue("the last sign is newer", line.lastSign > began + 100)
        assertTrue(line.canOpen)
        val own = asha.lines().single()
        assertEquals(listOf(null, null, began, true), listOf(own.name, own.endedAt, own.time, own.canOpen))

        asha.sos.end()
        seconds(2)
        for (phone in listOf(asha, ravi)) {
            val over = phone.lines().single()
            assertNotNull(over.endedAt)
            assertFalse(over.canOpen)
            assertEquals(began, over.time)
        }
    }

    @Test
    fun `it is silent, no unread message, and the newest line of the list`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(2)
        val preview = ravi.chat.previews.value.getValue(ravi.room())
        assertTrue(preview.last is ChatEntry.Sos)
        assertEquals(0, preview.unread)
        assertEquals(0, ravi.chat.content(ravi.room()).first().unread)
        asha.chat.send(asha.room(), "At the bridge")
        seconds(2)
        assertTrue(ravi.chat.previews.value.getValue(ravi.room()).last is ChatEntry.Message)
        assertTrue(ravi.entries().takeLast(2).first() is ChatEntry.Sos)
    }

    @Test
    fun `whoever was offline gets the line of an SOS that is over, without alarm`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.active.value = false
        seconds(1)
        val began = asha.now()
        asha.sos.start()
        seconds(100)
        asha.sos.end()
        seconds(3 * 60 * 60)
        ravi.active.value = true
        seconds(5)
        val line = ravi.lines().single()
        assertEquals(began, line.time)
        assertNotNull(line.endedAt)
        assertFalse(ravi.rings())
    }

    @Test
    fun `it stays red without I am safe, and longer than the SOS itself is kept`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(5)
        asha.active.value = false
        ravi.active.value = false
        seconds(3 * 24 * 60 * 60)
        ravi.restart()
        seconds(1)
        val line = ravi.lines().single()
        assertNull(line.endedAt)
        assertFalse("nothing is left to open", line.canOpen)
    }

    @Test
    fun `it goes away with the messages, after 15 days`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(5)
        asha.sos.end()
        seconds(5)
        asha.active.value = false
        ravi.active.value = false
        seconds(KEEP_CHAT_SECONDS + 1)
        ravi.restart()
        seconds(1)
        assertEquals(emptyList<ChatEntry.Sos>(), ravi.lines())
    }

    @Test
    fun `only me leaves no line, and an SOS that nobody got neither`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        asha.isRecording.value = true
        asha.sos.start()
        seconds(40)
        asha.sos.end()
        asha.isRecording.value = false
        seconds(2)
        server.loseSignal()
        asha.sos.start()
        seconds(5)
        assertEquals(emptyList<ChatEntry.Sos>(), asha.lines())
        asha.sos.end()
        server.signal = true
        seconds(60)
        assertEquals(emptyList<ChatEntry.Sos>(), asha.lines() + ravi.lines())
    }

    @Test
    fun `two squads with the same person have a line each`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val first = asha.room()
        assertNull(asha.squads.create("Climbers", 2).problem)
        runCurrent()
        val second = asha.squads.roomIds.single { it != first }
        letIn(ravi, asha, checkNotNull(asha.inSquad(second)).invite)
        asha.squads.setWatching(Watching())
        asha.sos.start()
        seconds(5)
        for (room in listOf(first, second)) {
            assertEquals("Asha", ravi.lines(room).single().name)
            assertNull(asha.lines(room).single().name)
        }
        asha.sos.end()
        seconds(5)
        for (room in listOf(first, second)) assertNotNull(ravi.lines(room).single().endedAt)
    }

    @Test
    fun `a line that cannot be saved holds up neither the SOS nor the alarm nor the end`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        for (phone in listOf(asha, ravi)) phone.fillStorage("INSERT ON sos_lines")
        asha.sos.start()
        seconds(2)
        assertTrue(asha.sos.own.value!!.squads.single().sentAt != null)
        assertTrue(ravi.rings())
        assertEquals(emptyList<ChatEntry.Sos>(), ravi.lines())
        for (phone in listOf(asha, ravi)) phone.freeStorage()
        seconds(3)
        assertNull(ravi.lines().single().endedAt)
        for (phone in listOf(asha, ravi)) phone.fillStorage("UPDATE ON sos_lines")
        asha.sos.end()
        seconds(3)
        assertNull(asha.sos.own.value)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
        for (phone in listOf(asha, ravi)) phone.freeStorage()
        seconds(3)
        assertNotNull(ravi.lines().single().endedAt)
    }

    @Test
    fun `an SOS that was closed can be opened from its line, and that sends nothing`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.sos.start()
        seconds(2)
        val line = ravi.lines().single()
        ravi.sos.seen(ravi.sos.alerts.value.single())
        seconds(2)
        asha.active.value = false
        seconds(1)
        ravi.sos.close(ravi.sos.alerts.value.single())
        seconds(1)
        assertEquals(0, ravi.sos.alerts.value.size)
        val before = server.stored.size
        assertNotNull(ravi.sos.reopen(line.roomId, line.senderId, line.sosId))
        seconds(1)
        assertEquals(line.sosId, ravi.sos.alerts.value.single().sosId)
        assertFalse(ravi.rings())
        assertEquals("nothing was sent", before, server.stored.size)
        assertFalse(ravi.sos.hasOwn())
    }

    @Test
    fun `whoever leaves the squad stays in the line with the name`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.sos.start()
        seconds(3)
        ravi.leave()
        seconds(120)
        val line = asha.lines().single()
        assertEquals("Ravi", line.name)
        assertNotNull("leaving tells that it is over", line.endedAt)
    }
}
