package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.domain.crypto.sha256
import com.trektalk.shared.storage.PortraitEntity
import com.trektalk.shared.storage.TrekDatabase
import kotlin.coroutines.CoroutineContext
import kotlin.io.encoding.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gives one squad this phone's picture, and fetches the pictures of the others. Everything waits until nothing more
 * urgent needs the line, so an SOS never waits for a picture.
 */
internal class PortraitKeeper(
    private val roomId: String,
    private val server: SquadServer,
    private val lock: InviteLock,
    private val database: TrekDatabase,
    private val store: SquadStore,
    private val ownPicture: StateFlow<ByteArray?>,
    private val io: CoroutineContext,
    private val urgency: Urgency,
) {
    private class Seen(val ownUserId: String, val portraits: Map<String, Long>)

    @Volatile
    private var seen: Seen? = null
    private val news = Channel<Unit>(Channel.CONFLATED)

    private val mutableIsUnsupported = MutableStateFlow(false)

    /** The server cannot take pictures yet. */
    val isUnsupported: StateFlow<Boolean> = mutableIsUnsupported

    /** Never waits, because connecting, and with it an SOS, waits for this. */
    suspend fun update(state: SquadInfo) {
        val portraits = state.portraits
        mutableIsUnsupported.value = portraits == null
        seen = portraits?.let { Seen(state.ownUserId, it) }
        if (portraits != null) {
            withContext(io) {
                val stored = database.portraitDao()
                // Those who took theirs away, or left. That needs no line.
                for (old in stored.all(roomId).filter { it.userId !in portraits }) stored.delete(roomId, old.userId)
            }
        }
        news.trySend(Unit)
    }

    /** Never returns. [onChanged] tells the other phones to look. */
    suspend fun run(onChanged: suspend () -> Unit): Unit = coroutineScope {
        launch { ownPicture.collect { news.trySend(Unit) } }
        for (unused in news) {
            val state = seen ?: continue
            quietly { if (sendOwn(state)) onChanged() }
            fetch(state)
        }
    }

    /** True if the server has something new. */
    private suspend fun sendOwn(state: Seen): Boolean {
        val picture = ownPicture.value
        val onServer = state.portraits[state.ownUserId] ?: 0
        if (picture == null) {
            if (onServer == 0L) return false
            urgency.whenCalm { server.setMyPicture(roomId, ByteArray(0)) }
            seen = Seen(state.ownUserId, state.portraits - state.ownUserId)
            return true
        }
        val mark = Base64.encode(sha256(picture))
        // The number shows whether the server still has what was sent.
        if (onServer != 0L && store.sentPicture(roomId) == "$mark $onServer") return false
        val version = urgency.whenCalm { server.setMyPicture(roomId, lock.sealPortrait(state.ownUserId, picture)) }
        withContext(io) { store.setSentPicture(roomId, "$mark $version") }
        if (seen === state) seen = Seen(state.ownUserId, state.portraits + (state.ownUserId to version))
        return true
    }

    private suspend fun fetch(state: Seen) {
        val stored = database.portraitDao()
        val here = withContext(io) { stored.all(roomId).associate { it.userId to it.version } }
        for ((userId, version) in state.portraits) {
            if (userId == state.ownUserId || here[userId] == version) continue
            quietly {
                val locked = urgency.whenCalm { server.memberPicture(roomId, userId) }
                if (locked != null) {
                    val picture = lock.openPortrait(userId, locked.picture) ?: ByteArray(0)
                    withContext(io) { stored.save(PortraitEntity(roomId, userId, locked.version, picture)) }
                }
            }
        }
    }

    /** The squad works without pictures. The next look at the squad tries again. */
    private suspend fun quietly(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
