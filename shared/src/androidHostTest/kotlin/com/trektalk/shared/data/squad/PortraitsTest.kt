package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.InviteLock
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The picture of each person. */
@OptIn(ExperimentalCoroutinesApi::class)
class PortraitsTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private suspend fun Phone.pictureOf(name: String) = summary()?.members?.find { it.name == name }?.picture?.bytes

    private val face = Random(1).nextBytes(9_000)

    @Test
    fun `the others see it, its change and its removal, and it is loaded once`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        ravi.ownPicture.set(face)
        seconds(61)
        assertArrayEquals(face, asha.pictureOf("Ravi"))
        assertArrayEquals(face, meera.pictureOf("Ravi"))
        assertNull(asha.pictureOf("Meera"))
        assertTrue("locked", server.sent.none { it.contentEquals(face) })
        val read = server.picturesRead
        seconds(300)
        assertEquals("loaded once", read, server.picturesRead)

        val other = Random(2).nextBytes(8_000)
        ravi.ownPicture.set(other)
        seconds(61)
        assertArrayEquals(other, asha.pictureOf("Ravi"))
        ravi.ownPicture.set(null)
        seconds(61)
        assertNull(asha.pictureOf("Ravi"))
    }

    @Test
    fun `without signal it is kept and sent later, also after the app was closed`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.signal = false
        ravi.ownPicture.set(face)
        ravi.restart()
        seconds(120)
        assertNull(asha.pictureOf("Ravi"))
        server.signal = true
        seconds(120)
        assertArrayEquals(face, asha.pictureOf("Ravi"))
    }

    @Test
    fun `a squad that is joined later gets it, and somebody removed is gone from all`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.ownPicture.set(face)
        ravi.ownPicture.set(face)
        seconds(61)
        val meera = Phone(this, server, "Meera")
        letIn(meera, asha, asha.invite())
        meera.ownPicture.set(face)
        seconds(61)
        assertNotNull(meera.pictureOf("Ravi"))
        assertNotNull(ravi.pictureOf("Meera"))
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        seconds(61)
        assertNull(asha.pictureOf("Ravi"))
        assertNull(meera.pictureOf("Ravi"))
        assertEquals(emptyList<Any>(), ravi.database.portraitDao().all(asha.squads.roomIds.single()))
    }

    @Test
    fun `an SOS does not wait for pictures`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        asha.ownPicture.set(face)
        asha.sos.start()
        seconds(2)
        server.pictureDelayMillis = 10_000

        val before = currentTime
        assertEquals(Fetched.Everything, ravi.squads.fetchOnce(listOf(Lane.Urgent), asksForRequests = true))
        assertEquals("woken for a moment", before, currentTime)
        assertTrue(ravi.sos.alarm.first())
        ravi.active.value = true
        seconds(1)
        assertNotNull(ravi.link())
        seconds(60)
        assertArrayEquals(face, ravi.pictureOf("Asha"))
    }

    @Test
    fun `a server without the new file works as before and the phone knows it`() = runTest {
        val server = server()
        server.knowsPortraits = false
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.ownPicture.set(face)
        seconds(61)
        assertNull(asha.pictureOf("Ravi"))
        assertTrue(ravi.squads.hasNoPictures.first())
        server.knowsPortraits = true
        seconds(120)
        assertArrayEquals(face, asha.pictureOf("Ravi"))
    }

    @Test
    fun `a picture fits only the one who set it`() = runTest {
        val asha = creator(server())
        val lock = InviteLock(asha.invite())
        val sealed = lock.sealPortrait("ravi", face)
        assertArrayEquals(face, lock.openPortrait("ravi", sealed))
        assertNull(lock.openPortrait("meera", sealed))
        assertNull(lock.openPicture(sealed))
    }
}
