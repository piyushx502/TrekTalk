package com.trektalk.app.squad

import com.trektalk.app.data.Member
import com.trektalk.app.data.StoredAcceptedMessages
import com.trektalk.app.data.TrekDatabase
import com.trektalk.shared.Content
import com.trektalk.shared.Link
import com.trektalk.shared.MessageCrypto
import com.trektalk.shared.MessageReceiver
import com.trektalk.shared.MessageSender
import com.trektalk.shared.ReceivedMessage
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val REPORT_SECONDS = 30L

/** Three missed reports. */
const val ONLINE_SECONDS = 90L

enum class LinkState { Connecting, Connected, NoConnection, SquadGone }

/** Keeps one squad connected while [run] is running. Use one object for as long as the phone is in the squad. */
class SquadSession(
    private val squad: Squad,
    private val transport: Transport,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val io: CoroutineContext,
    private val batteryPercent: () -> Int?,
    private val now: () -> Long,
) {
    private val crypto = MessageCrypto(squad.invite.squadKey)
    private val sender = MessageSender(crypto, squad.senderId, session = SecureRandom().nextInt())
    private val accepted = StoredAcceptedMessages(database)
    private val receiver = MessageReceiver(crypto, squad.senderId, accepted)

    private val mutableState = MutableStateFlow(LinkState.Connecting)
    val state: StateFlow<LinkState> = mutableState.asStateFlow()

    /** Connects, and reconnects with growing pauses. Ends only when cancelled or when the squad is gone. */
    suspend fun run() {
        mutableState.value = LinkState.Connecting
        var pause = 1L
        while (true) {
            try {
                val connection = transport.connect(squad.invite)
                try {
                    pause = 1
                    stayConnected(connection)
                } finally {
                    withContext(NonCancellable) { connection.close() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: SquadGoneException) {
                mutableState.value = LinkState.SquadGone
                return
            } catch (_: Exception) {
                // No signal, or a server problem. Try again after the pause.
            }
            mutableState.value = LinkState.NoConnection
            delay(pause * 1000)
            pause = (pause * 2).coerceAtMost(16)
        }
    }

    /** Returns when the connection is lost. */
    private suspend fun stayConnected(connection: Connection) = coroutineScope {
        val work = launch {
            fetchMissed(connection)
            sendWaiting(connection)
            withContext(io) { accepted.forgetOld(now()) }
            mutableState.value = LinkState.Connected
            while (true) {
                sendPresence(connection)
                delay(REPORT_SECONDS * 1000)
                connection.keepAlive()
            }
        }
        connection.incoming.collect { message -> if (receive(message)) sendPresence(connection) }
        work.cancel()
    }

    private suspend fun fetchMissed(connection: Connection) {
        // The overlap covers messages that were being stored during the last sync. Copies are ignored.
        val since = store.syncedUntil?.let { OffsetDateTime.parse(it).minusMinutes(1).toString() }
        var offset = 0
        while (true) {
            val page = connection.fetchStored(since, offset)
            if (page.isEmpty()) return
            for (stored in page) stored.message?.let { receive(it) }
            store.syncedUntil = page.last().storedAt
            offset += page.size
        }
    }

    private suspend fun sendWaiting(connection: Connection) {
        val messages = database.messageDao()
        for (waiting in withContext(io) { messages.outbox(squad.roomId) }) {
            // The ID follows from the content, so sending again after a lost reply cannot store it twice.
            connection.store(UUID.nameUUIDFromBytes(waiting.message), waiting.message)
            connection.send(waiting.message)
            withContext(io) { messages.removeFromOutbox(waiting.id) }
        }
    }

    private suspend fun sendPresence(connection: Connection) {
        val presence = Content.Presence(store.name, batteryPercent(), setOf(Link.Internet))
        connection.send(sender.seal(presence, now()))
    }

    /** Returns true if a member just came online, who should hear from this phone right away. */
    private suspend fun receive(message: ByteArray): Boolean = withContext(io) {
        var cameOnline = false
        receiver.receive(message, now()) { cameOnline = handle(it) }
        cameOnline
    }

    private fun handle(message: ReceivedMessage): Boolean {
        // Other kinds of messages are handled by the features that send them.
        val presence = message.content as? Content.Presence ?: return false
        val members = database.memberDao()
        val lastSeen = members.lastSeen(squad.roomId, message.id.senderId)
        members.save(
            Member(squad.roomId, message.id.senderId, presence.name, presence.batteryPercent, lastSeen = now()),
        )
        return lastSeen == null || now() - lastSeen > ONLINE_SECONDS
    }
}
