package com.trektalk.shared.data.sos

import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.Fetched
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.sos.SosAlert
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.MarkerLook
import com.trektalk.shared.domain.squad.markers
import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SosTest : PhonesTest() {
    private fun Phone.isSent() = sos.own.value?.squads.orEmpty().any { it.sentAt != null }
    private fun Phone.answers() = sos.own.value?.squads.orEmpty().flatMap { it.answers }.map { it.name }
    private suspend fun Phone.rings() = sos.alarm.first()
    private fun Phone.alert(): SosAlert = sos.alerts.value.single()
    private fun Phone.waitingSos() = database.messageDao().outbox(squads.roomIds.single()).count {
        it.type == MessageType.Sos.code
    }
    private suspend fun Phone.markers() =
        markers(squads.positions.first(), squads.members.first(), sos.alerts.value, now())

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    @Test
    fun `an SOS rings, is answered, and ends`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.point = asha.at(30.5)
        asha.sos.start()
        seconds(2)
        assertTrue(asha.isSent())
        assertEquals(emptyList<String>(), asha.answers())
        assertTrue(ravi.rings())
        assertEquals("Asha", ravi.alert().name)
        assertEquals(30.5, ravi.alert().latitude!!, 1e-6)
        assertEquals(50, ravi.alert().batteryPercent)
        assertFalse("the sender's own phone must stay quiet", asha.rings())

        ravi.sos.seen(ravi.alert())
        seconds(2)
        assertFalse(ravi.rings())
        assertEquals(listOf("Ravi"), asha.answers())

        // Later copies do not ring again.
        seconds(200)
        assertFalse(ravi.rings())

        asha.sos.end()
        seconds(2)
        assertNull(asha.sos.own.value)
        assertNotNull(ravi.alert().endedAt)
        ravi.sos.close(ravi.alert())
        seconds(200)
        assertEquals(emptyList<SosAlert>(), ravi.sos.alerts.value)
    }

    // Full storage

    private fun Phone.addContact() {
        store.emergencyNumber = "+919876543210"
        textSender.readiness = TextReadiness.Ready
    }

    @Test
    fun `an SOS that cannot be saved starts as soon as it can, and only once`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.addContact()
        asha.fillStorage("INSERT ON own_sos")
        asha.sos.start()
        seconds(5)
        val sosId = checkNotNull(asha.sos.own.value) { "the user must see it and be able to end it" }.sosId
        assertEquals(asha.squads.roomIds, asha.sos.own.value!!.squads.map { it.roomId })
        asha.sos.start()
        seconds(5)
        asha.freeStorage()
        seconds(3)
        assertEquals(sosId, asha.sos.own.value!!.sosId)
        assertTrue(ravi.rings())
        seconds(200)
        assertEquals(sosId, asha.sos.own.value!!.sosId)
        assertEquals(sosId, ravi.alert().sosId)
        assertEquals("one text", 1, asha.textSender.given.size)
    }

    @Test
    fun `I am safe wins over an SOS that could not be saved yet`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.addContact()
        asha.fillStorage("INSERT ON own_sos")
        asha.sos.start()
        seconds(3)
        asha.sos.end()
        runCurrent()
        assertNull(asha.sos.own.value)
        asha.freeStorage()
        seconds(60)
        assertNull(asha.sos.own.value)
        assertEquals(emptyList<SosAlert>(), ravi.sos.alerts.value)
        assertEquals("the contact did not wait for the storage", 1, asha.textSender.given.size)
    }

    @Test
    fun `storage that fills up during an SOS does not stop it, its answer or its end`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(2)
        val before = ravi.alert().time
        asha.fillStorage("INSERT ON outbox")
        seconds(100)
        assertEquals(before, ravi.alert().time)
        asha.freeStorage()
        seconds(3)
        assertTrue(ravi.alert().time > before)

        ravi.fillStorage("INSERT ON outbox")
        ravi.sos.seen(ravi.alert())
        seconds(5)
        assertFalse(ravi.rings())
        assertEquals(emptyList<String>(), asha.answers())
        ravi.freeStorage()
        seconds(5)
        assertEquals(listOf("Ravi"), asha.answers())

        asha.fillStorage("UPDATE ON own_sos")
        asha.sos.end()
        seconds(5)
        assertNotNull(asha.sos.own.value)
        asha.freeStorage()
        seconds(3)
        assertNull(asha.sos.own.value)
        assertNotNull(ravi.alert().endedAt)
    }

    // The server does not give the missed SOS messages

    private fun Phone.alertOf(name: String) = sos.alerts.value.singleOrNull { it.name == name }
    private fun FakeServer.line(phone: Phone) = live.single { it.userId() == phone.server.userId }

    /** Ravi connects anew, and from then on cannot read what was missed. */
    private fun TestScope.breakReading(server: FakeServer, ravi: Phone, after: Long) {
        ravi.active.value = false
        seconds(1)
        server.brokenLane = ravi.squads.roomIds.single() to Lane.Urgent
        server.urgentDelayMillis = after
        ravi.active.value = true
        seconds(6)
    }

    private fun staysConnected(failsAfter: Long, bytesPerSecond: Int? = null) = runTest {
        val server = server()
        val (asha, ravi, meena) = squadOf(server, "Ravi", "Meena")
        val room = ravi.squads.roomIds.single()
        breakReading(server, ravi, failsAfter)
        server.bytesPerSecond = bytesPerSecond
        val line = server.line(ravi)
        val readUntil = ravi.store.syncedUntil(room, Lane.Urgent)
        repeat(4) {
            asha.sos.start()
            seconds(3)
            assertNull(ravi.alertOf("Asha")!!.endedAt)
            assertTrue(ravi.rings())
            asha.sos.end()
            seconds(3)
            assertNotNull(ravi.alertOf("Asha")!!.endedAt)
            ravi.sos.start()
            seconds(3)
            assertTrue(ravi.isSent())
            assertNull(asha.alertOf("Ravi")!!.endedAt)
            ravi.sos.end()
            seconds(3)
            assertNotNull(asha.alertOf("Ravi")!!.endedAt)
            seconds(360)
        }
        // This one and its successor arrive only by reading.
        server.losesLive = true
        meena.sos.start()
        seconds(3)
        meena.sos.end()
        seconds(3)
        meena.sos.start()
        seconds(3)
        meena.server.goOffline()
        server.losesLive = false
        asha.chat.send(room, "Where is Meena?")
        seconds(30)
        // Woken by a notification meanwhile.
        assertEquals(Fetched.Failed, ravi.squads.fetchOnce(listOf(Lane.Urgent)))
        seconds(300)
        assertNull(ravi.alertOf("Meena"))
        assertEquals(LinkState.NoConnection, ravi.link())
        assertEquals("nothing moves past what was not read", readUntil, ravi.store.syncedUntil(room, Lane.Urgent))
        assertSame("never dropped", line, server.line(ravi))

        server.brokenLane = null
        server.urgentDelayMillis = 0
        seconds(23)
        assertSame(line, server.line(ravi))
        assertEquals(LinkState.Connected, ravi.link())
        assertNull("the last one still goes on", ravi.alertOf("Meena")!!.endedAt)
        assertTrue(ravi.rings())
        ravi.sos.seen(ravi.alertOf("Meena")!!)
        seconds(120)
        assertFalse("each arrives only once", ravi.rings())
    }

    @Test
    fun `an SOS goes both ways while the missed ones cannot be read, after 0,1 seconds`() = staysConnected(100)

    @Test
    fun `an SOS goes both ways while the missed ones cannot be read, after 0,3 seconds`() = staysConnected(300)

    @Test
    fun `an SOS goes both ways while the missed ones cannot be read, after 1 second`() = staysConnected(1_000)

    @Test
    fun `an SOS goes both ways while the missed ones cannot be read, after 4 seconds`() = staysConnected(4_000)

    @Test
    fun `an SOS goes both ways while the missed ones cannot be read, with a slow upload`() = staysConnected(100, 500)

    @Test
    fun `an SOS goes both ways while the server does not answer at all`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        breakReading(server, ravi, after = 3_600_000)
        val line = server.line(ravi)
        ravi.sos.start()
        asha.sos.start()
        seconds(3)
        assertTrue(ravi.isSent())
        assertNotNull(asha.alertOf("Ravi"))
        assertNotNull(ravi.alertOf("Asha"))
        assertTrue(ravi.rings())
        ravi.sos.end()
        asha.sos.end()
        seconds(3)
        assertNotNull(asha.alertOf("Ravi")!!.endedAt)
        assertNotNull(ravi.alertOf("Asha")!!.endedAt)
        assertSame(line, server.line(ravi))
        assertTrue("not up to date", ravi.link() != LinkState.Connected)

        // Leaving the app while it waits is no failed try.
        ravi.active.value = false
        seconds(60)
        assertTrue(server.live.none { it.userId() == ravi.server.userId })
    }

    @Test
    fun `whoever is removed notices it although the missed SOS cannot be read`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        breakReading(server, ravi, 100)
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        seconds(31)
        assertTrue(ravi.squads.roomIds.isEmpty() || ravi.link() == LinkState.Removed)
        assertTrue(server.live.none { it.userId() == ravi.server.userId })
    }

    @Test
    fun `a lost connection comes back after a second, but not again and again`() = runTest {
        val server = server()
        val (_, ravi) = squadOf(server, "Ravi")
        breakReading(server, ravi, 100)
        seconds(300)
        val line = server.line(ravi)
        line.queue.close()
        advanceTimeBy(1_500)
        assertNotSame(line, server.line(ravi))

        var count = 0
        var last: Any? = null
        repeat(600) {
            server.live.find { it.userId() == ravi.server.userId }?.let {
                if (it !== last) count++
                last = it
                it.queue.close()
            }
            advanceTimeBy(100)
        }
        assertTrue("$count", count in 3..8)
    }

    @Test
    fun `an expired login still leads to a new connection`() = runTest {
        val server = server()
        val (_, ravi) = squadOf(server, "Ravi")
        server.brokenBy = { AppError.Unauthorized() }
        breakReading(server, ravi, 100)
        assertEquals(LinkState.NoConnection, ravi.link())
        val attempts = server.attempts.size
        seconds(60)
        assertTrue("${server.attempts.size - attempts}", server.attempts.size - attempts in 3..8)
        server.brokenLane = null
        seconds(17)
        assertEquals(LinkState.Connected, ravi.link())
    }

    @Test
    fun `it repeats every 30 seconds, and every 2 minutes after an answer`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.point = asha.at(30.5)
        asha.sos.start()
        seconds(2)
        val first = ravi.alert().time
        seconds(30)
        val second = ravi.alert().time
        assertTrue("${second - first}", second - first in 29..32)
        ravi.sos.seen(ravi.alert())
        seconds(60)
        assertEquals(second, ravi.alert().time)
        seconds(70)
        assertTrue(ravi.alert().time - second in 119..123)
    }

    @Test
    fun `without signal it is not sent, keeps trying, and only the newest waits`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.point = asha.at(30.5)
        asha.server.goOffline()
        asha.sos.start()
        seconds(3600)
        assertFalse(asha.isSent())
        assertEquals(1, asha.waitingSos())
        assertFalse(ravi.rings())

        asha.point = asha.at(31.0)
        asha.server.goOnline()
        seconds(48)
        assertTrue(asha.isSent())
        assertTrue(ravi.rings())
        assertEquals(31.0, ravi.alert().latitude!!, 1e-6)
    }

    @Test
    fun `it survives closing the app before it was sent, and after`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.server.goOffline()
        asha.sos.start()
        seconds(5)
        asha.restart()
        assertNotNull(asha.sos.own.value)
        assertFalse(asha.isSent())
        asha.server.goOnline()
        seconds(48)
        assertTrue(asha.isSent())
        val before = ravi.alert()

        asha.restart()
        assertTrue(asha.isSent())
        seconds(48)
        assertEquals(before.sosId, ravi.alert().sosId)
        assertTrue(ravi.alert().time > before.time)
    }

    @Test
    fun `an answer and an end are not lost when the app closes without signal`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(2)
        ravi.server.goOffline()
        ravi.sos.seen(ravi.alert())
        runCurrent()
        ravi.restart()
        assertFalse(ravi.rings())
        ravi.server.goOnline()
        seconds(48)
        assertEquals(listOf("Ravi"), asha.answers())

        asha.server.goOffline()
        asha.sos.end()
        runCurrent()
        asha.restart()
        assertNull(asha.sos.own.value)
        asha.server.goOnline()
        seconds(48)
        assertNotNull(ravi.alert().endedAt)
    }

    @Test
    fun `an old SOS is shown without alarm, until a new copy arrives`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.active.value = false
        runCurrent()
        asha.sos.start()
        seconds(2)
        asha.active.value = false // The phone of the sender dies.
        seconds(11 * 60)
        ravi.active.value = true
        seconds(5)
        assertEquals("Asha", ravi.alert().name)
        assertFalse(ravi.rings())

        asha.active.value = true
        seconds(40)
        assertTrue(ravi.rings())
    }

    @Test
    fun `an SOS that was already over does not ring for someone who was offline`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.active.value = false
        runCurrent()
        asha.sos.start()
        seconds(60)
        asha.sos.end()
        seconds(5)
        ravi.active.value = true
        seconds(5)
        assertFalse(ravi.rings())
        assertNotNull(ravi.alert().endedAt)
    }

    @Test
    fun `the alarm stops ten minutes after the last message`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(2)
        asha.active.value = false
        seconds(9 * 60)
        assertTrue(ravi.rings())
        seconds(2 * 60)
        assertFalse(ravi.rings())
        assertFalse(ravi.alert().seen)
    }

    @Test
    fun `a removed sender's alarm stays`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        ravi.point = ravi.at(30.0)
        ravi.sos.start()
        seconds(2)
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        seconds(5)
        assertTrue(asha.rings())
        assertEquals("Ravi", asha.markers().single().name)
        asha.sos.seen(asha.alert())
        seconds(5)
        assertFalse(asha.rings())
    }

    @Test
    fun `the position is added as soon as it is found, and an old one carries its age`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        seconds(2)
        assertNull(ravi.alert().latitude)
        asha.point = asha.at(30.5, secondsAgo = 600)
        seconds(3)
        assertEquals(30.5, ravi.alert().latitude!!, 1e-6)
        assertEquals(605.0, (ravi.now() - checkNotNull(ravi.alert().positionTime)).toDouble(), 6.0)
        asha.point = asha.at(31.5)
        seconds(3)
        assertEquals(31.5, ravi.alert().latitude!!, 1e-6)
    }

    @Test
    fun `outside a squad nothing is sent, and joining sends it`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        ravi.sos.start()
        seconds(60)
        assertNotNull(ravi.sos.own.value)
        assertFalse(ravi.isSent())
        letIn(ravi, asha, asha.invite())
        seconds(5)
        assertTrue(ravi.isSent())
        assertTrue(asha.rings())
    }

    @Test
    fun `an SOS does not wait behind voice messages`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.server.goOffline()
        repeat(5) {
            asha.squads.queue(
                asha.squads.roomIds.single(),
                Content.VoiceClip(
                    it.toLong(),
                    List(50) {
                        OpusPacket(ByteArray(40))
                    },
                ),
                asha.now(),
            )
        }
        asha.sos.start()
        seconds(1)
        val room = asha.squads.roomIds.single()
        assertEquals(MessageType.Sos.code, asha.database.messageDao().nextInOutbox(room, Lane.Urgent)?.type)
        assertEquals(MessageType.VoiceClip.code, asha.database.messageDao().nextInOutbox(room, Lane.Voice)?.type)
        asha.server.goOnline()
        seconds(48)
        assertTrue(ravi.rings())
        assertEquals(0, asha.database.messageDao().outbox(room).size)
    }

    @Test
    fun `the button pressed twice is one SOS, and a second SOS rings again`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.sos.start()
        asha.sos.start()
        seconds(2)
        val first = ravi.alert().sosId
        ravi.sos.seen(ravi.alert())
        asha.sos.end()
        seconds(2)
        asha.sos.start()
        seconds(2)
        assertTrue(ravi.rings())
        assertTrue(ravi.alert().sosId != first)
        assertEquals(emptyList<String>(), asha.answers())
        assertTrue(asha.isSent())
    }

    @Test
    fun `positions reach the others and fade`() = runTest {
        val (asha, ravi, meena) = squadOf(server(), "Ravi", "Meena")
        asha.trekTogether()
        asha.map.share(asha.at(30.5))
        seconds(1)
        for (phone in listOf(ravi, meena)) {
            val marker = phone.markers().single()
            assertEquals("Asha", marker.name)
            assertEquals(30.5, marker.latitude, 1e-6)
            assertEquals(90f, marker.bearing)
            assertEquals(MarkerLook.Fresh, marker.look)
        }
        asha.map.share(asha.at(30.6))
        seconds(1)
        assertEquals(30.6, ravi.markers().single().latitude, 1e-6)
        seconds(125)
        assertEquals(MarkerLook.Fading, ravi.markers().single().look)
        seconds(500)
        assertEquals(MarkerLook.Grey, ravi.markers().single().look)

        // Positions are never kept on the server or in the outbox, and are gone after leaving.
        assertEquals(0, asha.database.messageDao().outbox(asha.squads.roomIds.single()).size)
        ravi.leave()
        seconds(1)
        assertEquals(0, ravi.markers().size)
    }

    @Test
    fun `an old place in an SOS does not replace a newer one on the map`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        asha.trekTogether()
        asha.map.share(asha.at(30.6))
        seconds(1)
        asha.point = asha.at(30.5, secondsAgo = 300)
        asha.sos.start()
        seconds(2)
        val marker = ravi.markers().single()
        assertEquals(MarkerLook.Sos, marker.look)
        assertEquals(30.6, marker.latitude, 1e-6)
    }
}
