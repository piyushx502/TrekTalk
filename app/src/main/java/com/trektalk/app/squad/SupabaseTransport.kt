package com.trektalk.app.squad

import com.trektalk.shared.Invite
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.MemoryCodeVerifierCache
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast.BroadcastPayload
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import io.ktor.client.engine.okhttp.OkHttp
import java.io.IOException
import java.time.OffsetDateTime
import java.util.Base64
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val EVENT = "f"
private const val CONNECT_TIMEOUT_MILLIS = 15_000L
private const val UNIQUE_VIOLATION = "23505"

/** Leave [signInStorage] empty to keep the anonymous sign-in on the phone. */
class SupabaseTransport(
    private val url: String,
    private val key: String,
    signInStorage: SessionManager? = null,
) : SquadServer, Transport {
    private val engine = OkHttp.create()
    private val signInLock = Mutex()

    // Refreshing the sign-in is done in signIn(), so nothing keeps running while the squad is not in use.
    private val client = createSupabaseClient(url, key) {
        httpEngine = engine
        defaultLogLevel = LogLevel.NONE
        install(Auth) {
            alwaysAutoRefresh = false
            enableLifecycleCallbacks = false
            signInStorage?.let { sessionManager = it }
            codeVerifierCache = MemoryCodeVerifierCache() // Only other kinds of sign-in use it.
        }
        install(Postgrest)
    }

    override suspend fun create(invite: Invite) = call("create_squad", invite.toParameters())

    override suspend fun join(invite: Invite) = call("join_squad", invite.toParameters())

    override suspend fun leave(roomId: String) = call("leave_squad", buildJsonObject { put("p_squad_id", roomId) })

    override suspend fun connect(invite: Invite): Connection {
        // Members can always join again. This also repairs access if the anonymous sign-in was lost.
        join(invite)
        // The library keeps reconnecting by itself. With one client for each connection, closing it ends that.
        val live = createSupabaseClient(url, key) {
            httpEngine = engine
            defaultLogLevel = LogLevel.NONE
            accessToken = { client.auth.currentAccessTokenOrNull() }
            install(Realtime)
        }
        val connection = SupabaseConnection(invite.roomId, live.realtime) { live.close() }
        try {
            connection.open()
        } catch (e: Throwable) {
            withContext(NonCancellable) { connection.close() }
            throw e
        }
        return connection
    }

    private fun Invite.toParameters() = buildJsonObject {
        put("p_squad_id", roomId)
        put("p_join_secret", joinSecretText)
    }

    private suspend fun call(function: String, parameters: JsonObject) {
        try {
            signIn()
            client.postgrest.rpc(function, parameters)
        } catch (e: RestException) {
            throw when {
                "invalid squad or secret" in e.error -> SquadGoneException()
                "squad full" in e.error -> SquadFullException()
                e.statusCode == 429 -> TooManyRequestsException()
                else -> e
            }
        }
    }

    private suspend fun signIn() = signInLock.withLock {
        val auth = client.auth
        auth.awaitInitialization()
        val session = auth.currentSessionOrNull()
        if (session == null) {
            auth.signInAnonymously()
        } else if (session.expiresAt - Clock.System.now() < 5.minutes) {
            try {
                auth.refreshCurrentSession()
            } catch (e: RestException) {
                // Only a clear refusal means that the anonymous user is gone.
                if (e.statusCode !in setOf(400, 401, 403)) throw e
                auth.clearSession()
                auth.signInAnonymously()
            }
        }
    }

    private inner class SupabaseConnection(
        private val roomId: String,
        private val realtime: Realtime,
        private val closeClient: suspend () -> Unit,
    ) : Connection {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val received = Channel<ByteArray>(Channel.UNLIMITED)
        private val channel = realtime.channel("squad:$roomId") { isPrivate = true }
        private var token = client.auth.currentAccessTokenOrNull()

        override val incoming = received.receiveAsFlow()

        suspend fun open() {
            // Start listening before subscribing, so that no message is missed in between.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                channel.broadcastFlow(EVENT).collect { broadcast ->
                    (broadcast.payload as? BroadcastPayload.Binary)?.let { received.trySend(it.data) }
                }
            }
            withTimeoutOrNull(CONNECT_TIMEOUT_MILLIS) { channel.subscribe(blockUntilSubscribed = true) }
                ?: throw IOException("Could not connect in time")
            scope.launch {
                combine(realtime.status, channel.status) { connection, subscription ->
                    connection == Realtime.Status.CONNECTED && subscription == RealtimeChannel.Status.SUBSCRIBED
                }.first { !it }
                received.close()
            }
        }

        override suspend fun send(message: ByteArray) {
            if (channel.status.value != RealtimeChannel.Status.SUBSCRIBED) throw IOException("Not connected")
            channel.broadcast(EVENT, BroadcastPayload.Binary(message))
        }

        override suspend fun store(id: UUID, message: ByteArray) {
            try {
                client.postgrest.from("squad_messages").insert(
                    buildJsonObject {
                        put("id", id.toString())
                        put("squad_id", roomId)
                        put("payload", Base64.getEncoder().encodeToString(message))
                    },
                )
            } catch (e: RestException) {
                val code = (e as? PostgrestRestException)?.code
                if (code != UNIQUE_VIOLATION) throw e
            }
        }

        override suspend fun fetchStored(since: String?, offset: Int): List<StoredMessage> =
            client.postgrest.from("squad_messages").select(Columns.list("payload", "created_at")) {
                filter {
                    eq("squad_id", roomId)
                    since?.let { gte("created_at", it) }
                }
                order("created_at", Order.ASCENDING)
                order("id", Order.ASCENDING)
                range(offset.toLong(), offset + PAGE_SIZE - 1L)
            }.decodeList<JsonObject>().map { row ->
                val payload = row.getValue("payload").jsonPrimitive.content
                StoredMessage(
                    storedAt = OffsetDateTime.parse(row.getValue("created_at").jsonPrimitive.content).toString(),
                    message = try {
                        Base64.getDecoder().decode(payload)
                    } catch (_: IllegalArgumentException) {
                        null
                    },
                )
            }

        override suspend fun keepAlive() {
            signIn()
            val current = client.auth.currentAccessTokenOrNull()
            if (current != token) {
                token = current
                realtime.setAuth(current)
            }
        }

        override suspend fun close() {
            scope.cancel()
            received.close()
            closeClient()
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
