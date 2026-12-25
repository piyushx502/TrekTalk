package com.trektalk.shared.data.squad

import com.trektalk.shared.network.AppError
import com.trektalk.shared.storage.Lane
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Messages in one answer of the server. Those with sound are large. */
private const val PAGE_SIZE = 50
private const val VOICE_PAGE_SIZE = 5

/**
 * Between two times of looking for messages that did not arrive live. A phone that changes from Wi-Fi to mobile data
 * notices only later that nobody hears it, but what it stored in between is on the server.
 */
private const val CATCH_UP_SECONDS = 60L

/** After about a minute. */
private const val STUCK_TRIES = 6

/** The longest pause, in seconds, between two tries to connect or to read the missed SOS messages. */
internal const val LONGEST_PAUSE = 16L

/** Photos are loaded one by one, and only as the user wants. */
private val LANES = Lane.entries - Lane.Photo

internal fun endsConnection(e: Exception) = e is AppError.NotFound || e is AppError.Forbidden.NotAMember

/** The server did not give the messages. Nobody was asked for a new squad key, nor was the phone refused. */
private class NotLoaded(cause: Exception) : Exception(cause)

/** Reads what the server has stored for one squad, during an absence and whenever something did not arrive live. */
internal class CatchUp(
    private val roomId: String,
    private val store: SquadStore,
    private val io: CoroutineContext,
    private val urgency: Urgency,
    private val now: () -> Long,
    private val isQuiet: () -> Boolean,
    /** False without chat.sql. The server then cannot tell the kinds of messages apart. */
    private val knowsChat: () -> Boolean,
    /** False without photos.sql. The photos are then among the voice messages, and are ignored there. */
    private val knowsPhotos: () -> Boolean,
    /** Returns the last message that need not be read again, or null if there is none. */
    private val open: suspend (List<StoredMessage>) -> StoredMessage?,
    private val onCaughtUp: suspend () -> Unit,
    /** Something cannot be read for a while already. It is still tried again. */
    private val onStuck: () -> Unit,
) {
    /** A live message could not be opened, but the server may have a copy that can be opened later. */
    private val missedSome = Channel<Unit>(Channel.CONFLATED)

    /** Somebody stored a voice message, which is too large to send live. */
    private val voiceStored = Channel<Unit>(Channel.CONFLATED)

    /** How far one kind of message was read from the server. */
    private class Reading {
        val lock = Mutex()
        var pageSize: Int? = null
        var end: StoredPlace? = null
        var endSince = 0L

        /** Nothing that was stored at the same moment as the last message can still turn up before it. */
        var isSettled = false
    }

    private val readings = (LANES + null).associateWith { Reading() }

    fun missedSome() {
        missedSome.trySend(Unit)
    }

    fun voiceStored() {
        voiceStored.trySend(Unit)
    }

    /**
     * Reads the missed SOS messages, or everything without chat.sql. Returns false if the server cannot give them now.
     * Live messages and the own SOS may still get through then, so only other trouble may end the connection.
     */
    suspend fun isSosRead(connection: Connection): Boolean = try {
        urgency.beforePhotos { fetchMissed(connection, if (knowsChat()) Lane.Urgent else null) }
        true
    } catch (_: NotLoaded) {
        false
    }

    /** After [isSosRead] was false. Returns only after they were read. */
    suspend fun repeatSos(connection: Connection) {
        var pause = 1L
        do {
            delay(pause * 1000)
            pause = (pause * 2).coerceAtMost(LONGEST_PAUSE)
        } while (!isSosRead(connection))
    }

    /** Fails only if the connection must end. No other trouble may end it, because SOS and live talk need it. */
    suspend fun run(connection: Connection) = coroutineScope {
        launch { keepCaughtUp(connection) }
        launch { keepLookingForSos(connection) }
        launch { fetchVoice(connection) }
        Unit
    }

    private suspend fun keepCaughtUp(connection: Connection) {
        // Without chat.sql, everything was read together with the SOS messages.
        var lanes: List<Lane?> = if (knowsChat()) listOf(Lane.Written, Lane.Voice) else emptyList()
        var isRoutine = false
        while (true) {
            for (lane in lanes) read(connection, lane, isRoutine)
            onCaughtUp()
            delay(CATCH_UP_SECONDS * 1000)
            val rest = (QUIET_SECONDS - CATCH_UP_SECONDS) * 1000
            isRoutine = withTimeoutOrNull(rest) { missedSome.receive() } == null
            lanes = if (knowsChat()) LANES else listOf(null)
        }
    }

    /** An SOS repeats, but "I am safe" is sent only once. Quiet squads wait for the look at everything. */
    private suspend fun keepLookingForSos(connection: Connection) {
        while (true) {
            delay(CATCH_UP_SECONDS * 1000)
            if (knowsChat() && !isQuiet()) read(connection, Lane.Urgent, isRoutine = true)
        }
    }

    private suspend fun fetchVoice(connection: Connection) {
        while (true) {
            voiceStored.receive()
            read(connection, if (knowsChat()) Lane.Voice else null, isRoutine = true)
        }
    }

    /** Returns only after everything of this kind was read. */
    private suspend fun read(connection: Connection, lane: Lane?, isRoutine: Boolean) {
        var pause = 2L
        var tries = 0
        while (!isRead(connection, lane, isRoutine)) {
            if (++tries == STUCK_TRIES) onStuck()
            delay(pause * 1000)
            pause = (pause * 2).coerceAtMost(60)
        }
    }

    private suspend fun isRead(connection: Connection, lane: Lane?, isRoutine: Boolean): Boolean = try {
        fetchMissed(connection, lane, isRoutine)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (endsConnection(e)) throw e
        false
    }

    /**
     * Reads the stored messages of one kind, or all if [lane] is null. If it [isRoutine], nothing that this phone has
     * for sure is loaded again, because the last message can be a long recording.
     */
    suspend fun fetchMissed(connection: StoredMessages, lane: Lane?, isRoutine: Boolean = false) {
        val reading = readings.getValue(lane)
        reading.lock.withLock { fetchMissed(connection, lane, reading, isRoutine) }
    }

    private suspend fun fetchMissed(connection: StoredMessages, lane: Lane?, reading: Reading, isRoutine: Boolean) {
        // The overlap covers messages that were being stored during the last sync. Copies are ignored.
        // If the time cannot be read, everything is fetched again.
        val since = lane?.let { store.syncedUntil(roomId, it) } ?: store.syncedUntil(roomId)
        var place = since?.let(Instant::parseOrNull)?.minus(1.minutes)?.let { StoredPlace(it.toString()) }
        if (isRoutine && reading.isSettled) place = reading.end
        val startedAt = now()
        var isComplete = true
        while (true) {
            val page = fetchPage(connection, place, lane, reading)
            if (page.isEmpty()) break
            val done = open(page)
            if (done !== page.last()) isComplete = false
            if (done != null) {
                withContext(io) {
                    if (lane == null) {
                        store.setSyncedUntil(roomId, done.storedAt)
                    } else {
                        store.setSyncedUntil(roomId, lane, done.storedAt)
                    }
                }
            }
            place = page.last().place
        }
        if (place != reading.end) {
            reading.end = place
            reading.endSince = now()
        }
        reading.isSettled = isComplete && place?.id != null && startedAt - reading.endSince >= CATCH_UP_SECONDS
    }

    private suspend fun fetchPage(
        connection: StoredMessages, after: StoredPlace?, lane: Lane?, reading: Reading,
    ): List<StoredMessage> {
        val most = if (lane == Lane.Voice) VOICE_PAGE_SIZE else PAGE_SIZE
        val size = reading.pageSize ?: most
        val skipsPhotos = lane == Lane.Voice && knowsPhotos()
        return try {
            val page = if (lane == Lane.Urgent) {
                urgency.beforeNextPhoto { connection.fetchStored(after, lane, size) }
            } else {
                urgency.afterwards { connection.fetchStored(after, lane, size, skipsPhotos) }
            }
            reading.pageSize = (size * 2).coerceAtMost(most)
            page
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Perhaps it was too much for this signal.
            reading.pageSize = (size / 3).coerceAtLeast(1)
            // A new connection signs in again.
            throw if (endsConnection(e) || e is AppError.Unauthorized) e else NotLoaded(e)
        }
    }
}
