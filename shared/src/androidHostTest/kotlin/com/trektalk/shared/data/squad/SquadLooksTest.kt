package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.MAX_PICTURE_BYTES
import com.trektalk.shared.domain.squad.MAX_SQUAD_NAME
import com.trektalk.shared.domain.squad.PictureChange
import com.trektalk.shared.domain.squad.SquadProblem
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.storage.Lane
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Name, colour, picture, order and mute of a squad. */
@OptIn(ExperimentalCoroutinesApi::class)
class SquadLooksTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    @Test
    fun `everyone sees a new name and picture, and the server cannot read them`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.squads.roomIds.single()
        assertEquals("Friends", ravi.summary()?.title)
        val picture = Random(1).nextBytes(9_000)
        assertNull(asha.squads.setLook(room, " Annapurna\nGroup ", 4, PictureChange.New(picture)))
        seconds(31)
        for (phone in listOf(asha, ravi)) {
            val look = checkNotNull(phone.summary()).look
            assertEquals("Annapurna Group", look.name)
            assertEquals(4, look.color)
            assertArrayEquals(picture, look.picture?.bytes)
        }
        assertFalse(server.sent.any { "Annapurna" in it.decodeToString() })
        val read = server.picturesRead
        seconds(300)
        assertEquals("a picture is loaded once", read, server.picturesRead)

        assertNull(asha.squads.setLook(room, "A", 4, PictureChange.Keep))
        seconds(31)
        assertArrayEquals(picture, ravi.summary()?.look?.picture?.bytes)
        assertNull(asha.squads.setLook(room, "A", 4, PictureChange.Remove))
        seconds(31)
        assertNull(ravi.summary()?.look?.picture)
        assertNull(asha.squads.setLook(room, "A", 4, PictureChange.New(byteArrayOf(1))))
        seconds(31)
        assertEquals(1, ravi.summary()?.look?.picture?.bytes?.size)
    }

    @Test
    fun `an SOS does not wait for a new picture`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.squads.roomIds.single()
        ravi.active.value = false
        runCurrent()
        assertNull(asha.squads.setLook(room, "A", 4, PictureChange.New(byteArrayOf(1))))
        asha.sos.start()
        seconds(2)
        server.pictureDelayMillis = 10_000

        val before = currentTime
        assertEquals(Fetched.Everything, ravi.squads.fetchOnce(listOf(Lane.Urgent), asksForRequests = true))
        assertEquals("woken for a moment", before, currentTime)
        assertTrue(ravi.sos.alarm.first())

        ravi.active.value = true
        seconds(1)
        assertEquals(LinkState.Connected, ravi.link())
        assertEquals("A", ravi.summary()?.title)
        seconds(60)
        assertEquals(1, ravi.summary()?.look?.picture?.bytes?.size)
    }

    @Test
    fun `only the creator and admins change the look`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val room = asha.squads.roomIds.single()
        assertEquals(SquadProblem.NotAllowed, ravi.squads.setLook(room, "Mine", 1, PictureChange.Keep))
        assertNull(asha.squads.setAdmin(asha.members().getValue("Ravi"), true))
        assertNull(ravi.squads.setLook(room, "Ours", 1, PictureChange.Keep))
        seconds(31)
        assertEquals("Ours", asha.summary()?.title)
    }

    @Test
    fun `a server that does not know names yet still makes the squad`() = runTest {
        val server = server()
        server.knowsLooks = false
        val asha = Phone(this, server, "Asha")
        val created = asha.squads.create("Family", 2)
        assertEquals(SquadProblem.NewNameNotSaved, created.problem)
        assertEquals(asha.squads.roomIds.single(), created.roomId)
        runCurrent()
        assertNull("no name and nobody else", asha.summary()?.title)
        val ravi = Phone(this, server, "Ravi")
        letIn(ravi, asha, asha.invite())
        assertEquals("Ravi", asha.summary()?.title)
        assertEquals("both show the same colour", asha.summary()?.look, ravi.summary()?.look)
        server.signal = false
        val problem = asha.squads.setLook(created.roomId!!, "Family", 2, PictureChange.Keep)
        assertEquals(SquadProblem.NoConnection, problem)
    }

    @Test
    fun `the squad of the trek is first, then the pinned one, then the newest`() = runTest {
        val server = server()
        val asha = Phone(this, server, "Asha")
        for (name in listOf("A", "B", "C")) {
            assertNull(asha.create(name))
            seconds(10)
        }
        suspend fun order() = asha.squads.summaries.first().joinToString("") { it.look.name }
        val (a, b, _) = asha.squads.roomIds
        assertEquals("CBA", order())
        asha.squads.setPinned(b, true)
        assertEquals("BCA", order())
        asha.squads.chooseCompany(TrekCompany.OneSquad(a))
        assertEquals("BCA", order())
        asha.isRecording.value = true
        assertEquals("ABC", order())
        asha.restart()
        assertEquals("ABC", order())
        asha.isRecording.value = false
        asha.squads.setPinned(b, false)
        val ravi = Phone(this, server, "Ravi")
        assertNull(ravi.squads.ask(asha.inSquad(a).invite))
        seconds(301)
        assertEquals("somebody asked to join", "ACB", order())
        asha.squads.leave(b)
        assertEquals("AC", order())
        assertNull(asha.database.squadCardDao().find(b))
    }

    @Test
    fun `a changed or foreign look is not opened`() = runTest {
        val asha = creator(server())
        val lock = InviteLock(asha.invite())
        val long = "आ".repeat(MAX_SQUAD_NAME)
        val sealed = lock.sealLook(long, 5)
        assertEquals(long, lock.openLook(sealed)?.name)
        assertEquals("its length says nothing", sealed.size, lock.sealLook("", 0).size)
        assertNull(lock.openPicture(sealed))
        assertNull(lock.openLook(lock.sealPicture(ByteArray(93))))
        assertNull(lock.openLook(sealed.also { it[20] = (it[20] + 1).toByte() }))
        assertNull(lock.openLook(ByteArray(3)))
        val other = Phone(this, server(), "Ravi")
        assertNull(other.create())
        runCurrent()
        assertNull(InviteLock(other.invite()).openLook(lock.sealLook("A", 1)))
        assertTrue("fits the server", (lock.sealPicture(ByteArray(MAX_PICTURE_BYTES)).size + 2) / 3 * 4 <= 24_000)
        assertTrue((sealed.size + 2) / 3 * 4 <= 400)
    }
}
