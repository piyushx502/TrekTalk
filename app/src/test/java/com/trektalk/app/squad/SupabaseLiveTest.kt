package com.trektalk.app.squad

import android.app.Application
import com.trektalk.app.BuildConfig
import com.trektalk.shared.Invite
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
import io.github.jan.supabase.realtime.realtime
import io.ktor.client.engine.okhttp.OkHttp
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Checks the real Supabase project with throwaway squads: ./gradlew :app:testDebugUnitTest -PliveSupabase
 * One run needs about 20 anonymous sign-ins, and Supabase allows 30 an hour from one address.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SupabaseLiveTest {
    @Before
    fun onlyWhenAsked() {
        assumeTrue(System.getProperty("liveSupabase") == "true")
        assertTrue("local.properties has no Supabase values", BuildConfig.SUPABASE_URL.isNotEmpty())
    }

    private fun phone() =
        SupabaseTransport(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY, MemorySessionManager())

    /** Someone with the app's public key who talks to Supabase directly. */
    private fun stranger() = createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY) {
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
    fun `members reach each other live and through stored messages`() = runBlocking {
        val (asha, ravi) = phone() to phone()
        val invite = Invite.create()
        asha.create(invite)
        val fromAsha = asha.connect(invite)
        val fromRavi = ravi.connect(invite)
        val message = ByteArray(40_000) { it.toByte() }
        try {
            val received = async { fromRavi.incoming.first() }
            fromAsha.send(message)
            assertArrayEquals(message, withTimeout(10_000) { received.await() })

            val id = UUID.randomUUID()
            repeat(2) { fromAsha.store(id, message) }
            val stored = fromRavi.fetchStored(null, 0).single()
            assertArrayEquals(message, stored.message)
            assertEquals(1, fromRavi.fetchStored(stored.storedAt, 0).size)

            ravi.leave(invite.roomId)
            assertTrue("a member who left reads nothing", fromRavi.fetchStored(null, 0).isEmpty())
        } finally {
            fromAsha.close()
            fromRavi.close()
            asha.leave(invite.roomId)
        }
        assertTrue("the empty squad is gone", runCatching { asha.join(invite) }.exceptionOrNull() is SquadGoneException)
    }

    @Test
    fun `a stranger can neither read, write nor listen`() = runBlocking {
        val asha = phone()
        val invite = Invite.create()
        asha.create(invite)
        val connection = asha.connect(invite)
        connection.store(UUID.randomUUID(), byteArrayOf(1))
        val stranger = stranger()
        try {
            val wrong = Invite(invite.roomId, ByteArray(16), ByteArray(16))
            assertTrue(runCatching { phone().join(wrong) }.exceptionOrNull() is SquadGoneException)

            stranger.auth.signInAnonymously()
            for (table in listOf("squads", "squad_members", "squad_messages")) {
                val rows = runCatching { stranger.postgrest.from(table).select().decodeList<JsonObject>() }
                assertTrue(table, rows.getOrDefault(emptyList()).isEmpty())
            }
            val row = buildJsonObject {
                put("id", UUID.randomUUID().toString())
                put("squad_id", invite.roomId)
                put("payload", "AA==")
            }
            assertTrue(runCatching { stranger.postgrest.from("squad_messages").insert(row) }.isFailure)
            for (private in listOf(true, false)) {
                val channel = stranger.channel("squad:${invite.roomId}") { isPrivate = private }
                assertNull(
                    "private=$private",
                    withTimeoutOrNull(8_000) { channel.subscribe(blockUntilSubscribed = true) },
                )
                stranger.realtime.removeChannel(channel)
            }
        } finally {
            stranger.close()
            connection.close()
            asha.leave(invite.roomId)
        }
    }

    @Test
    fun `the thirteenth phone is refused, also when all join at once`() = runBlocking {
        val asha = phone()
        val invite = Invite.create()
        asha.create(invite)
        val others = List(12) { phone() }
        try {
            val results = others.map { async { runCatching { it.join(invite) }.exceptionOrNull() } }.awaitAll()
            assertEquals(11, results.count { it == null })
            assertEquals(1, results.count { it is SquadFullException })
        } finally {
            (others + asha).map { async { runCatching { it.leave(invite.roomId) } } }.awaitAll()
        }
        Unit
    }
}
