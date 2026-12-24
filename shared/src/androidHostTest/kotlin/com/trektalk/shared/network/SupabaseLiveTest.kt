package com.trektalk.shared.network

import android.app.Application
import com.trektalk.shared.data.squad.RequestState
import com.trektalk.shared.data.squad.SquadMember
import com.trektalk.shared.data.squad.StoredPlace
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.crypto.MessageCrypto
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.createSquadKey
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MessageSender
import com.trektalk.shared.domain.message.OpusPacket
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.storage.Lane
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.channel
import io.ktor.client.engine.okhttp.OkHttp
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The second byte of a message is its type. The server uses it to let an SOS through. */
private const val VOICE: Byte = 4
private const val SOS: Byte = 5
private const val CHAT_TEXT: Byte = 9
private const val CHAT_VOICE: Byte = 10

/**
 * Checks the real Supabase project with throwaway squads: ./gradlew :shared:testAndroidHostTest -PliveSupabase
 * One run needs about 33 anonymous sign-ins, and Supabase allows 30 an hour from one address.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SupabaseLiveTest {
    // From local.properties, and only if the live tests were asked for.
    private val url = System.getProperty("supabaseUrl").orEmpty()
    private val key = System.getProperty("supabaseKey").orEmpty()

    @Before
    fun onlyWhenAsked() {
        assumeTrue(System.getProperty("liveSupabase") == "true")
        assertTrue("local.properties has no Supabase values", url.isNotEmpty())
    }

    /** A phone with the real server and its own keys, but without the app's own checks. */
    private inner class Tester(val invite: Invite, name: String) {
        val server = SupabaseTransport(url, key, OkHttp.create(), Dispatchers.IO, MemorySessionManager())
        val keys = PhoneKeys.create()
        val lock = InviteLock(invite)
        val card = lock.sealCard(MemberCard(keys.publicKey, 1, name))
        val room = invite.roomId

        suspend fun state() = server.state(room)
        suspend fun ask() = server.ask(invite, card)
        suspend fun key() = state().let { lock.openSquadKey(it.lockedKey, it.keyVersion, keys) }

        suspend fun accept(requestId: String) {
            val state = state()
            val key = checkNotNull(lock.openSquadKey(state.lockedKey, state.keyVersion, keys))
            val card = checkNotNull(lock.openCard(state.requests.getValue(requestId)))
            server.accept(room, requestId, state.keyVersion, lock.sealSquadKey(key, state.keyVersion, card.publicKey))
        }

        suspend fun letIn(other: Tester) {
            other.ask()
            accept(state().requests.keys.last())
        }

        suspend fun remove(userId: String) {
            val state = state()
            val key = createSquadKey()
            val keys = state.members.filter { it.userId != userId }.associate {
                val card = checkNotNull(lock.openCard(it.card))
                it.userId to lock.sealSquadKey(key, state.keyVersion + 1, card.publicKey)
            }
            server.remove(room, userId, state.keyVersion, keys)
        }

        suspend fun renewKey(version: Int, members: List<SquadMember>) {
            val key = createSquadKey()
            val keys = members.associate {
                val card = checkNotNull(lock.openCard(it.card))
                it.userId to lock.sealSquadKey(key, version + 1, card.publicKey)
            }
            server.renewKey(room, version, keys)
        }
    }

    private suspend fun creator(): Tester = Tester(Invite.create(), "Asha").also {
        it.server.create(it.invite, it.card, it.lock.sealSquadKey(createSquadKey(), 1, it.keys.publicKey))
    }

    private suspend fun failure(action: suspend () -> Any?): Throwable? = try {
        action()
        null
    } catch (e: Exception) {
        e
    }

    private suspend inline fun <reified E : Exception> assertRefused(noinline action: suspend () -> Any?) {
        val failure = failure(action)
        assertTrue("${E::class.simpleName} expected, but was ${failure?.javaClass?.simpleName}", failure is E)
    }

    /** Someone with the app's public key who talks to Supabase directly. */
    private fun stranger() = createSupabaseClient(url, key) {
        httpEngine = OkHttp.create()
        defaultLogLevel = LogLevel.NONE
        install(Auth) {
            sessionManager = MemorySessionManager()
            codeVerifierCache = MemoryCodeVerifierCache()
            alwaysAutoRefresh = false
            enableLifecycleCallbacks = false
        }
        install(Postgrest)
        install(Realtime)
    }

    @Test
    fun `members reach each other live and through stored messages, until one leaves`() = runBlocking {
        val asha = creator()
        val ravi = Tester(asha.invite, "Ravi")
        asha.letIn(ravi)
        assertEquals(RequestState.Accepted, ravi.server.requestState(ravi.invite))
        assertArrayEquals(asha.key(), ravi.key())
        val fromAsha = asha.server.connect(asha.room)
        val fromRavi = ravi.server.connect(ravi.room)
        val message = ByteArray(40_000) { it.toByte() }
        try {
            val received = async { fromRavi.incoming.first() }
            val changed = async { fromRavi.changes.first() }
            fromAsha.send(message)
            fromAsha.announceChange()
            assertArrayEquals(message, withTimeout(10_000) { received.await() })
            withTimeout(10_000) { changed.await() }

            val id = UUID.randomUUID().toString()
            repeat(2) { fromAsha.store(id, message) }
            val stored = fromRavi.fetchStored(null).single()
            assertArrayEquals(message, stored.message)
            assertEquals(1, fromRavi.fetchStored(StoredPlace(stored.storedAt)).size)

            asha.server.leave(asha.room)
            assertTrue("a member who left reads nothing", fromAsha.fetchStored(null).isEmpty())
            assertEquals(Role.Creator, ravi.state().members.single().role)
        } finally {
            fromAsha.close()
            fromRavi.close()
            ravi.server.leave(ravi.room)
        }
        assertRefused<AppError.NotFound> { ravi.server.requestState(ravi.invite) }
    }

    @Test
    fun `a new key follows when somebody leaves, and new members read only what is newer`() = runBlocking {
        val asha = creator()
        val ravi = Tester(asha.invite, "Ravi")
        val meera = Tester(asha.invite, "Meera")
        val fromAsha = asha.server.connect(asha.room)
        try {
            fromAsha.store(UUID.randomUUID().toString(), byteArrayOf(1, SOS))
            asha.letIn(ravi)
            val before = asha.state()
            assertFalse("nobody has left", before.isKeyDue)
            assertRefused<AppError.Conflict.AlreadyAnswered> { asha.renewKey(before.keyVersion, before.members) }

            // Ravi came after the first message.
            val fromRavi = ravi.server.connect(ravi.room)
            assertTrue("older messages stay hidden", fromRavi.fetchStored(null).isEmpty())
            fromAsha.store(UUID.randomUUID().toString(), byteArrayOf(2, SOS))
            assertArrayEquals(byteArrayOf(2, SOS), fromRavi.fetchStored(null).single().message)
            assertEquals("the older member reads both", 2, fromAsha.fetchStored(null).size)

            asha.letIn(meera)
            val oldKey = checkNotNull(asha.key())
            val withRavi = asha.state()
            ravi.server.leave(ravi.room)
            assertTrue("he reads nothing", fromRavi.fetchStored(null).isEmpty())
            fromRavi.close()
            assertRefused<AppError.Forbidden.NotAMember> { ravi.state() }

            val state = asha.state()
            assertTrue("a new key is due", state.isKeyDue)
            assertRefused<AppError.Forbidden.NotAllowed> { meera.renewKey(state.keyVersion, state.members) }
            assertRefused<AppError.Conflict.SquadChanged> { asha.renewKey(state.keyVersion, withRavi.members) }
            asha.renewKey(state.keyVersion, state.members)
            assertFalse(asha.state().isKeyDue)
            assertArrayEquals(asha.key(), meera.key())
            assertFalse(oldKey.contentEquals(asha.key()))

            // storage-limits.sql: 60 ordinary messages an hour, and an SOS still gets through.
            val refusedAt = (1..61).firstOrNull { number ->
                failure { fromAsha.store(UUID.randomUUID().toString(), byteArrayOf(number.toByte(), VOICE)) }
                    ?.also { assertTrue("${it::class.simpleName}", it is AppError.RateLimited.TooManyMessages) } != null
            }
            assertEquals(61, refusedAt)
            fromAsha.store(UUID.randomUUID().toString(), byteArrayOf(3, SOS))
        } finally {
            fromAsha.close()
            for (phone in listOf(ravi, meera, asha)) phone.server.leave(asha.room)
        }
        assertRefused<AppError.NotFound> { asha.server.requestState(asha.invite) }
    }

    @Test
    fun `with the file for the chat, messages are told apart and older keys are kept`() = runBlocking {
        val asha = creator()
        val ravi = Tester(asha.invite, "Ravi")
        val line = asha.server.connect(asha.room)
        try {
            asha.letIn(ravi)
            assertEquals("no key was replaced yet", emptySet<Int>(), asha.state().olderKeys?.keys)
            val first = checkNotNull(asha.key())
            // As large as the longest recording that the app makes.
            val largest = Random.nextBytes(149_000).also { it[1] = CHAT_VOICE }
            val messages = mapOf(
                Lane.Urgent to byteArrayOf(1, SOS), Lane.Written to byteArrayOf(1, CHAT_TEXT), Lane.Voice to largest,
            )
            for (message in messages.values) line.store(UUID.randomUUID().toString(), message)
            for ((lane, message) in messages) assertArrayEquals(message, line.fetchStored(null, lane).single().message)
            val tooLarge = ByteArray(151_000).also { it[1] = CHAT_VOICE }
            assertRefused<AppError.Validation> { line.store(UUID.randomUUID().toString(), tooLarge) }

            // Voice has used up its 60, and text still gets through.
            repeat(59) { line.store(UUID.randomUUID().toString(), byteArrayOf(it.toByte(), VOICE)) }
            assertRefused<AppError.RateLimited.TooManyMessages> {
                line.store(UUID.randomUUID().toString(), byteArrayOf(99, VOICE))
            }
            line.store(UUID.randomUUID().toString(), byteArrayOf(2, CHAT_TEXT))

            ravi.server.leave(ravi.room)
            val state = asha.state()
            asha.renewKey(state.keyVersion, state.members)
            val older = asha.state().olderKeys.orEmpty()
            assertEquals(setOf(1), older.keys)
            assertArrayEquals(first, asha.lock.openSquadKey(older.getValue(1), 1, asha.keys))
        } finally {
            line.close()
            for (phone in listOf(ravi, asha)) phone.server.leave(asha.room)
        }
    }

    @Test
    fun `someone who was not accepted can do nothing, and a member cannot act as an admin`() = runBlocking {
        val asha = creator()
        val connection = asha.server.connect(asha.room)
        connection.store(UUID.randomUUID().toString(), byteArrayOf(1))
        val stranger = stranger()
        val ravi = Tester(asha.invite, "Ravi")
        val meera = Tester(asha.invite, "Meera")
        try {
            val wrong = Invite(asha.room, ByteArray(16), ByteArray(16))
            assertRefused<AppError.NotFound> { ravi.server.ask(wrong, ravi.card) }

            // Ravi has a real invite and asked, but nobody has accepted him.
            ravi.ask()
            assertEquals(RequestState.Waiting, ravi.server.requestState(ravi.invite))
            val request = asha.state().requests.keys.single()
            assertRefused<AppError.Forbidden.NotAMember> { ravi.state() }
            assertRefused<AppError.Forbidden.NotAMember> {
                ravi.server.accept(ravi.room, request, 1, ByteArray(10))
            }
            assertRefused<AppError.Forbidden.NotAMember> { ravi.server.decline(ravi.room, request) }
            assertRefused<AppError.Offline> { ravi.server.connect(ravi.room) }

            stranger.auth.signInAnonymously()
            for (table in listOf("squads", "squad_members", "squad_messages", "squad_requests")) {
                val rows = runCatching {
                    stranger.postgrest.from(table).select().decodeList<JsonObject>()
                }
                assertTrue(table, rows.getOrDefault(emptyList()).isEmpty())
            }
            val message = buildJsonObject {
                put("id", UUID.randomUUID().toString())
                put("squad_id", asha.room)
                put("payload", "AA==")
            }
            assertTrue(
                failure {
                    stranger.postgrest.from("squad_messages").insert(message)
                } != null,
            )
            val channel = stranger.channel("squad:${asha.room}") { isPrivate = false }
            assertNull(
                "public",
                withTimeoutOrNull(8_000) {
                    channel.subscribe(blockUntilSubscribed = true)
                },
            )

            // Now he is a member, but nothing more.
            asha.accept(request)
            asha.letIn(meera)
            val (ashaId, raviId, meeraId) = asha.state().members.map { it.userId }
            assertRefused<AppError.Forbidden.NotAllowed> {
                ravi.server.setAdmin(ravi.room, raviId, true)
            }
            assertRefused<AppError.Forbidden.NotAllowed> { ravi.remove(meeraId) }
            asha.server.setAdmin(asha.room, raviId, true)
            asha.server.setAdmin(asha.room, meeraId, true)
            assertRefused<AppError.Forbidden.NotAllowed> { ravi.remove(ashaId) }
            assertRefused<AppError.Forbidden.NotAllowed> { ravi.remove(meeraId) }

            // Removing: everyone else gets a new key, and the old one stays behind.
            val oldKey = checkNotNull(meera.key())
            asha.remove(raviId)
            assertRefused<AppError.Forbidden.NotAMember> { ravi.state() }
            assertRefused<AppError.Offline> { ravi.server.connect(ravi.room) }
            assertArrayEquals(asha.key(), meera.key())
            assertFalse(oldKey.contentEquals(meera.key()))
        } finally {
            stranger.close()
            connection.close()
            for (phone in listOf(asha, ravi, meera)) phone.server.leave(asha.room)
        }
    }

    @Test
    fun `the thirteenth phone is refused, also when two people accept at once`() = runBlocking {
        val asha = creator()
        // Ten requests can wait at once. One phone more is let in before the rest ask.
        val ravi = Tester(asha.invite, "Ravi")
        asha.letIn(ravi)
        val others = List(11) { Tester(asha.invite, "Phone $it") }
        try {
            asha.server.setAdmin(asha.room, asha.state().members[1].userId, true)
            others.take(10).map { async { it.ask() } }.awaitAll()
            assertRefused<AppError.RateLimited.TooManyWaiting> { others.last().ask() }
            val requests = asha.state().requests.keys.toList()
            for (request in requests.take(9)) asha.accept(request)
            others.last().ask()
            val lastTwo = asha.state().requests.keys.toList()
            assertEquals(2, lastTwo.size)
            val results = listOf(
                async {
                    failure { asha.accept(lastTwo[0]) }
                },
                async { failure { ravi.accept(lastTwo[1]) } },
            )
                .awaitAll()
            assertEquals(1, results.count { it == null })
            assertEquals(1, results.count { it is AppError.Conflict.SquadFull })
            assertEquals(12, asha.state().members.size)
        } finally {
            (others + asha + ravi).map {
                async { runCatching { it.server.leave(asha.room) } }
            }.awaitAll()
        }
        Unit
    }

    @Test
    fun `a 15-second talk arrives completely and without much delay`() = runBlocking {
        val asha = creator()
        val ravi = Tester(asha.invite, "Ravi")
        asha.letIn(ravi)
        val key = MessageCrypto(checkNotNull(asha.key()))
        val sender = MessageSender(key, senderId = 1, session = 1)
        val fromAsha = asha.server.connect(asha.room)
        val fromRavi = ravi.server.connect(ravi.room)
        try {
            val delays = mutableListOf<Long>()
            val sentAt = LongArray(30)
            val listening = launch {
                fromRavi.incoming.take(30).collect { message ->
                    val seq = checkNotNull(Header.read(message)).seq
                    delays += (System.nanoTime() - sentAt[seq]) / 1_000_000
                }
            }
            for (i in 0 until 30) {
                val packets = List(25) { OpusPacket(Random.nextBytes(40)) }
                sentAt[i] = System.nanoTime()
                val piece = Content.VoiceChunk(1, i, i == 29, packets)
                fromAsha.send(sender.seal(piece, System.currentTimeMillis() / 1000))
                delay(500)
            }
            withTimeout(5_000) { listening.join() }
            println("Voice delay in ms: middle ${delays.sorted()[15]}, longest ${delays.max()}")
            assertTrue("longest ${delays.max()} ms", delays.max() < 1_500)
        } finally {
            fromAsha.close()
            fromRavi.close()
            for (phone in listOf(asha, ravi)) phone.server.leave(asha.room)
        }
    }

    /** One real minute of a trek in Endurance mode, and what that means for the free plan. */
    @Test
    fun `six people share positions and talk without losing anything`() = runBlocking {
        val creator = creator()
        val phones = listOf(creator) + List(5) {
            Tester(creator.invite, "Member $it").also { tester -> creator.letIn(tester) }
        }
        val crypto = MessageCrypto(checkNotNull(creator.key()))
        val lines = phones.map { it.server.connect(it.room) }
        val senders = phones.indices.map { MessageSender(crypto, senderId = it + 1L, session = 1) }
        val received = List(6) { AtomicInteger() }
        val sent = AtomicInteger()
        try {
            val listening = lines.mapIndexed { i, line ->
                launch { line.incoming.collect { received[i].incrementAndGet() } }
            }
            suspend fun send(i: Int, content: Content) {
                lines[i].send(senders[i].seal(content, System.currentTimeMillis() / 1000))
                sent.incrementAndGet()
            }
            phones.indices.map { i ->
                launch {
                    delay(i * 1_900L)
                    repeat(4) { round ->
                        send(i, Content.Location(32.24 + i * 0.001, 77.19, 5f, 1f, 90f, 80))
                        if (round % 2 == 0) send(i, Content.Presence("Member $i", 80, emptySet()))
                        delay(12_000)
                    }
                }
            }.plus(
                launch {
                    // Two people talk for 10 seconds each.
                    for (i in listOf(1, 4)) {
                        for (piece in 0 until 20) {
                            send(
                                i,
                                Content.VoiceChunk(
                                    i.toLong(), piece, piece == 19,
                                    List(25) {
                                        OpusPacket(Random.nextBytes(40))
                                    },
                                ),
                            )
                            delay(500)
                        }
                    }
                },
            ).joinAll()
            delay(3_000)
            listening.forEach { it.cancel() }
            val ownCounts = phones.indices.map { i -> 6 + if (i == 1 || i == 4) 20 else 0 }
            assertEquals(76, sent.get())
            assertEquals(ownCounts.map { 76 - it }, received.map { it.get() })
            // Six people: positions every 12 s and reports every 30 s, each counted once sent and five times received.
            val perHour = 6 * (300 + 120) * 6
            println(
                "Six people: ${sent.get()} sent, ${received.sumOf {
                    it.get()
                }} received; $perHour an hour without talk",
            )
        } finally {
            lines.forEach { it.close() }
            for (phone in phones) phone.server.leave(phone.room)
        }
    }
}
