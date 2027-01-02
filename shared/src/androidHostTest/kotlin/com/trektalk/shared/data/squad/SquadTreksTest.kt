package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.chat.ChatEntry
import com.trektalk.shared.domain.chat.EventKind
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.squad.*
import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One trek for the whole squad, seen from several phones. */
@OptIn(ExperimentalCoroutinesApi::class)
class SquadTreksTest : PhonesTest() {
    private val trekKinds =
        setOf(EventKind.TrekStarted, EventKind.TrekJoined, EventKind.TrekEnded, EventKind.TrekSilent)

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private fun Phone.room() = squads.roomIds.single()
    private suspend fun Phone.trek(): SquadTrek? = checkNotNull(summary()).trek

    /** What this phone shows for each person. */
    private suspend fun Phone.shows(): Map<String, TrekStatus>? {
        val squad = checkNotNull(summary())
        return squad.trek?.people?.associate {
            val name = if (it.isMe) userName else squad.member(it)?.name.orEmpty()
            name to it.status
        }
    }

    private suspend fun Phone.lines() = chat.content(room()).first().entries.filterIsInstance<ChatEntry.Event>()
        .filter { it.kind in trekKinds }.map { it.kind to it.name }

    private fun Phone.start(vararg asked: Phone) {
        squads.chooseCompany(TrekCompany.OneSquad(room()), asked.map { it.store.senderId(room()) }.toSet())
        isRecording.value = true
    }

    private fun Phone.join() = start()

    private fun Phone.finish() {
        squads.chooseCompany(null)
        isRecording.value = false
    }

    private fun assertTogether(message: String, phones: List<Phone>, expected: Map<String, TrekStatus>?) =
        runNow { for (phone in phones) assertEquals("$message, ${phone.userName}", expected, phone.shows()) }

    private fun runNow(action: suspend () -> Unit) = kotlinx.coroutines.runBlocking { action() }

    @Test
    fun `everybody sees who was asked, who comes and who has finished`() = runTest {
        val phones = squadOf(server(), "Ravi", "Meera", "Dev")
        val (asha, ravi, meera, dev) = phones
        asha.start(ravi, meera)
        seconds(2)
        val asked = mapOf(
            "Asha" to TrekStatus.OnTrek, "Ravi" to TrekStatus.NoAnswer, "Meera" to TrekStatus.NoAnswer,
            "Dev" to TrekStatus.NotAsked,
        )
        assertTogether("started", phones, asked)
        ravi.join()
        meera.treks.notComing(meera.room())
        seconds(2)
        val answered = asked + mapOf("Ravi" to TrekStatus.OnTrek, "Meera" to TrekStatus.NotComing)
        assertTogether("answered", phones, answered)
        dev.join()
        asha.finish()
        seconds(2)
        assertTogether(
            "the starter goes", phones,
            answered + mapOf("Asha" to TrekStatus.Finished, "Dev" to TrekStatus.OnTrek),
        )
        ravi.finish()
        dev.finish()
        seconds(2)
        assertTogether("over", phones, null)
        val lines = listOf(
            EventKind.TrekStarted to "Asha", EventKind.TrekJoined to "Ravi", EventKind.TrekJoined to "Dev",
            EventKind.TrekEnded to "Asha", EventKind.TrekEnded to "Ravi", EventKind.TrekEnded to "Dev",
        )
        assertEquals("one line for each, and none for an answer", lines.toSet(), meera.lines().toSet())
        assertEquals(lines.size, meera.lines().size)
    }

    @Test
    fun `two starts without signal become one trek by themselves`() = runTest {
        val phones = squadOf(server(), "Ravi", "Meera")
        val (asha, ravi) = phones
        asha.server.goOffline()
        ravi.server.goOffline()
        seconds(5)
        ravi.start(asha)
        seconds(60)
        asha.start(ravi)
        seconds(60)
        assertEquals(1, asha.trek()?.onTrek?.size)
        ravi.server.goOnline()
        asha.server.goOnline()
        seconds(90)
        assertTogether(
            "one trek", phones,
            mapOf("Ravi" to TrekStatus.OnTrek, "Asha" to TrekStatus.OnTrek, "Meera" to TrekStatus.NotAsked),
        )
        for (phone in phones) assertEquals(ravi.store.senderId(ravi.room()), phone.trek()?.starterId)
        assertTrue("no recording was touched", asha.isRecording.value && ravi.isRecording.value)
    }

    @Test
    fun `no news is never called the end`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.start(ravi)
        seconds(2)
        seconds(3 * 3600)
        assertNull("a phone on the trek says so every half hour", ravi.trek()?.silentSince)
        assertEquals("only the newest sign is kept", 1, ravi.signs(asha))
        asha.server.goOffline()
        seconds(3600 + 1900)
        val silent = checkNotNull(ravi.trek()?.silentSince)
        assertEquals(TrekStatus.OnTrek, ravi.shows()?.get("Asha"))
        seconds(12 * 3600)
        assertNull("another trek can start", ravi.trek())
        assertEquals("nobody said that it ended", listOf(EventKind.TrekStarted), ravi.lines().map { it.first })
        ravi.start()
        seconds(2)
        val line = ravi.chat.content(ravi.room()).first().entries.filterIsInstance<ChatEntry.Event>()
            .single { it.kind == EventKind.TrekSilent }
        assertEquals("Asha" to silent, line.name to line.time)

        asha.server.goOnline()
        seconds(120)
        assertEquals("one sign waited and not twenty", 1, ravi.signs(asha))
        assertEquals(setOf("Asha", "Ravi"), ravi.shows()?.filterValues { it == TrekStatus.OnTrek }?.keys)
        assertTrue("there is news again", ravi.lines().none { it.first == EventKind.TrekSilent })
    }

    private fun Phone.signs(of: Phone) = database.trekNoteDao().all(room())
        .count { it.kind.name == "StillHere" && it.id.senderId == of.store.senderId(room()) }

    @Test
    fun `closing the app loses and doubles nothing`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.start(ravi)
        asha.restart()
        seconds(5)
        asha.restart()
        seconds(60)
        assertEquals(listOf(EventKind.TrekStarted to "Asha"), ravi.lines())
        asha.server.goOffline()
        asha.finish()
        seconds(5)
        asha.restart()
        seconds(5)
        asha.server.goOnline()
        seconds(120)
        assertEquals(listOf(EventKind.TrekStarted, EventKind.TrekEnded), ravi.lines().map { it.first })
        assertNull(ravi.trek())
        assertNull(asha.trek())
    }

    @Test
    fun `changing the squad ends it for the old one`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.start(ravi)
        seconds(2)
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        seconds(2)
        assertNull(ravi.trek())
        assertTrue("the recording goes on", asha.isRecording.value)
        asha.start()
        seconds(2)
        assertEquals(TrekStatus.NotAsked, ravi.trek()?.me?.status)
    }

    @Test
    fun `an answer without signal is sent later and only once`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.start(ravi)
        seconds(2)
        ravi.server.goOffline()
        ravi.treks.notComing(ravi.room())
        ravi.treks.notComing(ravi.room())
        seconds(5)
        assertEquals(TrekStatus.NotComing, ravi.trek()?.me?.status)
        assertEquals(TrekStatus.NoAnswer, asha.shows()?.get("Ravi"))
        assertEquals(1, ravi.database.messageDao().outbox(ravi.room()).size)
        ravi.server.goOnline()
        seconds(90)
        assertEquals(TrekStatus.NotComing, asha.shows()?.get("Ravi"))
        ravi.join()
        seconds(2)
        ravi.treks.notComing(ravi.room())
        seconds(2)
        assertEquals("on the trek there is nothing to answer", TrekStatus.OnTrek, asha.shows()?.get("Ravi"))
    }

    @Test
    fun `who is accepted during the trek sees it with the next sign`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.start(ravi)
        seconds(2)
        val meera = Phone(this, server, "Meera")
        letIn(meera, asha, asha.invite())
        seconds(31 * 60)
        assertEquals(asha.store.senderId(asha.room()), meera.trek()?.starterId)
        assertEquals(asha.trek()?.startedAt, meera.trek()?.startedAt)
        assertEquals(TrekStatus.OnTrek, meera.shows()?.get("Asha"))
        meera.join()
        seconds(2)
        assertEquals(listOf(EventKind.TrekStarted, EventKind.TrekJoined), asha.lines().map { it.first })
    }

    @Test
    fun `who is removed disappears from the trek`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        ravi.start(asha, meera)
        seconds(2)
        meera.join()
        seconds(2)
        asha.squads.remove(asha.members().getValue("Ravi"))
        seconds(90)
        assertEquals(mapOf("Meera" to TrekStatus.OnTrek, "Asha" to TrekStatus.NoAnswer), asha.shows())
        assertTrue(ravi.isRecording.value)
    }

    @Test
    fun `an older version is counted in and hears of the others`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.squads.queue(ravi.room(), Content.ChatTrek(true, "Ravi"), ravi.now())
        seconds(2)
        assertEquals(TrekStatus.OnTrek, asha.shows()?.get("Ravi"))
        assertEquals(TrekStatus.NotAsked, asha.trek()?.me?.status)
        asha.join()
        seconds(2)
        val sent = ravi.database.trekNoteDao().all(ravi.room()).map { it.kind.name }
        assertTrue("older ones understand only this", "OldStarted" in sent)
        ravi.squads.queue(ravi.room(), Content.ChatTrek(false, "Ravi"), ravi.now())
        seconds(2)
        assertEquals(TrekStatus.Finished, asha.shows()?.get("Ravi"))
        assertEquals(
            listOf(EventKind.TrekStarted, EventKind.TrekJoined, EventKind.TrekEnded), asha.lines().map { it.first },
        )
    }

    @Test
    fun `an SOS overtakes everything about a trek and reaches those who said no`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        asha.start(ravi)
        seconds(2)
        ravi.treks.notComing(ravi.room())
        seconds(2)
        asha.server.goOffline()
        repeat(4) { seconds(31 * 60) }
        asha.sos.start()
        seconds(1)
        val outbox = asha.database.messageDao()
        assertEquals(1, outbox.outbox(asha.room()).count { it.type == 19.toByte() })
        assertEquals(5.toByte(), outbox.nextInOutbox(asha.room(), Lane.Urgent)?.type)
        asha.server.goOnline()
        seconds(60)
        for (phone in listOf(ravi, meera)) assertEquals(1, phone.sos.alerts.value.size)
    }

    @Test
    fun `nothing about the trek can be read on the way`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.start(ravi)
        seconds(2)
        val name = "Asha".encodeToByteArray().toList()
        assertTrue(server.sent.isNotEmpty())
        for (bytes in server.sent) assertFalse(bytes.toList().windowed(name.size).any { it == name })
    }

    @Test
    fun `full storage neither closes the app nor keeps the trek from the squad for ever`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.fillStorage("INSERT ON outbox")
        asha.start(ravi)
        seconds(90)
        assertNull(ravi.trek())
        asha.freeStorage()
        seconds(70)
        assertEquals(TrekStatus.OnTrek, checkNotNull(ravi.shows())["Asha"])
        ravi.fillStorage("INSERT ON outbox")
        ravi.treks.notComing(ravi.room())
        ravi.freeStorage()
        asha.fillStorage("INSERT ON outbox")
        asha.finish()
        seconds(90)
        assertEquals(TrekStatus.OnTrek, checkNotNull(ravi.shows())["Asha"])
        asha.freeStorage()
        seconds(70)
        assertNull(ravi.trek())
    }

    @Test
    fun `whoever leaves the squad on a trek is not on it when they come back`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.start(asha)
        seconds(5)
        assertEquals(TrekStatus.OnTrek, checkNotNull(asha.shows())["Ravi"])
        val invite = asha.invite()
        ravi.leave()
        ravi.isRecording.value = false
        seconds(40)
        letIn(ravi, asha, invite)
        assertNull(asha.trek())
        ravi.start(asha)
        seconds(5)
        assertEquals(TrekStatus.OnTrek, checkNotNull(asha.shows())["Ravi"])
    }
}
