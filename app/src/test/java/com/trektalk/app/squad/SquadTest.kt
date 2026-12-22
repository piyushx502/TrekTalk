package com.trektalk.app.squad

import android.app.Application
import androidx.room.Room
import com.trektalk.app.data.OutboxMessage
import com.trektalk.app.data.TrekDatabase
import com.trektalk.shared.Content
import com.trektalk.shared.Invite
import com.trektalk.shared.MessageCrypto
import com.trektalk.shared.MessageSender
import com.trektalk.shared.MessageType
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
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

/** Stands in for Supabase. Signal can be lost at any moment. */
private class FakeServer(private val clock: () -> Long) : SquadServer {
    var signal = true
    val rooms = mutableMapOf<String, MutableSet<Any>>()
    val stored = mutableListOf<Triple<String, UUID, Pair<String, ByteArray>>>()
    val sent = mutableListOf<ByteArray>()
    val live = mutableListOf<Line>()
    val attempts = mutableListOf<Long>()
    var failStoreReplies = 0

    fun check() { if (!signal) throw IOException("no signal") }
    override suspend fun create(invite: Invite) { check(); rooms[invite.roomId] = mutableSetOf() }
    override suspend fun join(invite: Invite) { check(); if (invite.roomId !in rooms) throw SquadGoneException() }
    override suspend fun leave(roomId: String) { check(); rooms -= roomId }

    fun loseSignal() {
        signal = false
        live.toList().forEach { it.queue.close() }
    }

    fun transport() = object : Transport {
        override suspend fun connect(invite: Invite): Connection {
            attempts += clock()
            join(invite)
            return Line(invite.roomId).also { live += it }
        }
    }

    inner class Line(private val room: String) : Connection {
        val queue = Channel<ByteArray>(Channel.UNLIMITED)
        override val incoming = queue.receiveAsFlow()
        override suspend fun send(message: ByteArray) {
            check()
            sent += message
            live.filter { it !== this && it.room == room }.forEach { it.queue.trySend(message) }
        }
        override suspend fun store(id: UUID, message: ByteArray) {
            check()
            if (stored.none { it.second == id }) {
                stored += Triple(room, id, java.time.OffsetDateTime.parse("2026-12-22T00:00:00Z").plusSeconds(clock()).toString() to message)
            }
            if (failStoreReplies-- > 0) throw IOException("reply lost")
        }
        override suspend fun fetchStored(since: String?, offset: Int): List<StoredMessage> {
            check()
            return stored.filter { it.first == room }
                .filter { since == null || java.time.OffsetDateTime.parse(it.third.first) >= java.time.OffsetDateTime.parse(since) }
                .drop(offset).take(2).map { StoredMessage(it.third.first, it.third.second) }
        }
        override suspend fun keepAlive() = check()
        override suspend fun close() { live -= this }
    }
}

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

    private inner class Phone(val scope: TestScope, server: FakeServer, name: String) {
        val now = { start + scope.currentTime / 1000 }
        val active = MutableStateFlow(true)
        // Every phone needs its own preferences, and Robolectric gives each file name its own.
        val context = object : android.content.ContextWrapper(RuntimeEnvironment.getApplication()) {
            override fun getSharedPreferences(file: String, mode: Int) = super.getSharedPreferences("$name-$file", mode)
        }
        val store = SquadStore(context, PlainBox)
        val database = Room.inMemoryDatabaseBuilder(context, TrekDatabase::class.java)
            .allowMainThreadQueries().setQueryExecutor(Runnable::run).setTransactionExecutor(Runnable::run).build()
            .also { databases += it }
        val squads = SquadRepository(
            server, server.transport(), database, store, scope.backgroundScope, active, EmptyCoroutineContext, { 50 }, now,
        ).also { it.setName(name) }

        suspend fun invite() = checkNotNull(squads.invite.first())
        suspend fun members() = squads.members.first().associate { it.name to (now() - it.lastSeen) }
    }

    private fun TestScope.server() = FakeServer { currentTime / 1000 }

    private suspend fun TestScope.twoPhones(server: FakeServer): Pair<Phone, Phone> {
        val asha = Phone(this, server, "Asha")
        val ravi = Phone(this, server, "Ravi")
        assertNull(asha.squads.create())
        runCurrent()
        assertNull(ravi.squads.join(asha.invite()))
        runCurrent()
        return asha to ravi
    }

    @Test
    fun `two phones see each other at once`() = runTest {
        val (asha, ravi) = twoPhones(server())
        assertEquals(LinkState.Connected, asha.squads.state.first())
        assertEquals(setOf("Ravi"), asha.members().keys)
        assertEquals(setOf("Asha"), ravi.members().keys)
    }

    @Test
    fun `phones report every 30 seconds and a silent one stops being online`() = runTest {
        val (asha, ravi) = twoPhones(server())
        advanceTimeBy(300_000)
        assertTrue(asha.members().getValue("Ravi") <= REPORT_SECONDS)
        ravi.active.value = false
        advanceTimeBy(120_000)
        assertTrue(asha.members().getValue("Ravi") > ONLINE_SECONDS)
    }

    @Test
    fun `after losing signal the phone retries with growing pauses and then recovers`() = runTest {
        val server = server()
        val (asha, ravi) = twoPhones(server)
        server.attempts.clear()
        server.loseSignal()
        advanceTimeBy(70_000)
        assertEquals(LinkState.NoConnection, asha.squads.state.first())
        // Both phones try at the same moments.
        assertEquals(listOf(1L, 3L, 7L, 15L, 31L, 47L, 63L), server.attempts.distinct())
        server.signal = true
        advanceTimeBy(17_000)
        assertEquals(LinkState.Connected, asha.squads.state.first())
        advanceTimeBy(31_000)
        assertTrue(asha.members().getValue("Ravi") <= REPORT_SECONDS)
        assertEquals(1, ravi.members().size)
        assertEquals("one connection per phone", 2, server.live.size)
    }

    @Test
    fun `stored messages reach a phone that was offline, exactly once`() = runTest {
        val server = server()
        val (asha, ravi) = twoPhones(server)
        ravi.active.value = false
        runCurrent()
        val sender = MessageSender(MessageCrypto(asha.invite().squadKey), senderId = 77, session = 1)
        repeat(5) { i ->
            asha.database.messageDao().addToOutbox(
                OutboxMessage(
                    squadId = asha.invite().roomId, type = MessageType.Presence.code, createdAt = asha.now(),
                    message = sender.seal(Content.Presence("Stored $i", null, emptySet()), asha.now()),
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
        assertTrue(asha.database.messageDao().outbox(asha.invite().roomId).isEmpty())

        fun acceptedByRavi() = ravi.database.query("SELECT COUNT(*) FROM accepted_messages WHERE senderId = 77", null)
            .use { it.moveToFirst(); it.getInt(0) }
        assertEquals(0, acceptedByRavi())
        ravi.active.value = true
        runCurrent()
        assertEquals(5, acceptedByRavi())
        assertEquals("Stored 4", ravi.database.memberDao().observe(ravi.invite().roomId).first().single { it.senderId == 77L }.name)
        ravi.active.value = false
        runCurrent()
        ravi.active.value = true
        runCurrent()
        assertEquals(5, acceptedByRavi())
    }

    @Test
    fun `leaving works without signal and the server is told later`() = runTest {
        val server = server()
        val asha = Phone(this, server, "Asha")
        asha.squads.create()
        runCurrent()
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
    fun `joining again after leaving without signal does not lead to a late leave`() = runTest {
        val server = server()
        val (_, ravi) = twoPhones(server)
        val invite = ravi.invite()
        val before = checkNotNull(ravi.store.load()).senderId
        server.loseSignal()
        ravi.squads.leave()
        runCurrent()
        server.signal = true
        assertNull(ravi.squads.join(invite))
        advanceTimeBy(60_000)
        assertTrue(invite.roomId in server.rooms)
        assertEquals("the others see the same person", before, checkNotNull(ravi.store.load()).senderId)
    }

    @Test
    fun `a failed join keeps the current squad`() = runTest {
        val server = server()
        val asha = Phone(this, server, "Asha")
        asha.squads.create()
        val current = asha.invite()
        assertEquals(SquadProblem.SquadGone, asha.squads.join(Invite.create()))
        server.signal = false
        assertEquals(SquadProblem.NoConnection, asha.squads.join(Invite.create()))
        assertEquals(current, asha.invite())
    }

    @Test
    fun `a deleted squad is reported and not retried`() = runTest {
        val server = server()
        val (asha, _) = twoPhones(server)
        server.rooms.clear()
        server.loseSignal()
        server.signal = true
        advanceTimeBy(5_000)
        assertEquals(LinkState.SquadGone, asha.squads.state.first())
        val attempts = server.attempts.size
        advanceTimeBy(120_000)
        assertEquals(attempts, server.attempts.size)
    }

    @Test
    fun `nothing runs while the app is not in use`() = runTest {
        val server = server()
        val (asha, ravi) = twoPhones(server)
        asha.active.value = false
        ravi.active.value = false
        runCurrent()
        val (sent, attempts) = server.sent.size to server.attempts.size
        advanceTimeBy(3_600_000)
        assertEquals(sent to attempts, server.sent.size to server.attempts.size)
        assertTrue(server.live.isEmpty())
    }

    @Test
    fun `names and keys are never readable in what is sent or saved`() = runTest {
        val server = server()
        val (asha, _) = twoPhones(server)
        val key = asha.invite().toLink().substringAfter("&k=")
        for (message in server.sent) assertFalse(String(message, Charsets.ISO_8859_1).contains("Asha"))
        val saved = asha.context.getSharedPreferences("squad", 0).all.values.joinToString()
        assertFalse(saved.contains(key))
        assertNotEquals("", saved)
    }
}
