package com.trektalk.app.squad

import android.app.Application
import android.content.ContextWrapper
import androidx.room.Room
import com.trektalk.app.data.OutboxMessage
import com.trektalk.app.data.Role
import com.trektalk.app.data.TrekDatabase
import com.trektalk.shared.Content
import com.trektalk.shared.Invite
import com.trektalk.shared.MemberCard
import com.trektalk.shared.MessageCrypto
import com.trektalk.shared.MessageSender
import com.trektalk.shared.MessageType
import java.util.Base64
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SquadTest {
    private object PlainBox : SecretBox {
        override fun lock(text: String) = "locked:" + text.reversed()
        override fun unlock(locked: String) = locked.removePrefix("locked:").reversed()
    }

    private val start = 1_800_000_000L
    private val databases = mutableListOf<TrekDatabase>()

    @After
    fun close() = databases.forEach { it.close() }

    private inner class Phone(private val scope: TestScope, server: FakeServer, private val name: String) {
        val now = { start + scope.currentTime / 1000 }
        val active = MutableStateFlow(true)
        val server = server.Phone("user-$name")

        // Every phone needs its own preferences.
        val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSharedPreferences(file: String, mode: Int) = super.getSharedPreferences("$name-$file", mode)
        }
        val store = SquadStore(context, PlainBox)
        val database = Room.inMemoryDatabaseBuilder(context, TrekDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor(Runnable::run).setTransactionExecutor(Runnable::run).build()
            .also { databases += it }
        private var app = CoroutineScope(scope.backgroundScope.coroutineContext + Job(scope.backgroundScope.coroutineContext.job))
        var squads = open().also { it.setName(name) }

        private fun open() = SquadRepository(
            server, server, database, store, app, active, EmptyCoroutineContext, { 50 }, now,
        )

        /** The app is closed by Android and opened again. */
        fun restart() {
            app.cancel()
            scope.runCurrent()
            app = CoroutineScope(scope.backgroundScope.coroutineContext + Job(scope.backgroundScope.coroutineContext.job))
            squads = open()
            scope.runCurrent()
        }

        suspend fun invite() = checkNotNull(squads.invite.first())
        suspend fun members() = squads.members.first().associateBy { it.name }
        suspend fun silence(name: String) = now() - checkNotNull(members().getValue(name).lastSeen)
        suspend fun roles() = members().mapValues { it.value.role }
        suspend fun ownRole() = squads.role.first()
        suspend fun link() = squads.state.first()
        suspend fun requests() = squads.requests.first()
        fun key() = checkNotNull(store.load()).squadKeys.maxBy { it.key }.value
    }

    private fun TestScope.server() = FakeServer { currentTime / 1000 }

    private suspend fun TestScope.creator(server: FakeServer): Phone {
        val asha = Phone(this, server, "Asha")
        assertNull(asha.squads.create())
        runCurrent()
        return asha
    }

    private suspend fun TestScope.letIn(phone: Phone, by: Phone, invite: Invite) {
        assertNull(phone.squads.ask(invite))
        advanceTimeBy(31_000)
        assertNull(by.squads.accept(by.requests().single()))
        advanceTimeBy(31_000)
        assertEquals(LinkState.Connected, phone.link())
    }

    private suspend fun TestScope.squadOf(server: FakeServer, vararg names: String): List<Phone> {
        val asha = creator(server)
        return listOf(asha) + names.map { name ->
            Phone(this, server, name).also { letIn(it, asha, asha.invite()) }
        }
    }

    // Asking and answering

    @Test
    fun `asking, the same number on both phones, and being accepted`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        asha.squads.watching.value = true
        ravi.squads.watching.value = true
        assertNull(ravi.squads.ask(asha.invite()))
        assertNull("not in before the answer", ravi.squads.invite.first())
        advanceTimeBy(6_000)
        val request = asha.requests().single()
        assertEquals("Ravi", request.name)
        val shown = MemberCard(checkNotNull(ravi.squads.attempt.value).phoneKeys.publicKey, 0, "")
        assertEquals(shown.checkNumber, request.checkNumber)

        assertNull(asha.squads.accept(request))
        assertTrue(asha.requests().isEmpty())
        advanceTimeBy(6_000)
        assertEquals(LinkState.Connected, ravi.link())
        assertNull(ravi.squads.attempt.value)
        assertEquals(mapOf("Ravi" to Role.Member), asha.roles())
        assertEquals(mapOf("Asha" to Role.Creator), ravi.roles())
        assertTrue(asha.silence("Ravi") <= 6 && ravi.silence("Asha") <= 6)
        assertEquals(asha.key().toList(), ravi.key().toList())
        assertEquals(SquadProblem.AlreadyAnswered, asha.squads.decline(request))
    }

    @Test
    fun `being declined is shown, also after the app was closed, and asking again is possible`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        ravi.squads.ask(asha.invite())
        ravi.active.value = false
        advanceTimeBy(31_000)
        assertNull(asha.squads.decline(asha.requests().single()))
        ravi.restart()
        assertEquals("still waiting for all this phone knows", asha.invite(), ravi.squads.attempt.value?.invite)
        ravi.active.value = true
        runCurrent()
        assertNull(ravi.squads.attempt.value)
        assertEquals(Notice.Declined, ravi.squads.notice.value)
        ravi.restart()
        assertEquals("until it was seen", Notice.Declined, ravi.squads.notice.value)
        ravi.squads.noticeSeen()
        ravi.restart()
        assertNull(ravi.squads.notice.value)
        letIn(ravi, asha, asha.invite())
    }

    @Test
    fun `being accepted while the app is closed`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        ravi.squads.ask(asha.invite())
        ravi.active.value = false
        advanceTimeBy(31_000)
        assertNull(asha.squads.accept(asha.requests().single()))
        ravi.restart()
        ravi.active.value = true
        advanceTimeBy(1_000)
        assertEquals(LinkState.Connected, ravi.link())
    }

    @Test
    fun `cancelling without signal takes the request back later`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        ravi.squads.ask(asha.invite())
        server.loseSignal()
        ravi.squads.cancelRequest()
        assertNull(ravi.squads.attempt.value)
        server.signal = true
        advanceTimeBy(40_000)
        assertTrue(asha.requests().isEmpty())
        assertNull(ravi.squads.notice.value)
    }

    @Test
    fun `a request ends after 24 hours, or with the squad`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        asha.active.value = false
        ravi.squads.ask(asha.invite())
        advanceTimeBy(24 * 60 * 60 * 1000L + 31_000)
        assertEquals(Notice.RequestExpired, ravi.squads.notice.value)
        ravi.squads.ask(asha.invite())
        asha.squads.leave()
        asha.active.value = true
        advanceTimeBy(31_000)
        assertEquals(Notice.RequestedSquadGone, ravi.squads.notice.value)
        assertEquals(SquadProblem.SquadGone, ravi.squads.ask(Invite.create()))
    }

    @Test
    fun `asking without signal changes nothing`() = runTest {
        val server = server()
        val asha = creator(server)
        val invite = asha.invite()
        val ravi = Phone(this, server, "Ravi")
        server.loseSignal()
        assertEquals(SquadProblem.NoConnection, ravi.squads.ask(invite))
        assertNull(ravi.squads.attempt.value)
        assertEquals(SquadProblem.NoConnection, ravi.squads.create())
        assertNull(ravi.squads.invite.first())
    }

    @Test
    fun `someone in a squad stays there until they choose to switch`() = runTest {
        val server = server()
        val asha = creator(server)
        val ravi = Phone(this, server, "Ravi")
        ravi.squads.create()
        val own = ravi.invite()
        for (switch in listOf(false, true)) {
            assertNull(ravi.squads.ask(asha.invite()))
            advanceTimeBy(31_000)
            asha.squads.accept(asha.requests().single())
            advanceTimeBy(31_000)
            assertTrue(ravi.squads.canSwitch.value)
            assertEquals(own, ravi.invite())
            if (switch) ravi.squads.switchSquad() else ravi.squads.cancelRequest()
            advanceTimeBy(31_000)
            assertFalse(ravi.squads.canSwitch.value)
            assertEquals(if (switch) asha.invite() else own, ravi.invite())
            assertEquals(if (switch) setOf("Ravi") else emptySet(), asha.members().keys)
        }
        assertFalse("the old squad had nobody left", own.roomId in server.rooms)
    }

    @Test
    fun `an unreadable request is declined by itself`() = runTest {
        val server = server()
        val asha = creator(server)
        server.Phone("stranger").ask(asha.invite(), ByteArray(150))
        advanceTimeBy(31_000)
        assertTrue(asha.requests().isEmpty() && server.rooms.values.single().requests.isEmpty())
        assertEquals(LinkState.Connected, asha.link())
    }

    // Admins and removing

    @Test
    fun `admins can accept and remove members, but not each other or the creator`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        assertEquals(SquadProblem.NotAllowed, ravi.squads.setAdmin(ravi.members().getValue("Meera"), true))
        assertEquals(SquadProblem.NotAllowed, ravi.squads.remove(ravi.members().getValue("Meera")))
        for (name in listOf("Ravi", "Meera")) assertNull(asha.squads.setAdmin(asha.members().getValue(name), true))
        runCurrent()
        assertEquals("told at once", Role.Admin, ravi.ownRole())
        assertEquals(mapOf("Asha" to Role.Creator, "Meera" to Role.Admin), ravi.roles())
        for (name in listOf("Asha", "Meera")) {
            assertEquals(SquadProblem.NotAllowed, ravi.squads.remove(ravi.members().getValue(name)))
        }
        val kiran = Phone(this, server, "Kiran")
        letIn(kiran, ravi, asha.invite())
        assertNull(meera.squads.remove(meera.members().getValue("Kiran")))
        runCurrent()
        assertEquals(Notice.Removed, kiran.squads.notice.value)
        assertNull(kiran.store.load())
        assertEquals(setOf("Ravi", "Meera"), asha.members().keys)
    }

    @Test
    fun `after a removal the others have a new key and the old one is worthless`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        val oldKey = ravi.key()
        val raviCrypto = MessageCrypto(oldKey)
        val raviSender = MessageSender(raviCrypto, checkNotNull(ravi.store.load()).senderId, session = 1)
        meera.active.value = false
        runCurrent()

        // Ravi's modified app keeps its connection open, and Supabase does not notice for a while.
        val line = server.Phone("user-Ravi").connect(asha.invite().roomId)
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        runCurrent()
        assertNull(ravi.squads.invite.first())
        server.messages.clear()
        meera.active.value = true
        advanceTimeBy(200_000)
        assertEquals(LinkState.Connected, meera.link())
        assertEquals(asha.key().toList(), meera.key().toList())
        assertNotEquals(oldKey.toList(), meera.key().toList())
        assertTrue(asha.silence("Meera") <= REPORT_SECONDS)
        assertTrue(server.messages.size > 5)
        val probe = MessageCrypto(ByteArray(16))
        for (message in server.messages) assertNull(probe.relock(message, raviCrypto))

        // Nothing he sends is believed, even under somebody else's ID.
        val fake = MessageSender(raviCrypto, checkNotNull(meera.store.load()).senderId, session = 2)
        line.send(fake.seal(Content.Presence("Fake", 1, emptySet()), asha.now()))
        line.send(raviSender.seal(Content.Presence("Ravi", 1, emptySet()), asha.now()))
        advanceTimeBy(1_000)
        assertEquals(setOf("Meera"), asha.members().keys)
        assertEquals(LinkState.Connected, asha.link())
    }

    @Test
    fun `a waiting message is sent with the new key, and stored ones with the old key can still be read`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        val room = asha.invite().roomId
        fun Phone.queue(id: Long) = database.messageDao().addToOutbox(
            OutboxMessage(
                squadId = room, type = MessageType.Text.code, createdAt = now(),
                message = MessageSender(MessageCrypto(key()), id, 1).seal(Content.Text("$id"), now()),
            ),
        )
        fun Phone.accepted(id: Long) = database.query("SELECT COUNT(*) FROM accepted_messages WHERE senderId = $id", null)
            .use { it.moveToFirst(); it.getInt(0) }
        meera.active.value = false
        asha.active.value = false
        runCurrent()
        asha.queue(501) // Stored with the old key while Meera is away
        asha.active.value = true
        advanceTimeBy(1_000)
        meera.queue(502) // Written by Meera with the old key while she is away
        asha.squads.remove(asha.members().getValue("Ravi"))
        advanceTimeBy(300_000)
        meera.active.value = true
        advanceTimeBy(1_000)
        assertEquals(1, meera.accepted(501))
        assertEquals(1, asha.accepted(502))
        assertTrue(meera.database.messageDao().outbox(room).isEmpty())
        assertNull(ravi.store.load())
    }

    @Test
    fun `someone removed while offline finds out later and keeps nothing`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        asha.squads.remove(asha.members().getValue("Ravi"))
        ravi.restart()
        ravi.active.value = true
        advanceTimeBy(1_000)
        assertEquals(Notice.Removed, ravi.squads.notice.value)
        assertNull(ravi.store.load())
        assertTrue(ravi.store.leaving.isEmpty())
        ravi.restart()
        assertNull(ravi.squads.invite.first())
        assertEquals(Notice.Removed, ravi.squads.notice.value)
        letIn(ravi, asha, asha.invite())
    }

    @Test
    fun `changes by two admins at the same moment`() = runTest {
        val server = server()
        val (asha, ravi, meera) = squadOf(server, "Ravi", "Meera")
        asha.squads.setAdmin(asha.members().getValue("Ravi"), true)
        runCurrent()
        val kiran = Phone(this, server, "Kiran")
        kiran.squads.ask(asha.invite())
        advanceTimeBy(31_000)
        // Ravi removes Meera while Asha accepts Kiran, so Asha's phone has to use the new key.
        val request = asha.requests().single()
        server.beforeChange = { assertNull(ravi.squads.remove(ravi.members().getValue("Meera"))) }
        assertNull(asha.squads.accept(request))
        advanceTimeBy(31_000)
        assertEquals(setOf("Asha", "Ravi"), kiran.members().keys)
        assertEquals(asha.key().toList(), kiran.key().toList())
        assertNull(meera.store.load())
        // Kiran leaves while Asha removes Ravi, so the keys she prepared no longer fit.
        server.beforeChange = { server.Phone("user-Kiran").leave(asha.invite().roomId) }
        assertNull(asha.squads.remove(asha.members().getValue("Ravi")))
        assertTrue(asha.members().isEmpty())
        // Somebody else was faster.
        meera.squads.ask(asha.invite())
        advanceTimeBy(31_000)
        server.beforeChange = { server.rooms.values.single().requests.clear() }
        assertEquals(SquadProblem.AlreadyAnswered, asha.squads.accept(asha.requests().single()))
        assertTrue(asha.requests().isEmpty())
    }

    @Test
    fun `removing and accepting without signal change nothing`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val meera = Phone(this, server, "Meera")
        meera.squads.ask(asha.invite())
        advanceTimeBy(31_000)
        val request = asha.requests().single()
        server.loseSignal()
        assertEquals(SquadProblem.NoConnection, asha.squads.accept(request))
        assertEquals(SquadProblem.NoConnection, asha.squads.remove(asha.members().getValue("Ravi")))
        assertEquals(SquadProblem.NoConnection, asha.squads.setAdmin(asha.members().getValue("Ravi"), true))
        server.signal = true
        advanceTimeBy(20_000)
        assertEquals(1, server.rooms.values.single().keyVersion)
        assertEquals(setOf("Ravi"), asha.members().keys)
        assertEquals(LinkState.Connected, ravi.link())
        assertNull(asha.squads.accept(request))
    }

    @Test
    fun `when the creator leaves an admin takes over`() = runTest {
        val (asha, ravi, meera) = squadOf(server(), "Ravi", "Meera")
        asha.squads.setAdmin(asha.members().getValue("Meera"), true)
        asha.squads.leave()
        advanceTimeBy(31_000)
        assertEquals(Role.Creator, meera.ownRole())
        assertEquals(mapOf("Meera" to Role.Creator), ravi.roles())
        assertNull(asha.squads.notice.value)
    }

    // The connection

    @Test
    fun `phones report every 30 seconds and a silent one stops being online`() = runTest {
        val (asha, ravi) = squadOf(server(), "Ravi")
        advanceTimeBy(300_000)
        assertTrue(asha.silence("Ravi") <= REPORT_SECONDS)
        ravi.active.value = false
        advanceTimeBy(120_000)
        assertTrue(asha.silence("Ravi") > ONLINE_SECONDS)
    }

    @Test
    fun `after losing signal the phone retries with growing pauses and then recovers`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        server.attempts.clear()
        val lost = currentTime / 1000
        server.loseSignal()
        advanceTimeBy(70_000)
        assertEquals(LinkState.NoConnection, asha.link())
        // Both phones try at the same moments.
        assertEquals(listOf(1L, 3L, 7L, 15L, 31L, 47L, 63L), server.attempts.map { it - lost }.distinct())
        server.signal = true
        advanceTimeBy(17_000)
        assertEquals(LinkState.Connected, asha.link())
        advanceTimeBy(31_000)
        assertTrue(asha.silence("Ravi") <= REPORT_SECONDS)
        assertEquals(1, ravi.members().size)
        assertEquals("one connection per phone", 2, server.live.size)
    }

    @Test
    fun `stored messages reach a phone that was offline, exactly once`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        ravi.active.value = false
        runCurrent()
        val room = asha.invite().roomId
        val sender = MessageSender(MessageCrypto(asha.key()), senderId = 77, session = 1)
        repeat(5) { i ->
            asha.database.messageDao().addToOutbox(
                OutboxMessage(
                    squadId = room, type = MessageType.Text.code, createdAt = asha.now(),
                    message = sender.seal(Content.Text("Stored $i"), asha.now()),
                ),
            )
        }
        // The first reply is lost, so the same message is sent again.
        server.failStoreReplies = 1
        asha.active.value = false
        runCurrent()
        asha.active.value = true
        advanceTimeBy(5_000)
        assertEquals(5, server.stored.size)
        assertTrue(asha.database.messageDao().outbox(room).isEmpty())

        fun acceptedByRavi() = ravi.database.query("SELECT COUNT(*) FROM accepted_messages WHERE senderId = 77", null)
            .use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, acceptedByRavi())
        repeat(2) {
            ravi.active.value = true
            runCurrent()
            assertEquals(5, acceptedByRavi())
            ravi.active.value = false
            runCurrent()
        }
    }

    @Test
    fun `leaving works without signal and the server is told later`() = runTest {
        val server = server()
        val asha = creator(server)
        val room = asha.invite().roomId
        server.loseSignal()
        asha.squads.leave()
        runCurrent()
        assertNull(asha.squads.invite.first())
        assertNull(asha.store.load())
        assertTrue(room in server.rooms)
        server.signal = true
        advanceTimeBy(20_000)
        assertFalse(room in server.rooms)
        assertTrue(asha.store.leaving.isEmpty())
        assertTrue(server.live.isEmpty())
    }

    @Test
    fun `asking again after leaving without signal does not lead to a late leave`() = runTest {
        val server = server()
        val (asha, ravi) = squadOf(server, "Ravi")
        val before = checkNotNull(ravi.store.load()).senderId
        server.loseSignal()
        ravi.squads.leave()
        runCurrent()
        server.signal = true
        letIn(ravi, asha, asha.invite())
        advanceTimeBy(60_000)
        assertEquals(LinkState.Connected, ravi.link())
        assertEquals("the others see the same person", before, checkNotNull(ravi.store.load()).senderId)
        assertEquals(setOf("Ravi"), asha.members().keys)
    }

    @Test
    fun `a deleted squad is reported and not retried`() = runTest {
        val server = server()
        val (asha, _) = squadOf(server, "Ravi")
        server.rooms.clear()
        server.loseSignal()
        server.signal = true
        advanceTimeBy(5_000)
        assertEquals(LinkState.SquadGone, asha.link())
        val attempts = server.attempts.size
        advanceTimeBy(120_000)
        assertEquals(attempts, server.attempts.size)
    }

    @Test
    fun `nothing runs while the app is not in use`() = runTest {
        val server = server()
        val phones = squadOf(server, "Ravi")
        phones.forEach { it.active.value = false }
        runCurrent()
        val (sent, attempts) = server.sent.size to server.attempts.size
        advanceTimeBy(3_600_000)
        assertEquals(sent to attempts, server.sent.size to server.attempts.size)
        assertTrue(server.live.isEmpty())
    }

    @Test
    fun `names and keys are never readable in what is sent or saved`() = runTest {
        val server = server()
        val (asha, ravi, _) = squadOf(server, "Ravi", "Meera")
        val keys = mutableListOf(asha.key())
        asha.squads.remove(asha.members().getValue("Ravi"))
        advanceTimeBy(31_000)
        keys += asha.key()
        val link = asha.invite().toLink()
        val text = { bytes: ByteArray -> String(bytes, Charsets.ISO_8859_1) }
        for (message in server.sent.map(text)) {
            for (name in listOf("Asha", "Ravi", "Meera")) assertFalse(message.contains(name))
            for (key in keys) assertFalse(message.contains(text(key)))
        }
        val base64 = keys.map { Base64.getEncoder().encodeToString(it).trimEnd('=') }
        for (phone in listOf(asha, ravi)) {
            val saved = phone.context.getSharedPreferences("squad", 0).all.values.joinToString()
            for (secret in base64 + link.substringAfter("&k=")) assertFalse(saved.contains(secret))
        }
        for (key in base64) assertFalse("the invite has no squad key", link.contains(key))
    }
}
