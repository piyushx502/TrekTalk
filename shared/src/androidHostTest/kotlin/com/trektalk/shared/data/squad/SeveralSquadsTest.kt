package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.sos.SosAudience
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.storage.OwnSosEntity
import com.trektalk.shared.storage.SharedPreferencesSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One phone in several squads at once. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeveralSquadsTest : PhonesTest() {
    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    /** Asha makes one squad for each of the [others]. */
    private suspend fun TestScope.ashaWith(server: FakeServer, vararg others: Phone): Phone {
        val asha = Phone(this, server, "Asha")
        for (other in others) {
            assertNull(asha.create())
            runCurrent()
            val squad = asha.store.loadAll().last()
            asha.squads.chooseCompany(TrekCompany.OneSquad(squad.roomId))
            letIn(other, asha, squad.invite)
        }
        asha.squads.chooseCompany(null)
        runCurrent()
        return asha
    }

    private fun TestScope.phones(server: FakeServer, vararg names: String) =
        names.map { Phone(this, server, it) }.toTypedArray()

    private fun Phone.sentIn() = sos.own.value?.squads.orEmpty().filter { it.sentAt != null }.map { it.roomId }
    private suspend fun Phone.rings() = sos.alarm.first()
    private fun FakeServer.urgentIn(room: String) = stored.count {
        it.first == room && checkNotNull(it.third.message)[1] == MessageType.Sos.code
    }

    @Test
    fun `without a trek, an SOS goes to every squad`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena", "Kiran")
        val asha = ashaWith(server, *others)
        assertEquals(SosAudience.AllSquads, asha.sos.audienceNow())
        asha.sos.start()
        seconds(2)
        for (other in others) assertTrue(other.rings())
        assertEquals(asha.squads.roomIds, asha.sentIn())
        assertEquals(listOf("Ravi", "Meena", "Kiran"), asha.sos.own.value!!.squads.map { it.people.single() })

        others[1].sos.seen(others[1].sos.alerts.value.single())
        seconds(2)
        assertEquals(listOf(null, "Meena", null), asha.sos.own.value!!.squads.map { it.answers.singleOrNull()?.name })

        asha.sos.end()
        seconds(2)
        for (other in others) assertNotNull(other.sos.alerts.value.single().endedAt)
    }

    @Test
    fun `on a trek, only its squad gets the SOS, the position and the talk`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val (ravi, meena) = others
        val asha = ashaWith(server, *others)
        val (first, second) = asha.squads.roomIds
        asha.squads.chooseCompany(TrekCompany.OneSquad(second))
        asha.isRecording.value = true
        assertEquals(SosAudience.TrekSquad, asha.sos.audienceNow())
        asha.map.share(asha.at(30.5))
        asha.voice.startTalking()
        seconds(1)
        // The rest of a talk must not follow when another squad is chosen.
        asha.squads.chooseCompany(TrekCompany.OneSquad(first))
        seconds(1)
        asha.voice.stopTalking()
        seconds(5)
        assertEquals(1, meena.squads.positions.first().size)
        assertEquals(0, ravi.squads.positions.first().size)
        assertEquals(asha.microphone.spoken, meena.loudspeaker.heard)
        assertTrue(ravi.loudspeaker.heard.isEmpty())

        asha.squads.chooseCompany(TrekCompany.OneSquad(second))
        asha.sos.start()
        seconds(2)
        asha.squads.chooseCompany(TrekCompany.OneSquad(first))
        asha.isRecording.value = false
        seconds(120)
        assertTrue(meena.rings())
        assertFalse(ravi.rings())
        assertEquals(listOf(second), asha.sentIn())
        assertEquals(0, server.urgentIn(first))
    }

    @Test
    fun `with only me, no squad gets it until the user wants that`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val asha = ashaWith(server, *others)
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        asha.isRecording.value = true
        assertNull(asha.squads.trekRoomId)
        assertEquals(SosAudience.EmergencyContact, asha.sos.audienceNow())
        asha.sos.start()
        asha.map.share(asha.at(30.5))
        seconds(120)
        asha.restart()
        seconds(120)
        assertTrue(asha.sos.own.value!!.onlyContact)
        assertTrue(server.stored.isEmpty())
        for (other in others) assertEquals(0, other.squads.positions.first().size)

        asha.sos.tellSquads()
        seconds(2)
        assertFalse(asha.sos.own.value!!.onlyContact)
        for (other in others) assertTrue(other.rings())
    }

    @Test
    fun `a squad full of errors does not hold up or delete the SOS for another`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena", "Kiran")
        val asha = ashaWith(server, *others)
        val (first, second, third) = asha.squads.roomIds
        server.broken += second
        asha.sos.start()
        seconds(2)
        assertEquals(listOf(first, third), asha.sentIn())
        assertEquals(1, asha.database.messageDao().countInOutbox(MessageType.Sos.code, second))
        asha.restart()
        seconds(120)
        assertEquals(listOf(first, second, third), asha.sos.own.value!!.squads.map { it.roomId })
        assertTrue(server.urgentIn(first) >= 3)
        server.broken.clear()
        seconds(60)
        assertEquals(listOf(first, second, third), asha.sentIn())
        assertTrue(others[1].rings())
    }

    @Test
    fun `with ten squads an hour of SOS stays under the limit of the server`() = runTest {
        val server = server()
        val asha = Phone(this, server, "Asha")
        repeat(10) { assertNull(asha.create()) }
        runCurrent()
        asha.sos.start()
        seconds(2)
        assertEquals("the first one goes to all at once", 10, asha.sentIn().size)
        seconds(3600)
        val counts = asha.squads.roomIds.map { server.urgentIn(it) }
        assertTrue("$counts", counts.sum() <= 300)
        assertTrue("$counts", counts.all { it >= 20 })
    }

    @Test
    fun `someone who shares two squads gets one alarm, and one squad cannot end it for the other`() = runTest {
        val server = server()
        val (ravi) = phones(server, "Ravi")
        val asha = ashaWith(server, ravi, ravi)
        val (first, second) = asha.squads.roomIds
        asha.point = asha.at(30.5)
        asha.sos.start()
        seconds(2)
        val alert = ravi.sos.alerts.value.single()
        assertEquals("Asha", alert.name)
        assertEquals(1, server.urgentIn(first))
        assertEquals(1, server.urgentIn(second))

        asha.squads.queue(first, Content.SosClear(alert.sosId), asha.now())
        seconds(1)
        assertNull(ravi.sos.alerts.value.single().endedAt)
        assertTrue(ravi.rings())

        ravi.sos.seen(alert)
        seconds(2)
        assertFalse(ravi.rings())
        assertEquals(listOf(1, 1), asha.sos.own.value!!.squads.map { it.answers.size })
        assertEquals(1, asha.sos.own.value!!.squads.flatMap { it.answers }.distinctBy { it.userId }.size)

        asha.sos.end()
        seconds(2)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
        ravi.sos.close(ravi.sos.alerts.value.single())
        seconds(1)
        assertTrue(ravi.sos.alerts.value.isEmpty())
    }

    @Test
    fun `leaving a squad during an SOS tells it first`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val (ravi, meena) = others
        val asha = ashaWith(server, *others)
        asha.sos.start()
        seconds(2)
        asha.squads.chooseCompany(TrekCompany.OneSquad(asha.squads.roomIds.first()))
        runCurrent()
        asha.squads.leave(asha.squads.roomIds.first())
        seconds(2)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
        assertNull(meena.sos.alerts.value.single().endedAt)
        assertEquals(1, asha.sos.own.value!!.squads.size)
        assertNull(asha.squads.notice.value)

        asha.server.goOffline()
        val leaving = launch { asha.leave() }
        seconds(10)
        assertTrue(leaving.isCompleted)
        assertEquals(Notice.SafeNotTold, asha.squads.notice.value?.notice)
        assertTrue(asha.squads.roomIds.isEmpty())
        assertTrue(asha.sos.own.value!!.squads.isEmpty())
    }

    @Test
    fun `a squad that was joined later does not get a running SOS`() = runTest {
        val server = server()
        val (ravi) = phones(server, "Ravi")
        val asha = ashaWith(server, ravi)
        asha.sos.start()
        seconds(2)
        assertNull(asha.create())
        seconds(60)
        assertEquals(1, asha.sos.own.value!!.squads.size)
    }

    @Test
    fun `squads that are not on the trek use almost nothing, and still ring`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val asha = ashaWith(server, *others)
        val (first, _) = asha.squads.roomIds
        asha.squads.chooseCompany(TrekCompany.OneSquad(first))
        asha.isRecording.value = true
        others.forEach { it.active.value = false }
        seconds(60)
        val before = server.messages.size
        seconds(3000)
        val sent = server.messages.size - before
        assertTrue("$sent", sent in 100..115)
        others[1].active.value = true
        seconds(5)
        others[1].sos.start()
        seconds(2)
        assertTrue(asha.rings())
    }

    @Test
    fun `during a trek only its squad is heard, and without one every squad that is not muted`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val (ravi, meena) = others
        val asha = ashaWith(server, *others)
        val (first, second) = asha.squads.roomIds
        others.forEach { it.trekTogether() }
        suspend fun heard(): Pair<Boolean, Boolean> {
            val seen = others.map { other ->
                val size = asha.loudspeaker.heard.size
                other.voice.startTalking()
                seconds(2)
                other.voice.stopTalking()
                seconds(4)
                asha.loudspeaker.heard.size > size
            }
            return seen[0] to seen[1]
        }
        assertEquals(true to true, heard())
        assertTrue(asha.squads.summaries.first().all { it.missed.isEmpty() })
        asha.squads.setMuted(first, true)
        assertEquals(false to true, heard())
        assertEquals("it can be played later", 1, asha.inSquad(first).missed.size)

        asha.squads.chooseCompany(TrekCompany.OneSquad(first))
        asha.isRecording.value = true
        assertEquals("the muted squad of the trek plays", true to false, heard())
        assertEquals(1, asha.inSquad(second).missed.size)
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        assertEquals(false to false, heard())

        asha.squads.setMuted(second, true)
        meena.sos.start()
        seconds(2)
        assertTrue("an SOS always rings", asha.rings())
        assertEquals("Meena", asha.sos.alerts.value.single().name)
        assertFalse(ravi.rings())
    }

    @Test
    fun `talking needs a trek with a squad, also with only one squad`() = runTest {
        val server = server()
        val asha = Phone(this, server, "Asha")
        assertNull(asha.squads.talkRoomId)
        assertNull(asha.create())
        val first = asha.squads.roomIds.single()
        assertNull(asha.squads.talksTo.first())
        asha.voice.startTalking()
        seconds(2)
        asha.voice.stopTalking()
        assertTrue("nothing is recorded", asha.microphone.spoken.isEmpty())
        asha.trekTogether()
        assertEquals(first, asha.squads.talksTo.first())
        asha.isRecording.value = false
        asha.squads.chooseCompany(null)
        assertNull(asha.squads.talksTo.first())
        assertNull(asha.create())
        val second = asha.squads.roomIds.last()
        asha.squads.chooseCompany(TrekCompany.OneSquad(second))
        assertNull("chosen, but not started", asha.squads.talkRoomId)
        asha.isRecording.value = true
        assertEquals(second, asha.squads.talksTo.first())
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        assertNull(asha.squads.talksTo.first())
    }

    @Test
    fun `the map shows the squad of the trek, nobody with only me, and everyone without a trek`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val asha = ashaWith(server, *others)
        for (other in others) {
            other.squads.chooseCompany(TrekCompany.OneSquad(other.squads.roomIds.single()))
            other.isRecording.value = true
            other.map.share(other.at(30.5))
        }
        seconds(2)
        suspend fun shown() = asha.squads.members.first().map { it.name }.toSet() to asha.squads.positions.first().size
        assertEquals(setOf("Ravi", "Meena") to 2, shown())
        asha.isRecording.value = true
        asha.squads.chooseCompany(TrekCompany.OneSquad(asha.squads.roomIds.last()))
        assertEquals(setOf("Meena") to 1, shown())
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        assertEquals(emptySet<String>() to 0, shown())
    }

    @Test
    fun `somebody who is gone from the squad of the trek is asked again, and shares nothing until then`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val asha = ashaWith(server, *others)
        val (first, second) = asha.squads.roomIds
        asha.squads.chooseCompany(TrekCompany.OneSquad(first))
        asha.isRecording.value = true
        asha.squads.leave(first)
        seconds(2)
        assertTrue(asha.squads.isTrekSquadLost.value)
        asha.restart()
        assertTrue("also after the app was closed", asha.squads.isTrekSquadLost.value)
        assertNull(asha.squads.trekCompany.value)
        assertNull(asha.squads.lastCompany.value)
        assertEquals("until the answer, an SOS reaches everyone", SosAudience.AllSquads, asha.sos.audienceNow())
        asha.map.share(asha.at(30.5))
        seconds(2)
        assertEquals(0, others[1].squads.positions.first().size)
        asha.squads.chooseCompany(TrekCompany.OneSquad(second))
        asha.map.share(asha.at(30.6))
        seconds(2)
        assertFalse(asha.squads.isTrekSquadLost.value)
        assertEquals(1, others[1].squads.positions.first().size)

        asha.isRecording.value = false
        asha.squads.chooseCompany(null)
        assertEquals(TrekCompany.OneSquad(second), asha.squads.lastCompany.value)
        asha.squads.leave(second)
        assertFalse("no trek, no question", asha.squads.isTrekSquadLost.value)
    }

    /** Asha is in a squad of each of the [others], who can remove her. */
    private suspend fun TestScope.ashaAsGuest(server: FakeServer, vararg others: Phone): Phone {
        val asha = Phone(this, server, "Asha")
        for (other in others) {
            assertNull(other.create("Squad of ${other.userName}"))
            runCurrent()
            letIn(asha, other, other.invite())
        }
        return asha
    }

    @Test
    fun `an SOS goes to the other squads if this phone was removed from the one of the trek`() = lostDuringSos(false)

    @Test
    fun `an SOS goes to the other squads if the one of the trek was deleted`() = lostDuringSos(true)

    private fun lostDuringSos(isDeleted: Boolean) = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val (ravi, meena) = others
        val asha = ashaAsGuest(server, *others)
        val (first, second) = asha.squads.roomIds
        asha.squads.chooseCompany(TrekCompany.OneSquad(first))
        asha.isRecording.value = true
        asha.server.goOffline()
        if (isDeleted) server.rooms -= first else assertNull(ravi.squads.remove(ravi.members().getValue("Asha")))
        asha.sos.start()
        seconds(5)
        assertEquals("the phone does not know it yet", listOf(first), asha.sos.own.value!!.squads.map { it.roomId })
        asha.server.goOnline()
        seconds(60)
        assertTrue(meena.rings())
        assertEquals(listOf(second), asha.sentIn())
        assertTrue(asha.squads.isTrekSquadLost.value)
        assertEquals(listOf(second), asha.squads.livingRoomIds)
        assertEquals(SosAudience.AllSquads, asha.sos.audienceNow())
        asha.sos.end()
        seconds(2)
        assertNotNull(meena.sos.alerts.value.single().endedAt)
    }

    @Test
    fun `whoever is taken back into a squad during an SOS can tell it again`() = runTest {
        val server = server()
        val (ravi) = phones(server, "Ravi")
        val asha = ashaAsGuest(server, ravi)
        val room = asha.squads.roomIds.single()
        asha.sos.start()
        seconds(2)
        assertEquals(listOf(room), asha.sentIn())
        assertNull(ravi.squads.remove(ravi.members().getValue("Asha")))
        seconds(60)
        assertTrue(asha.squads.roomIds.isEmpty())
        letIn(asha, ravi, ravi.invite())
        assertEquals(emptyList<String>(), asha.sentIn())
        val before = ravi.sos.alerts.value.maxOf { it.time }
        asha.sos.tellSquads()
        seconds(5)
        assertEquals(listOf(room), asha.sentIn())
        assertTrue(ravi.sos.alerts.value.maxOf { it.time } > before)
    }

    @Test
    fun `whoever leaves a squad during an SOS and comes back can tell it again`() = runTest {
        val server = server()
        val (ravi) = phones(server, "Ravi")
        val asha = ashaAsGuest(server, ravi)
        asha.sos.start()
        seconds(2)
        asha.leave()
        seconds(5)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
        val started = asha.sos.own.value!!.startedAt
        letIn(asha, ravi, ravi.invite())
        assertEquals("only when the user says so", emptyList<String>(), asha.sentIn())
        asha.sos.tellSquads()
        seconds(5)
        assertEquals(asha.squads.roomIds, asha.sentIn())
        assertEquals(1, ravi.sos.alerts.value.count { it.endedAt == null })
        assertEquals(started, asha.sos.own.value!!.startedAt)
        asha.sos.end()
        seconds(5)
        assertEquals("the end arrives too", 0, ravi.sos.alerts.value.count { it.endedAt == null })
    }

    @Test
    fun `telling the squad works also while the SOS cannot be saved`() = runTest {
        val server = server()
        val (ravi) = phones(server, "Ravi")
        val asha = ashaAsGuest(server, ravi)
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        asha.isRecording.value = true
        asha.fillStorage("INSERT ON own_sos")
        asha.sos.start()
        seconds(3)
        asha.sos.tellSquads()
        seconds(3)
        asha.freeStorage()
        seconds(5)
        assertEquals(asha.squads.roomIds, asha.sentIn())
        assertNull(ravi.sos.alerts.value.single().endedAt)
    }

    @Test
    fun `an SOS that only the emergency contact gets is not passed on`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val asha = ashaAsGuest(server, *others)
        asha.squads.chooseCompany(TrekCompany.OnlyMe)
        asha.isRecording.value = true
        asha.sos.start()
        seconds(2)
        assertNull(others[0].squads.remove(others[0].members().getValue("Asha")))
        seconds(60)
        assertEquals(1, asha.squads.roomIds.size)
        assertFalse(others[1].rings())
    }

    @Test
    fun `each squad that is lost is told, one after the other`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        val asha = ashaAsGuest(server, *others)
        asha.active.value = false
        runCurrent()
        for (other in others) assertNull(other.squads.remove(other.members().getValue("Asha")))
        asha.active.value = true
        seconds(5)
        val told = mutableListOf(asha.squads.notice.value)
        asha.squads.noticeSeen()
        asha.restart()
        told += asha.squads.notice.value
        asha.squads.noticeSeen()
        assertEquals(setOf("Squad of Ravi", "Squad of Meena"), told.map { it?.squad }.toSet())
        assertTrue(told.all { it?.notice == Notice.Removed })
        assertNull(asha.squads.notice.value)
    }

    @Test
    fun `the squad of an interrupted trek can be lost, too`() = runTest {
        val server = server()
        val (ravi) = phones(server, "Ravi")
        val asha = ashaAsGuest(server, ravi)
        asha.squads.chooseCompany(TrekCompany.OneSquad(asha.squads.roomIds.single()))
        assertNull(ravi.squads.remove(ravi.members().getValue("Asha")))
        seconds(60)
        assertNull(asha.squads.trekCompany.value)
        assertTrue(asha.squads.isTrekSquadLost.value)
    }

    @Test
    fun `somebody with several squads stays online for those who have one`() = runTest {
        val server = server()
        val others = phones(server, "Ravi", "Meena")
        ashaWith(server, *others)
        seconds(700)
        repeat(20) {
            seconds(30)
            val squad = checkNotNull(others[0].summary())
            assertEquals("after ${it * 30} s", 2, squad.online(others[0].now()))
        }
    }

    @Test
    fun `a request that was there before the app was closed does not move the squad up again`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        assertNull(ravi.squads.ask(asha.invite()))
        seconds(60)
        val before = checkNotNull(asha.summary()).lastEvent
        asha.restart()
        seconds(60)
        assertEquals(1, asha.requests().size)
        assertEquals(before, checkNotNull(asha.summary()).lastEvent)
    }

    @Test
    fun `a new key is made after somebody left, and they cannot read what follows`() = runTest {
        val server = server()
        val (asha, ravi, meena) = squadOf(server, "Ravi", "Meena")
        val old = asha.key()
        assertArrayEquals(old, ravi.key())
        asha.active.value = false
        runCurrent()
        ravi.leave()
        seconds(120)
        assertArrayEquals("nobody in charge is connected", old, meena.key())
        asha.active.value = true
        seconds(60)
        assertNotEquals(old.toList(), asha.key().toList())
        assertArrayEquals(asha.key(), meena.key())
        assertFalse(server.rooms.values.single().isKeyDue)
        assertEquals(2, server.rooms.values.single().keyVersion)
        meena.sos.start()
        seconds(2)
        assertTrue(asha.rings())
    }

    @Test
    fun `when two phones could make the new key, one does and both use it`() = runTest {
        val server = server()
        val (asha, ravi, meena) = squadOf(server, "Ravi", "Meena")
        assertNull(asha.squads.setAdmin(asha.members().getValue("Ravi"), true))
        seconds(31)
        assertEquals(Role.Admin, ravi.ownRole())
        meena.leave()
        seconds(60)
        assertEquals(2, server.rooms.values.single().keyVersion)
        assertArrayEquals(asha.key(), ravi.key())
        assertEquals(LinkState.Connected, asha.link())
        assertEquals(LinkState.Connected, ravi.link())
    }

    @Test
    fun `new members do not get what was stored before they joined`() = runTest {
        val server = server()
        val asha = creator(server)
        asha.sos.start()
        seconds(2)
        asha.sos.end()
        seconds(5)
        val ravi = Phone(this, server, "Ravi")
        letIn(ravi, asha, asha.invite())
        assertTrue(ravi.sos.alerts.value.isEmpty())
        asha.sos.start()
        seconds(2)
        assertTrue(ravi.rings())
    }

    @Test
    fun `the one squad of the old version is taken over with its keys and place`() = runTest {
        val server = server()
        val (asha, _) = squadOf(server, "Ravi")
        val squad = checkNotNull(asha.squad())
        val settings = SharedPreferencesSettings(asha.context)
        val room = squad.roomId
        // What version 0.8.0 left behind.
        settings.setText("squad", settings.text("squad $room"))
        settings.setText("syncedUntil", "2026-12-22T00:01:00Z")
        settings.remove("squads", "squad $room", "syncedUntil $room")

        fun check(found: List<Squad>) {
            assertEquals(squad.invite.toLink(), found.single().invite.toLink())
            assertEquals(squad.phoneKeys.toText(), found.single().phoneKeys.toText())
            assertEquals(squad.senderId, found.single().senderId)
            assertArrayEquals(squad.squadKeys.getValue(1), found.single().squadKeys.getValue(1))
            assertEquals("2026-12-22T00:01:00Z", asha.store.syncedUntil(room))
        }
        check(asha.store.loadAll())
        assertNull(settings.text("squad"))
        assertNull(settings.text("syncedUntil"))
        check(asha.store.loadAll())

        // Closed after the copy was saved, but before the old one was removed.
        settings.setText("squad", settings.text("squad $room"))
        check(asha.store.loadAll())
        assertNull(settings.text("squad"))
    }

    @Test
    fun `an SOS that the old version started goes on after the update`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.squads.roomIds.single()
        asha.database.sosDao().addOwn(OwnSosEntity(7, asha.now() - 60, asha.now() - 30, room))
        asha.restart()
        seconds(3)
        assertEquals(listOf(room), asha.sentIn())
        assertTrue(ravi.rings())
        asha.sos.end()
        seconds(2)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
    }

    @Test
    fun `an SOS that ended in the old version is still told`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val room = asha.squads.roomIds.single()
        asha.squads.queue(room, Content.Sos(7, null, "", 0), asha.now())
        seconds(2)
        assertTrue(ravi.rings())
        asha.database.sosDao().addOwn(OwnSosEntity(7, asha.now() - 60, asha.now(), room, endedAt = asha.now()))
        asha.restart()
        seconds(3)
        assertNotNull(ravi.sos.alerts.value.single().endedAt)
    }
}
