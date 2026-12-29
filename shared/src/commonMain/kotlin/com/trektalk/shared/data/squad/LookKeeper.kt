package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.storage.SquadCard
import com.trektalk.shared.storage.TrekDatabase
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps the name, colour and picture of one squad equal to what the server has. */
internal class LookKeeper(
    private val roomId: String,
    private val server: SquadServer,
    private val lock: InviteLock,
    private val database: TrekDatabase,
    private val io: CoroutineContext,
    private val urgency: Urgency,
    private val now: () -> Long,
    store: SquadStore,
    ownPicture: StateFlow<ByteArray?>,
) {
    private val portraits = PortraitKeeper(roomId, server, lock, database, store, ownPicture, io, urgency)

    /** The server cannot take the pictures of people yet. */
    val hasNoPictures: StateFlow<Boolean> get() = portraits.isUnsupported

    /** The version of a picture that this phone does not have yet. */
    private val missing = Channel<Int>(Channel.CONFLATED)

    /** Never waits for a new picture, because connecting, and with it an SOS, waits for this. */
    suspend fun update(state: SquadInfo) {
        withContext(io) { save(state) }
        portraits.update(state)
    }

    private fun save(state: SquadInfo) {
        val cards = database.squadCardDao()
        cards.add(SquadCard(roomId, now()))
        val card = cards.find(roomId) ?: return
        val look = state.look?.let(lock::openLook)
        // Saving the same again would make everything that shows squads read them again.
        if (look != null && (look.name != card.name || look.color != card.color)) {
            cards.setLook(roomId, look.name, look.color)
        }
        if (card.pictureVersion == state.pictureVersion) return
        if (state.pictureVersion == 0) {
            cards.setPicture(roomId, 0, null)
        } else {
            missing.trySend(state.pictureVersion)
        }
    }

    /** Loads each new picture once nothing more urgent needs the line. Never returns. */
    suspend fun loadPictures(onChanged: suspend () -> Unit): Unit = coroutineScope {
        launch { portraits.run(onChanged) }
        loadSquadPicture()
    }

    private suspend fun loadSquadPicture() {
        val cards = database.squadCardDao()
        for (version in missing) {
            if (withContext(io) { cards.find(roomId) }?.pictureVersion == version) continue
            val locked = try {
                urgency.whenCalm { server.picture(roomId) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                continue // The squad works without its picture. The next check tries again.
            }
            withContext(io) {
                cards.setPicture(roomId, locked?.version ?: 0, locked?.let { lock.openPicture(it.picture) })
            }
        }
    }
}
