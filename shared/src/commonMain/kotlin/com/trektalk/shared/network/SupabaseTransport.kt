package com.trektalk.shared.network

import com.trektalk.shared.data.push.PushServer
import com.trektalk.shared.data.squad.Connection
import com.trektalk.shared.data.squad.LockedPicture
import com.trektalk.shared.data.squad.LockedPortrait
import com.trektalk.shared.data.squad.RequestState
import com.trektalk.shared.data.squad.SquadInfo
import com.trektalk.shared.data.squad.SquadMember
import com.trektalk.shared.data.squad.SquadServer
import com.trektalk.shared.data.squad.StoredMessage
import com.trektalk.shared.data.squad.StoredMessages
import com.trektalk.shared.data.squad.StoredPlace
import com.trektalk.shared.data.squad.Transport
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.hasMessageSize
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.storage.Lane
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
import io.github.jan.supabase.postgrest.query.filter.PostgrestFilterBuilder
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast.BroadcastPayload
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import io.ktor.client.engine.HttpClientEngine
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

private const val MESSAGE_EVENT = "f"
private const val CHANGE_EVENT = "c"
private const val CONNECT_TIMEOUT_MILLIS = 15_000L
private const val UNIQUE_VIOLATION = "23505"
private const val UNAUTHORIZED = 401

/**
 * The stored messages of a squad that follow [after]. Only a server with chat.sql knows the [lane], and only one with
 * photos.sql can leave out the photos.
 */
internal fun PostgrestFilterBuilder.stored(
    roomId: String, after: StoredPlace?, lane: Lane?, skipsPhotos: Boolean = false,
) {
    eq("squad_id", roomId)
    if (lane != null) {
        eq("is_urgent", lane == Lane.Urgent)
        eq("is_written", lane == Lane.Written)
        if (skipsPhotos) eq("is_photo", false)
    }
    if (after == null) return
    gte("created_at", after.storedAt)
    val id = after.id ?: return
    or {
        gt("created_at", after.storedAt)
        gt("id", id)
    }
}

/** Leave [signInStorage] empty to keep the anonymous sign-in on the phone. */
class SupabaseTransport(
    private val url: String,
    private val key: String,
    private val engine: HttpClientEngine,
    private val io: CoroutineContext,
    signInStorage: SessionManager? = null,
) : SquadServer,
    Transport,
    PushServer {
    private val signInLock = Mutex()
    private val mutableNewUsers = MutableStateFlow(0)
    override val newUsers: StateFlow<Int> = mutableNewUsers.asStateFlow()

    /**
     * The last access token that the server did not take. After the phone's clock was set back, a token looks valid for
     * long after the server has dropped it.
     */
    @Volatile
    private var refusedToken: String? = null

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

    /** Waits longer for an answer, because a voice message takes its time over a weak signal. */
    private val patientClient by lazy {
        createSupabaseClient(url, key) {
            httpEngine = engine
            defaultLogLevel = LogLevel.NONE
            requestTimeout = 60.seconds
            accessToken = { client.auth.currentAccessTokenOrNull() }
            install(Postgrest)
        }
    }

    override suspend fun create(invite: Invite, card: ByteArray, lockedKey: ByteArray) {
        call("create_squad") {
            putInvite(invite)
            put("p_card", encode(card))
            put("p_key", encode(lockedKey))
        }
    }

    override suspend fun ask(invite: Invite, card: ByteArray) {
        call("request_join") {
            putInvite(invite)
            put("p_card", encode(card))
        }
    }

    override suspend fun requestState(invite: Invite): RequestState =
        when (call("request_state") { putInvite(invite) }.jsonPrimitive.content) {
            "accepted" -> RequestState.Accepted
            "waiting" -> RequestState.Waiting
            else -> RequestState.None
        }

    override suspend fun leave(roomId: String) {
        call("leave_squad") { put("p_squad_id", roomId) }
    }

    override suspend fun state(roomId: String): SquadInfo {
        val state = call("squad_state") { put("p_squad_id", roomId) }.jsonObject
        return SquadInfo(
            ownUserId = state.text("me"),
            keyVersion = state.getValue("key_version").jsonPrimitive.int,
            lockedKey = decode(state.text("key")),
            members = state.getValue("members").jsonArray.map { it.jsonObject }.map { member ->
                SquadMember(member.text("user_id"), Role.of(member.text("role")), decode(member.text("card")))
            },
            requests = state.getValue("requests").jsonArray.map { it.jsonObject }
                .associate { it.text("id") to decode(it.text("card")) },
            // Missing until leaving-and-new-members.sql was run.
            isKeyDue = state["key_due"]?.jsonPrimitive?.booleanOrNull ?: false,
            // Missing until squad-looks.sql was run.
            look = state["look"]?.jsonPrimitive?.contentOrNull?.let(::decode),
            pictureVersion = state["picture_version"]?.jsonPrimitive?.intOrNull ?: 0,
            // Missing until chat.sql was run.
            olderKeys = (state["keys"] as? JsonArray)?.map { it.jsonObject }
                ?.associate { it.getValue("version").jsonPrimitive.int to decode(it.text("key")) },
            // Missing until photos.sql was run.
            knowsPhotos = state["photos"]?.jsonPrimitive?.booleanOrNull ?: false,
            // Missing until portraits.sql was run.
            portraits = state["portraits"]?.jsonObject?.mapValues { it.value.jsonPrimitive.long },
        )
    }

    override suspend fun accept(roomId: String, requestId: String, keyVersion: Int, lockedKey: ByteArray) {
        call("accept_request") {
            put("p_squad_id", roomId)
            put("p_request_id", requestId)
            put("p_key_version", keyVersion)
            put("p_key", encode(lockedKey))
        }
    }

    override suspend fun decline(roomId: String, requestId: String) {
        call("decline_request") {
            put("p_squad_id", roomId)
            put("p_request_id", requestId)
        }
    }

    override suspend fun remove(roomId: String, userId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>) {
        call("remove_member") {
            put("p_squad_id", roomId)
            put("p_user_id", userId)
            put("p_key_version", keyVersion)
            putKeys(lockedKeys)
        }
    }

    override suspend fun renewKey(roomId: String, keyVersion: Int, lockedKeys: Map<String, ByteArray>) {
        call("renew_key") {
            put("p_squad_id", roomId)
            put("p_key_version", keyVersion)
            putKeys(lockedKeys)
        }
    }

    override suspend fun setAdmin(roomId: String, userId: String, isAdmin: Boolean) {
        call("set_admin") {
            put("p_squad_id", roomId)
            put("p_user_id", userId)
            put("p_admin", isAdmin)
        }
    }

    override suspend fun setLook(roomId: String, look: ByteArray, picture: ByteArray?) {
        call("set_look") {
            put("p_squad_id", roomId)
            put("p_look", encode(look))
            put("p_picture", picture?.let(::encode))
        }
    }

    override suspend fun picture(roomId: String): LockedPicture? {
        val answer = call("squad_look") { put("p_squad_id", roomId) } as? JsonObject ?: return null
        val picture = answer["picture"]?.jsonPrimitive?.contentOrNull ?: return null
        return LockedPicture(answer.getValue("picture_version").jsonPrimitive.int, decode(picture))
    }

    override suspend fun setMyPicture(roomId: String, picture: ByteArray): Long = call("set_my_picture") {
        put("p_squad_id", roomId)
        put("p_picture", encode(picture))
    }.jsonPrimitive.long

    override suspend fun memberPicture(roomId: String, userId: String): LockedPortrait? {
        val answer = call("member_picture") {
            put("p_squad_id", roomId)
            put("p_user_id", userId)
        } as? JsonObject ?: return null
        return LockedPortrait(
            answer.getValue("version").jsonPrimitive.long, decode(answer.getValue("picture").jsonPrimitive.content),
        )
    }

    override suspend fun setPushAddress(address: String, muted: List<String>) {
        call("set_push_address") {
            put("p_address", address)
            putJsonArray("p_muted") { muted.forEach(::add) }
        }
    }

    override suspend fun deletePushAddress() {
        call("delete_push_address") { }
    }

    override suspend fun sendTestAlarm() {
        call("send_test_alarm") { }
    }

    override suspend fun connect(roomId: String): Connection {
        answering { signIn() }
        // The library keeps reconnecting by itself. With one client for each connection, closing it ends that.
        val live = createSupabaseClient(url, key) {
            httpEngine = engine
            defaultLogLevel = LogLevel.NONE
            accessToken = { client.auth.currentAccessTokenOrNull() }
            install(Realtime)
        }
        val connection = SupabaseConnection(roomId, live.realtime) { live.close() }
        try {
            connection.open()
        } catch (e: Throwable) {
            withContext(NonCancellable) { connection.close() }
            throw if (e is Exception && e !is CancellationException) e.toAppError() else e
        }
        return connection
    }

    private fun JsonObjectBuilder.putInvite(invite: Invite) {
        put("p_squad_id", invite.roomId)
        put("p_join_secret", invite.joinSecretText)
    }

    private fun JsonObjectBuilder.putKeys(lockedKeys: Map<String, ByteArray>) {
        putJsonObject("p_keys") { for ((member, key) in lockedKeys) put(member, encode(key)) }
    }

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content
    private fun encode(bytes: ByteArray) = Base64.encode(bytes)

    /** What cannot be decoded becomes empty, and then cannot be unlocked either. */
    private fun decode(text: String): ByteArray = try {
        Base64.decode(text)
    } catch (_: IllegalArgumentException) {
        ByteArray(0)
    }

    private suspend fun call(function: String, parameters: JsonObjectBuilder.() -> Unit): JsonElement = signedIn {
        val answer = client.postgrest.rpc(function, buildJsonObject(parameters)).data
        if (answer.isBlank()) JsonNull else Json.parseToJsonElement(answer)
    }

    /** Whatever goes wrong inside [action] becomes an [AppError]. */
    private suspend fun <T> answering(action: suspend () -> T): T = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw e.toAppError()
    }

    /** Like [answering]. If the server refuses the sign-in, the next [signIn] renews it. */
    private suspend fun <T> signedIn(action: suspend () -> T): T = answering {
        signIn()
        val token = client.auth.currentAccessTokenOrNull()
        try {
            action()
        } catch (e: RestException) {
            if (e.statusCode == UNAUTHORIZED) refusedToken = token
            throw e
        }
    }

    private suspend fun signIn() = signInLock.withLock {
        val auth = client.auth
        auth.awaitInitialization()
        val session = auth.currentSessionOrNull()
        // Once for each token: the new one is another.
        val isRefused = session != null && session.accessToken == refusedToken
        if (session == null) {
            auth.signInAnonymously()
            mutableNewUsers.update { it + 1 }
        } else if (isRefused || session.expiresAt - Clock.System.now() < 5.minutes) {
            try {
                auth.refreshCurrentSession()
            } catch (e: RestException) {
                // Only a clear refusal means that the anonymous user is gone.
                if (e.statusCode !in setOf(400, 401, 403)) throw e
                // A server that refuses everybody for a while must not cost all phones their squads.
                if (isRefused && e.statusCode == UNAUTHORIZED) throw e
                auth.clearSession()
                auth.signInAnonymously()
                mutableNewUsers.update { it + 1 }
            }
        }
    }

    override fun stored(roomId: String): StoredMessages = SupabaseMessages(roomId)

    private inner class SupabaseMessages(private val roomId: String) : StoredMessages {
        override suspend fun fetchStored(
            after: StoredPlace?, lane: Lane?, limit: Int, skipsPhotos: Boolean,
        ): List<StoredMessage> = signedIn {
            // Missed SOS messages are small too, and the connection waits for them.
            val reader = if (lane == Lane.Urgent) client else patientClient
            reader.postgrest.from("squad_messages").select(columns) {
                filter { stored(roomId, after, lane, skipsPhotos) }
                order("created_at", Order.ASCENDING)
                order("id", Order.ASCENDING)
                limit(limit.toLong())
            }.decodeList<JsonObject>().map(::read)
        }

        override suspend fun fetchOne(id: String): StoredMessage? = signedIn {
            patientClient.postgrest.from("squad_messages").select(columns) {
                filter {
                    eq("squad_id", roomId)
                    eq("id", id)
                }
            }.decodeList<JsonObject>().firstOrNull()?.let(::read)
        }

        private val columns = Columns.list("id", "payload", "created_at")

        private fun read(row: JsonObject) = StoredMessage(
            Instant.parse(row.text("created_at")).toString(), readMessage(row.text("payload")), row.text("id"),
        )

        private fun readMessage(text: String): ByteArray? = try {
            Base64.decode(text)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private inner class SupabaseConnection(
        private val roomId: String,
        private val realtime: Realtime,
        private val closeClient: suspend () -> Unit,
    ) : Connection,
        StoredMessages by stored(roomId) {
        private val scope = CoroutineScope(SupervisorJob() + io)
        private val received = Channel<ByteArray>(MAX_BUFFERED_MESSAGES, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        private val channel = realtime.channel("squad:$roomId") { isPrivate = true }
        private var token = client.auth.currentAccessTokenOrNull()

        private val changed = Channel<Unit>(Channel.CONFLATED)
        override val incoming = received.receiveAsFlow()
        override val changes = changed.receiveAsFlow()

        suspend fun open() {
            // Start listening before subscribing, so that no message is missed in between.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                channel.broadcastFlow(MESSAGE_EVENT).collect { broadcast ->
                    (broadcast.payload as? BroadcastPayload.Binary)?.data
                        ?.takeIf(::hasMessageSize)
                        ?.let(received::trySend)
                }
            }
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                channel.broadcastFlow(CHANGE_EVENT).collect { changed.trySend(Unit) }
            }
            withTimeoutOrNull(CONNECT_TIMEOUT_MILLIS) {
                channel.subscribe(blockUntilSubscribed = true)
            }
                ?: throw AppError.Offline()
            scope.launch {
                combine(realtime.status, channel.status) { connection, subscription ->
                    connection == Realtime.Status.CONNECTED && subscription == RealtimeChannel.Status.SUBSCRIBED
                }.first { !it }
                received.close()
            }
        }

        override suspend fun send(message: ByteArray) = broadcast(MESSAGE_EVENT, message)

        override suspend fun announceChange() = broadcast(CHANGE_EVENT, byteArrayOf(0))

        private suspend fun broadcast(event: String, bytes: ByteArray) = answering {
            if (channel.status.value != RealtimeChannel.Status.SUBSCRIBED) throw AppError.Offline()
            channel.broadcast(event, BroadcastPayload.Binary(bytes))
        }

        override suspend fun store(id: String, message: ByteArray): Unit = signedIn {
            // An SOS is small, and must be tried again soon.
            val sender = if (message.size > LARGE_BYTES) patientClient else client
            try {
                sender.postgrest.from("squad_messages").insert(
                    buildJsonObject {
                        put("id", id)
                        put("squad_id", roomId)
                        put("payload", Base64.encode(message))
                    },
                )
            } catch (e: PostgrestRestException) {
                // It was stored before.
                if (e.code != UNIQUE_VIOLATION) throw e
            }
        }

        override suspend fun keepAlive() = answering {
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
            changed.close()
            closeClient()
        }
    }

    private companion object {
        const val LARGE_BYTES = 10_000
        const val MAX_BUFFERED_MESSAGES = 256
    }
}
