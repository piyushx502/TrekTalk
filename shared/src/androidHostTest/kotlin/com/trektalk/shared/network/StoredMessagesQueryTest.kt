package com.trektalk.shared.network

import com.trektalk.shared.data.squad.StoredPlace
import com.trektalk.shared.storage.Lane
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.Parameters
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the server is asked, as described in api-contract.md. */
class StoredMessagesQueryTest {
    private suspend fun question(after: StoredPlace?, lane: Lane?, skipsPhotos: Boolean = false): Parameters {
        var asked: Parameters? = null
        val client = createSupabaseClient("https://example.supabase.co", "key") {
            httpEngine = MockEngine { request ->
                asked = request.url.parameters
                respond("[]")
            }
            install(Postgrest)
        }
        client.from("squad_messages").select { filter { stored("room", after, lane, skipsPhotos) } }
        client.close()
        return checkNotNull(asked)
    }

    @Test
    fun `a page follows the last message, not a position in the list`() = runTest {
        val asked = question(StoredPlace("2026-12-24T10:00:00.123456Z", "b"), Lane.Written)
        assertEquals("eq.room", asked["squad_id"])
        assertEquals("eq.false" to "eq.true", asked["is_urgent"] to asked["is_written"])
        assertEquals("gte.2026-12-24T10:00:00.123456Z", asked["created_at"])
        assertEquals("(created_at.gt.\"2026-12-24T10:00:00.123456Z\",id.gt.b)", asked["or"])
    }

    @Test
    fun `photos are left out of the voice messages only if the server can tell them apart`() = runTest {
        val asked = question(null, Lane.Voice, skipsPhotos = true)
        assertEquals("eq.false", asked["is_photo"])
        assertEquals("eq.false" to "eq.false", asked["is_urgent"] to asked["is_written"])
        assertNull("the column does not exist yet", question(null, Lane.Voice)["is_photo"])
    }

    @Test
    fun `a server without the file for the chat is not asked for a kind`() = runTest {
        val asked = question(StoredPlace("2026-12-24T10:00:00Z"), null)
        assertNull(asked["is_urgent"] ?: asked["is_written"] ?: asked["or"])
        assertEquals("gte.2026-12-24T10:00:00Z", asked["created_at"])
    }
}
