package com.trektalk.shared.network

import io.github.jan.supabase.auth.MemorySessionManager
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SupabaseErrorsTest {
    private val signedIn = """{"access_token":"a.b.c","refresh_token":"r","token_type":"bearer","expires_in":3600,
        "user":{"id":"00000000-0000-0000-0000-000000000001","aud":"authenticated"}}"""

    private fun server(engine: MockEngine) =
        SupabaseTransport("https://example.test", "key", engine, EmptyCoroutineContext, MemorySessionManager())

    /** What the app makes of this answer to a question about a squad. */
    private suspend fun errorFor(status: Int, body: String): AppError {
        val engine = MockEngine { request ->
            val isSignIn = "/auth/" in request.url.toString()
            respond(
                if (isSignIn) signedIn else body,
                HttpStatusCode.fromValue(if (isSignIn) 200 else status),
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return errorOf(server(engine))
    }

    private suspend fun errorOf(server: SupabaseTransport): AppError {
        try {
            server.state("room")
        } catch (e: AppError) {
            return e
        }
        fail("no error")
        error("not reached")
    }

    private fun refusal(message: String, code: String = "P0001") = """{"code":"$code","message":"$message"}"""

    @Test
    fun `every refusal of the server becomes its own error`() = runTest {
        val expected = mapOf(
            "invalid squad or secret" to AppError.NotFound::class,
            "not a member" to AppError.Forbidden.NotAMember::class,
            "not allowed" to AppError.Forbidden.NotAllowed::class,
            "squad full" to AppError.Conflict.SquadFull::class,
            "already answered" to AppError.Conflict.AlreadyAnswered::class,
            "squad changed" to AppError.Conflict.SquadChanged::class,
            "too many waiting" to AppError.RateLimited.TooManyWaiting::class,
            "too many squads" to AppError.RateLimited.TooManySquads::class,
            "too many messages" to AppError.RateLimited.TooManyMessages::class,
            "too many tests" to AppError.RateLimited.TooManyTests::class,
            "no address" to AppError.NoAddress::class,
            "notifications not connected" to AppError.NotOnServer::class,
        )
        assertEquals(
            expected,
            expected.mapValues { (message, _) ->
                errorFor(400, refusal(message))::class
            },
        )
    }

    @Test
    fun `other answers are told apart by their status`() = runTest {
        assertTrue(errorFor(400, refusal("new row violates a check", "23514")) is AppError.Validation)
        assertTrue(errorFor(404, refusal("Could not find the function", "PGRST202")) is AppError.NotOnServer)
        assertTrue(errorFor(401, refusal("JWT expired", "PGRST301")) is AppError.Unauthorized)
        assertTrue(errorFor(429, refusal("slow down")) is AppError.RateLimited.TooManyRequests)
        assertEquals(503, (errorFor(503, refusal("overloaded")) as AppError.Server).status)
        assertTrue(errorFor(400, refusal("something new")) is AppError.Unknown)
    }

    /** A server that has dropped the first sign-in, although the phone's clock says that it is still good. */
    private inner class Accounts {
        var signUps = 0
        var renewals = 0
        var isOnline = true
        var refusesAll = false
        val transport = server(
            MockEngine { request ->
                val path = request.url.encodedPath
                val json = headersOf(HttpHeaders.ContentType, "application/json")
                when {
                    path.endsWith("/signup") -> {
                        signUps++
                        respond(signedIn, HttpStatusCode.OK, json)
                    }

                    path.endsWith("/token") -> {
                        if (!isOnline) throw IOException("no route")
                        renewals++
                        if (refusesAll) {
                            respond("""{"message":"Invalid API key"}""", HttpStatusCode.Unauthorized, json)
                        } else {
                            respond(signedIn.replace("a.b.c", "d.e.f"), HttpStatusCode.OK, json)
                        }
                    }

                    request.headers[HttpHeaders.Authorization] == "Bearer a.b.c" ->
                        respond(refusal("JWT expired", "PGRST301"), HttpStatusCode.Unauthorized, json)

                    else -> respond("null", HttpStatusCode.OK, json)
                }
            },
        )

        suspend fun leave(): AppError? = try {
            transport.leave("room")
            null
        } catch (e: AppError) {
            e
        }
    }

    @Test
    fun `a sign-in that the server refuses is renewed once, whatever the phone's clock says`() = runTest {
        val accounts = Accounts()
        assertTrue(accounts.leave() is AppError.Unauthorized)
        assertNull(accounts.leave())
        assertNull(accounts.leave())
        assertEquals(1, accounts.renewals)
        assertEquals("still the same person", 1, accounts.signUps)
        assertEquals(1, accounts.transport.newUsers.value)
    }

    @Test
    fun `without signal, or without a clear answer, nobody loses the sign-in`() = runTest {
        val accounts = Accounts()
        assertTrue(accounts.leave() is AppError.Unauthorized)
        accounts.isOnline = false
        repeat(3) { assertTrue(accounts.leave() is AppError.Offline) }
        accounts.isOnline = true
        accounts.refusesAll = true
        assertTrue(accounts.leave() is AppError.Unauthorized)
        accounts.refusesAll = false
        assertNull(accounts.leave())
        assertEquals("still the same person", 1, accounts.signUps)
    }

    @Test
    fun `no signal is not an answer`() = runTest {
        val engine = MockEngine { throw IOException("no route") }
        assertTrue(errorOf(server(engine)) is AppError.Offline)
    }
}
