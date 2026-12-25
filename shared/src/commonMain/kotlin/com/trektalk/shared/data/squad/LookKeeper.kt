package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.InviteLock
import com.trektalk.shared.storage.SquadCard
import com.trektalk.shared.storage.TrekDatabase
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/** Keeps the name, colour and picture of one squad equal to what the server has. */
internal class LookKeeper(
    private val roomId: String,
    private val server: SquadServer,
    private val lock: InviteLock,
    private val database: TrekDatabase,
    private val io: CoroutineContext,
    private val now: () -> Long,
) {
    suspend fun update(state: SquadInfo) {
        val cards = database.squadCardDao()
        val card = withContext(io) {
            cards.add(SquadCard(roomId, now()))
            state.look?.let(lock::openLook)?.let { cards.setLook(roomId, it.name, it.color) }
            cards.find(roomId)
        }
        if (card == null || card.pictureVersion == state.pictureVersion) return
        val locked = try {
            if (state.pictureVersion == 0) null else server.picture(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return // The squad works without its picture. The next check tries again.
        }
        withContext(io) { cards.setPicture(roomId, locked?.version ?: 0, locked?.let { lock.openPicture(it.picture) }) }
    }
}
