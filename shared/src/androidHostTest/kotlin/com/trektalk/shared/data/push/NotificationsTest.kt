package com.trektalk.shared.data.push

import com.trektalk.shared.data.chat.OpenChat
import com.trektalk.shared.data.squad.FakeServer
import com.trektalk.shared.data.squad.PhonesTest
import com.trektalk.shared.data.squad.isAppOpen
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.Lane
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a phone shows and when it rings, with a stand-in for Google that only says "look now". */
@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsTest : PhonesTest() {
    /** The part of a phone that shows notifications. */
    private inner class Bell(private val test: TestScope, val phone: Phone) {
        val board = FakeBoard()
        val siren = FakeSiren()
        val google = FakePushPhone()
        val visible = MutableStateFlow(false)
        val chat = OpenChat()
        private var scope = newScope()
        lateinit var signals: PushSignals

        init {
            start()
        }

        private fun newScope() = test.backgroundScope.coroutineContext.let { CoroutineScope(it + Job(it.job)) }

        private fun start() {
            val alarm = SosAlarm(
                phone.sos.ringing, isAppOpen(visible, phone.isRecording), siren, google, phone.settings, scope,
            )
            val notices = Notices(
                phone.sos, phone.squads, phone.database.chatDao(), chat, alarm, visible, phone.settings, board, scope,
                phone.now,
            )
            signals = PushSignals(
                phone.sos, phone.squads, alarm, notices, board, isAppOpen(visible, phone.isRecording), visible, scope,
                phone.now,
            )
            test.runCurrent()
        }

        /** Android has stopped the closed app. A signal starts it again. */
        fun restart() {
            scope.cancel()
            siren.rings = false
            siren.isHolding = false
            scope = newScope()
            phone.restart()
            start()
        }

        fun close() {
            visible.value = false
            phone.active.value = false
            test.seconds(6)
        }

        fun open() {
            visible.value = true
            phone.active.value = true
            test.seconds(2)
        }

        fun signal(kind: PushKind, at: Long = phone.now()) {
            scope.launch { signals.received(PushSignal(kind, at)) }
            test.runCurrent()
        }

        fun texts() = board.all.values.toList()
    }

    private fun TestScope.seconds(count: Long) {
        advanceTimeBy(count * 1000)
        runCurrent()
    }

    private fun Phone.room() = squads.roomIds.first()
    private suspend fun Phone.write(text: String, roomId: String = room()) {
        chat.send(roomId, text)
    }

    /** Asha has the app open. Ravi's is closed. */
    private suspend fun TestScope.pair(server: FakeServer = server()): Pair<Phone, Bell> {
        val (asha, ravi) = squadOf(server, "Ravi")
        return asha to Bell(this, ravi).also { it.close() }
    }

    private fun helpFrom(bell: Bell) = bell.texts().filterIsInstance<Notice.NeedsHelp>().map { it.name to it.squad }

    // SOS

    @Test
    fun `the alarm of a closed app starts at once, and the name replaces the general text`() = runTest {
        val server = server()
        val (asha, ravi) = pair(server)
        asha.sos.start()
        seconds(2)
        assertFalse("nothing wakes a closed app but a signal", ravi.siren.rings)

        server.storedDelayMillis = 3_000
        ravi.signal(PushKind.Sos)
        assertTrue(ravi.siren.rings)
        assertTrue(ravi.siren.isHolding)
        assertEquals(listOf(Notice.General.Sos), ravi.texts())
        seconds(8)
        assertEquals(listOf("Asha" to "Friends"), helpFrom(ravi))
        assertEquals(1, ravi.texts().size)
        assertTrue(ravi.siren.rings)
        assertEquals("the alarm must not start again with the name", 1, ravi.siren.starts)
    }

    @Test
    fun `a closed app rings for three minutes, and again with the next signal until it was seen`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        ravi.signal(PushKind.Sos)
        seconds(CLOSED_ALARM_SECONDS - 5)
        assertTrue(ravi.siren.rings)
        seconds(10)
        assertFalse(ravi.siren.rings)
        assertFalse(ravi.siren.isHolding)
        assertEquals(1, helpFrom(ravi).size)

        seconds(120)
        ravi.signal(PushKind.Sos)
        assertTrue(ravi.siren.rings)
        ravi.phone.sos.seen(ravi.phone.sos.alerts.value.single())
        seconds(1)
        assertFalse(ravi.siren.rings)
        assertEquals(emptyList<Notice>(), ravi.texts())

        seconds(300)
        ravi.signal(PushKind.Sos)
        seconds(2)
        assertEquals("it was seen", 2, ravi.siren.starts)
        assertEquals("a signal to a closed app shows something", 1, helpFrom(ravi).size)
        assertEquals(Manner.Quiet, ravi.board.log.last().second)
    }

    @Test
    fun `two signals for one SOS give one alarm`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        ravi.signal(PushKind.Sos)
        ravi.signal(PushKind.Sos)
        seconds(3)
        assertEquals(1, ravi.siren.starts)
        assertEquals(1, ravi.texts().size)
    }

    @Test
    fun `two shared squads give one alarm`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        asha.squads.create("Family", 1)
        runCurrent()
        val family = asha.squads.roomIds.last()
        letIn(ravi, asha, asha.inSquad(family).invite)
        val bell = Bell(this, ravi).also { it.close() }
        asha.sos.start()
        seconds(2)
        bell.signal(PushKind.Sos)
        seconds(1)
        bell.signal(PushKind.Sos)
        seconds(3)
        assertEquals(1, bell.siren.starts)
        assertEquals(1, bell.texts().size)
    }

    @Test
    fun `an app that is connected rings once, also if the signal comes too`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val bell = Bell(this, ravi).also { it.open() }
        asha.sos.start()
        seconds(2)
        assertTrue(bell.siren.rings)
        assertFalse("an open app needs no service", bell.siren.isHolding)
        bell.signal(PushKind.Sos)
        seconds(2)
        assertEquals(1, bell.siren.starts)
        assertEquals(1, bell.texts().size)
        ravi.sos.seen(ravi.sos.alerts.value.single())
        seconds(1)
        assertFalse(bell.siren.rings)
        bell.signal(PushKind.Sos)
        seconds(2)
        assertEquals(1, bell.siren.starts)
    }

    @Test
    fun `whoever leaves the app during the alarm still hears it`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val bell = Bell(this, ravi).also { it.open() }
        asha.sos.start()
        seconds(2)
        bell.google.allowed = false
        bell.siren.mayHold = false
        bell.close()
        assertTrue(bell.siren.rings)
        seconds(CLOSED_ALARM_SECONDS)
        assertFalse(bell.siren.rings)
    }

    @Test
    fun `the app is stopped at any moment and still gives one alarm for each signal`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        ravi.signal(PushKind.Sos)
        seconds(2)
        ravi.restart()
        assertFalse("the alarm was given", ravi.siren.rings)
        assertEquals(1, helpFrom(ravi).size)
        ravi.signal(PushKind.Sos)
        assertTrue(ravi.siren.rings)
        assertEquals(1, helpFrom(ravi).size)
    }

    @Test
    fun `an old SOS makes no noise`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        asha.server.goOffline()
        seconds(11 * 60)
        ravi.signal(PushKind.Sos, at = ravi.phone.now() - 11 * 60)
        seconds(2)
        assertEquals(0, ravi.siren.starts)
        assertEquals("Asha", (ravi.texts().single() as Notice.OldSos).name)
    }

    @Test
    fun `when it is over the text changes and the noise ends`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        ravi.signal(PushKind.Sos)
        seconds(2)
        asha.sos.end()
        seconds(2)
        ravi.signal(PushKind.SosNews)
        seconds(2)
        assertFalse(ravi.siren.rings)
        assertEquals("Asha", (ravi.texts().single() as Notice.SosOver).name)
        assertEquals(Manner.Quiet, ravi.board.log.last().second)

        // A late signal for the same SOS.
        ravi.signal(PushKind.Sos, at = ravi.phone.now() - 10)
        seconds(2)
        assertEquals(1, ravi.siren.starts)
        ravi.board.wipeAway()
        ravi.restart()
        assertEquals("it is told once", emptyList<Notice>(), ravi.texts())
    }

    @Test
    fun `two SOS at the same time neither hide nor end each other`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val bell = Bell(this, ravi).also { it.close() }
        asha.sos.start()
        seconds(2)
        bell.signal(PushKind.Sos)
        seconds(2)
        ravi.sos.seen(ravi.sos.alerts.value.single())
        seconds(1)
        assertFalse(bell.siren.rings)
        meera.sos.start()
        seconds(2)
        bell.signal(PushKind.Sos)
        seconds(2)
        assertTrue("the second one is new", bell.siren.rings)
        assertTrue("Meera" in helpFrom(bell).map { it.first })
        asha.sos.end()
        seconds(2)
        bell.signal(PushKind.SosNews)
        seconds(2)
        assertTrue("the end of one must not end the other", bell.siren.rings)
        assertTrue("Meera" in helpFrom(bell).map { it.first })
        assertTrue(bell.texts().any { it is Notice.SosOver && it.name == "Asha" })
    }

    @Test
    fun `without signal the general alarm rings and stays, and the name comes later`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        ravi.phone.server.goOffline()
        ravi.signal(PushKind.Sos)
        seconds(30)
        assertTrue(ravi.siren.rings)
        assertEquals(listOf(Notice.General.Sos), ravi.texts())
        assertEquals("one heads-up", 1, ravi.board.log.size)
        ravi.phone.server.goOnline()
        seconds(12)
        assertEquals(listOf("Asha" to "Friends"), helpFrom(ravi))
        assertEquals(1, ravi.texts().size)
        assertEquals(1, ravi.siren.starts)
    }

    @Test
    fun `after an SOS that was seen, a signal that cannot be looked up still rings`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val bell = Bell(this, ravi).also { it.close() }
        asha.sos.start()
        seconds(2)
        bell.signal(PushKind.Sos)
        seconds(2)
        ravi.sos.seen(ravi.sos.alerts.value.single())
        seconds(1)
        assertFalse(bell.siren.rings)

        meera.sos.start()
        seconds(2)
        ravi.server.goOffline()
        bell.signal(PushKind.Sos)
        seconds(5)
        assertTrue("it can be a new one", bell.siren.rings)
        assertTrue(Notice.General.Sos in bell.texts())
        ravi.server.goOnline()
        seconds(12)
        assertTrue("Meera" in helpFrom(bell).map { it.first })
        assertTrue(bell.siren.rings)
    }

    @Test
    fun `the general alarm ends after three minutes, and its text goes when the app has looked`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        asha.sos.end()
        seconds(2)
        ravi.phone.server.goOffline()
        ravi.signal(PushKind.Sos)
        seconds(CLOSED_ALARM_SECONDS + 20)
        assertFalse(ravi.siren.rings)
        assertEquals(listOf(Notice.General.Sos), ravi.texts())
        ravi.phone.server.goOnline()
        ravi.open()
        seconds(12)
        assertFalse(Notice.General.Sos in ravi.texts())
    }

    @Test
    fun `if Android refuses to keep the app running, it plays the alarm itself`() = runTest {
        val server = server()
        val (asha, ravi) = pair(server)
        ravi.siren.mayHold = false
        asha.sos.start()
        seconds(2)
        server.storedDelayMillis = 2_000
        ravi.signal(PushKind.Sos)
        assertEquals(Notice.General.Sos to Manner.Alarm, ravi.board.log.last())
        assertFalse(ravi.siren.rings)
        seconds(6)
        assertEquals(1, helpFrom(ravi).size)
        assertTrue(ravi.board.log.any { it.first is Notice.NeedsHelp && it.second == Manner.Alarm })
    }

    @Test
    fun `an SOS that is found while looking for a message rings too`() = runTest {
        val (asha, ravi) = pair()
        asha.sos.start()
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertTrue(ravi.siren.rings)
        assertEquals(1, helpFrom(ravi).size)
    }

    @Test
    fun `a muted squad still gets an SOS, and a switched off kind stays silent`() = runTest {
        val (asha, ravi) = pair()
        ravi.phone.squads.setMuted(ravi.phone.room(), true)
        asha.sos.start()
        seconds(2)
        ravi.signal(PushKind.Sos)
        seconds(2)
        assertTrue(ravi.siren.rings)

        ravi.google.sosOn = false
        ravi.restart()
        ravi.signal(PushKind.Sos)
        seconds(2)
        assertFalse(ravi.siren.rings)
    }

    @Test
    fun `somebody saw my SOS`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val bell = Bell(this, asha)
        asha.sos.start()
        seconds(2)
        asha.active.value = false
        ravi.sos.seen(ravi.sos.alerts.value.single())
        seconds(3)
        assertEquals(emptyList<Notice>(), bell.texts())
        bell.signal(PushKind.SosNews)
        seconds(2)
        assertEquals("Ravi", (bell.texts().single() as Notice.SosSeen).name)
        assertFalse(bell.siren.rings)
        assertEquals(1, bell.board.log.size)
    }

    @Test
    fun `news that cannot be fetched never says more than the phone knows`() = runTest {
        val (asha, ravi) = pair()
        ravi.phone.server.goOffline()
        ravi.signal(PushKind.SosNews)
        seconds(1)
        assertEquals(listOf(Notice.General.SosNews), ravi.texts())

        val own = Bell(this, asha)
        asha.sos.start()
        seconds(2)
        asha.server.goOffline()
        own.signal(PushKind.SosNews)
        seconds(1)
        assertTrue(Notice.General.OwnSosNews in own.texts())
    }

    // Messages

    @Test
    fun `texts and voice messages give one notification for each squad`() = runTest {
        val (asha, ravi) = pair()
        asha.write("One")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        val first = ravi.texts().single() as Notice.Messages
        val text = Notice.Messages.Kind.Any
        assertEquals(listOf("Friends", 1, listOf("Asha"), text), first.run { listOf(squad, count, names, kind) })

        asha.write("Two")
        seconds(5)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertEquals(2, (ravi.texts().single() as Notice.Messages).count)
        assertEquals("one sound a minute", 1, ravi.board.sounds())

        seconds(60)
        asha.write("Three")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertEquals(3, (ravi.texts().single() as Notice.Messages).count)
        assertEquals(2, ravi.board.sounds())
        assertFalse(ravi.siren.rings)
    }

    @Test
    fun `one photo or one place is called by its name, and different kinds are messages`() = runTest {
        val (_, ravi) = pair()
        val dao = ravi.phone.database.chatDao()
        val room = ravi.phone.room()
        val time = ravi.phone.now()
        var seq = 0
        suspend fun arrives(kind: ChatKind): Notice.Messages {
            val id = MessageId(5, 1, ++seq)
            dao.add(ChatRow(room, id, kind, time + seq, time + 1_000, isRead = false, text = "Camp"))
            seconds(1)
            return ravi.texts().single() as Notice.Messages
        }
        assertEquals(1 to Notice.Messages.Kind.Photo, arrives(ChatKind.Photo).run { count to kind })
        assertEquals(2 to Notice.Messages.Kind.Photo, arrives(ChatKind.Photo).run { count to kind })
        assertEquals(3 to Notice.Messages.Kind.Any, arrives(ChatKind.Place).run { count to kind })
        dao.markRead(room, time + seq, 1, seq)
        seconds(1)
        assertEquals(1 to Notice.Messages.Kind.Place, arrives(ChatKind.Place).run { count to kind })
        assertFalse("never the words", "Camp" in ravi.board.log.toString())
    }

    @Test
    fun `what is said about photos is left alone`() = runTest {
        val (asha, ravi) = pair()
        val photos = Notice.Photos(ravi.phone.room(), "Friends", 4, Notice.Photos.Until.Tomorrow)
        ravi.board.show(photos, Manner.Normal)
        asha.write("One")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertTrue(photos in ravi.texts())
        assertEquals(2, ravi.texts().size)
    }

    @Test
    fun `a new start of the app does not repeat what was shown`() = runTest {
        val (asha, ravi) = pair()
        asha.write("One")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        ravi.board.wipeAway()
        ravi.restart()
        seconds(2)
        assertEquals(emptyList<Notice>(), ravi.texts())
        asha.write("Two")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertEquals(2, (ravi.texts().single() as Notice.Messages).count)
    }

    @Test
    fun `a slow server gives the general text first, which goes when the message is there`() = runTest {
        val server = server()
        val (asha, ravi) = pair(server)
        asha.write("One")
        seconds(2)
        server.storedDelayMillis = 2_200
        ravi.signal(PushKind.Message)
        advanceTimeBy(4_100)
        assertEquals(listOf(Notice.General.Message), ravi.texts())
        seconds(6)
        assertTrue(ravi.texts().single() is Notice.Messages)
        assertEquals("one sound", 1, ravi.board.log.count { it.second == Manner.Normal })
    }

    @Test
    fun `a muted squad shows no message, but a request to join`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val bell = Bell(this, asha)
        asha.squads.setMuted(asha.room(), true)
        bell.close()
        ravi.write("One")
        seconds(2)
        bell.signal(PushKind.Message)
        seconds(2)
        assertEquals(emptyList<Notice>(), bell.texts())

        val meera = Phone(this, server, "Meera")
        meera.squads.ask(asha.invite())
        bell.signal(PushKind.Request)
        seconds(2)
        val request = bell.texts().single() as Notice.WantsToJoin
        assertEquals("Meera" to "Friends", request.name to request.squad)

        bell.restart()
        bell.signal(PushKind.Request)
        seconds(2)
        assertEquals("it is told once", 1, bell.board.log.count { it.first is Notice.WantsToJoin })
        assertEquals(1, bell.texts().size)

        bell.open()
        asha.squads.accept(asha.room(), asha.requests().single())
        seconds(31)
        assertEquals("answered", emptyList<Notice>(), bell.texts())
    }

    @Test
    fun `an open chat shows none, and elsewhere in the app they are quiet`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val bell = Bell(this, ravi).also { it.open() }
        bell.chat.shown(ravi.room())
        asha.write("One")
        seconds(2)
        assertEquals(0, bell.board.log.size)
        bell.chat.left(ravi.room())
        asha.write("Two")
        seconds(2)
        assertEquals(Manner.Quiet, bell.board.log.single().second)
    }

    @Test
    fun `it goes away when the messages are read, or the squad is left`() = runTest {
        val (asha, ravi) = pair()
        asha.write("One")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertEquals(1, ravi.texts().size)
        ravi.open()
        val dao = ravi.phone.database.chatDao()
        val row = dao.firstUnread(ravi.phone.room())
        ravi.phone.chat.seen(ravi.phone.room(), checkNotNull(row).id)
        seconds(2)
        assertEquals(emptyList<Notice>(), ravi.texts())

        ravi.close()
        asha.write("Two")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        assertEquals(1, ravi.texts().size)
        ravi.open()
        ravi.phone.leave()
        seconds(2)
        assertEquals(emptyList<Notice>(), ravi.texts())
    }

    @Test
    fun `a report of a member changes no notification, so none is worked out anew`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val bell = Bell(this, ravi).also { it.open() }
        asha.write("One")
        seconds(5)
        val heard = checkNotNull(ravi.members().getValue("Asha").lastSeen)
        val looks = bell.board.looks
        seconds(65)
        assertTrue("a report came", checkNotNull(ravi.members().getValue("Asha").lastSeen) > heard)
        assertEquals(looks, bell.board.looks)
    }

    @Test
    fun `a new name of the sender or the squad shows at once, and muting takes the text away`() = runTest {
        val (asha, ravi) = pair()
        asha.write("One")
        seconds(2)
        ravi.signal(PushKind.Message)
        seconds(2)
        val room = ravi.phone.room()
        val members = ravi.phone.database.memberDao()
        members.save(members.all(room).map { it.copy(name = "Asha K") })
        seconds(1)
        assertEquals(listOf("Asha K"), (ravi.texts().single() as Notice.Messages).names)
        ravi.phone.database.squadCardDao().setLook(room, "Hampta", 1)
        seconds(1)
        assertEquals("Hampta", (ravi.texts().single() as Notice.Messages).squad)
        ravi.phone.squads.setMuted(room, true)
        seconds(1)
        assertEquals(emptyList<Notice>(), ravi.texts())
    }

    @Test
    fun `live talks, reactions and read notes give none`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        val bell = Bell(this, ravi).also { it.open() }
        bell.close()
        val room = asha.room()
        asha.squads.queue(room, Content.VoiceClip(7, listOf(OpusPacket(byteArrayOf(1)))), asha.now())
        seconds(3)
        bell.signal(PushKind.Message)
        seconds(3)
        assertEquals(emptyList<Notice>(), bell.texts())
    }

    @Test
    fun `the test alarm rings for a moment and is no SOS`() = runTest {
        val (_, ravi) = pair()
        ravi.signal(PushKind.Test)
        assertTrue(ravi.siren.rings)
        assertEquals(listOf<Notice>(Notice.Test), ravi.texts())
        seconds(TEST_ALARM_SECONDS + 1)
        assertFalse(ravi.siren.rings)
        assertFalse(ravi.siren.isHolding)

        ravi.signal(PushKind.Test)
        ravi.signals.endTest()
        assertFalse(ravi.siren.rings)
        assertEquals(emptyList<Notice>(), ravi.texts())
    }

    @Test
    fun `a signal has exactly a kind and a time`() {
        assertEquals(PushSignal(PushKind.SosNews, 5), PushSignal.of(mapOf("kind" to "sos_news", "at" to "5")))
        assertEquals(null, PushSignal.of(mapOf("kind" to "new", "at" to "5")))
        assertEquals(null, PushSignal.of(mapOf("kind" to "sos")))
    }

    // Treks

    private fun Phone.start(vararg asked: Phone) {
        squads.chooseCompany(TrekCompany.OneSquad(room()), asked.map { it.store.senderId(room()) }.toSet())
        isRecording.value = true
    }

    private fun Phone.finish() {
        squads.chooseCompany(null)
        isRecording.value = false
    }

    private fun question(isAsked: Boolean, name: String = "Asha", room: String) =
        Notice.TrekStarts(room, "Friends", name, isAsked)

    @Test
    fun `whoever is asked hears it and the others only see it`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val bells = listOf(ravi, meera).map { Bell(this, it).also { bell -> bell.close() } }
        asha.start(ravi)
        seconds(2)
        for (bell in bells) bell.signal(PushKind.Trek)
        seconds(2)
        assertEquals(question(true, room = ravi.room()) to Manner.Normal, bells[0].board.log.single())
        assertEquals(question(false, room = ravi.room()) to Manner.Quiet, bells[1].board.log.single())
        assertEquals(0, bells[0].siren.starts)
        bells[0].signal(PushKind.Trek)
        seconds(2)
        assertEquals("once is enough", 1, bells[0].board.log.size)
        bells[0].restart()
        seconds(2)
        assertEquals("a new start of the app makes no second sound", 1, bells[0].board.sounds())
    }

    @Test
    fun `the question goes away when it was answered or the trek is over`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val (first, second) = listOf(ravi, meera).map { Bell(this, it).also { bell -> bell.close() } }
        asha.start(ravi, meera)
        seconds(2)
        first.signal(PushKind.Trek)
        second.signal(PushKind.Trek)
        seconds(2)
        assertEquals(1, first.texts().size)
        ravi.treks.notComing(ravi.room())
        seconds(1)
        assertEquals(emptyList<Notice>(), first.texts())
        asha.finish()
        seconds(2)
        meera.squads.fetchOnce(listOf(Lane.Written))
        seconds(1)
        assertEquals(emptyList<Notice>(), second.texts())
    }

    @Test
    fun `a late question is silent and none comes for a trek that is over or a muted squad`() = runTest {
        val (asha, ravi, meera, dev) = squadOf(server(), "Ravi", "Meera", "Dev")
        val bells = listOf(ravi, meera, dev).map { Bell(this, it).also { bell -> bell.close() } }
        dev.squads.setMuted(dev.room(), true)
        asha.start(ravi, meera, dev)
        seconds(2)
        bells[2].signal(PushKind.Trek)
        seconds(61 * 60)
        bells[0].signal(PushKind.Trek)
        seconds(2)
        assertEquals(listOf(Manner.Quiet), bells[0].board.log.map { it.second })
        asha.finish()
        seconds(2)
        bells[1].signal(PushKind.Trek)
        seconds(10)
        assertEquals(0, bells[1].board.log.size)
        assertEquals(0, bells[2].board.log.size)
    }

    @Test
    fun `two who start together ask with one sound`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        val bell = Bell(this, meera).also { it.close() }
        asha.start(ravi, meera)
        ravi.start(asha, meera)
        seconds(2)
        bell.signal(PushKind.Trek)
        bell.signal(PushKind.Trek)
        seconds(3)
        assertEquals(1, bell.board.sounds())
        assertEquals(1, bell.texts().size)
        seconds(60)
        asha.finish()
        seconds(1)
        asha.start(meera)
        seconds(2)
        bell.signal(PushKind.Trek)
        seconds(2)
        assertEquals("another one within ten minutes is silent", 1, bell.board.sounds())
    }

    @Test
    fun `without signal it says silently that there is something`() = runTest {
        val (asha, ravi) = pair()
        asha.start(ravi.phone)
        seconds(2)
        ravi.phone.server.goOffline()
        ravi.signal(PushKind.Trek)
        seconds(12)
        assertEquals(listOf<Notice>(Notice.General.Trek), ravi.texts())
        assertEquals(Manner.Quiet, ravi.board.log.single().second)
        ravi.phone.server.goOnline()
        ravi.open()
        seconds(60)
        assertEquals(listOf<Notice>(question(true, room = asha.room())), ravi.texts())
    }
}
