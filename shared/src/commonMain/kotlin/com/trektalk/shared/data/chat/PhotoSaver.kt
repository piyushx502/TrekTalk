package com.trektalk.shared.data.chat

import com.trektalk.shared.domain.message.MessageId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** For a phone without a gallery. */
object NoAlbums : PhotoAlbums {
    override suspend fun save(album: String, jpeg: ByteArray, time: Long): String? = null
    override suspend fun has(saved: String): Boolean = false
}

/** Puts photos of the chats into the gallery, into one album for each squad. */
class PhotoSaver(private val chats: Chats, private val albums: PhotoAlbums) {
    /** Two at once would both find that a photo is not saved yet. */
    private val lock = Mutex()

    /** [failed] counts photos that could not be loaded or for which the phone has no room. */
    data class Result(val saved: Int, val failed: Int)

    /** False if it could not be saved. A photo that is still in the gallery is not saved again. */
    suspend fun save(roomId: String, squad: String, id: MessageId, time: Long): Boolean = lock.withLock {
        if (chats.savedPhoto(roomId, id)?.let { albums.has(it) } == true) return true
        val jpeg = chats.photo(roomId, id) ?: run {
            chats.loadPhoto(roomId, id)
            chats.photo(roomId, id)
        } ?: return false
        val saved = albums.save(albumOf(squad), jpeg, time) ?: return false
        chats.photoSaved(roomId, id, saved)
        true
    }

    /** All that were not saved yet, or with [until] only those that were sent before this time. */
    suspend fun saveAll(roomId: String, squad: String, until: Long = Long.MAX_VALUE): Result {
        val results = chats.photosToSave(roomId).filter { it.time < until }.map { save(roomId, squad, it.id, it.time) }
        return Result(results.count { it }, results.count { !it })
    }

    companion object {
        /** The name of a folder, so it cannot have every character. */
        fun albumOf(squad: String): String {
            val clean = squad.map { if (it in "\\/:*?\"<>|" || it.isISOControl()) ' ' else it }.joinToString("")
                .replace(Regex(" +"), " ").trim().trimEnd('.', ' ')
            return if (clean.isEmpty()) "TrekTalk" else "TrekTalk $clean"
        }
    }
}
