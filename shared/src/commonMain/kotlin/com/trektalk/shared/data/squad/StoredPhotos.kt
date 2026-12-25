package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.FORMAT_VERSION
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.storedMessageId
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.message.MalformedContentException
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.message.decodeContent
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The photos that the server keeps for one squad. They are read one by one, and only when they are wanted. */
class StoredPhotos internal constructor(
    private val stored: StoredMessages,
    private val io: CoroutineContext,
    private val urgency: Urgency,
    /** Gets the newest squad keys. Throws if the phone is not in the squad any more. */
    private val refresh: suspend () -> Unit,
    /** Null if no squad key of this phone fits. */
    private val unlock: (ByteArray) -> ByteArray?,
) {
    /**
     * The JPEG that this sender has stored under [id]. Null if the server does not have it any more, or if it is
     * anything else. Throws if the server cannot be asked.
     */
    suspend fun fetch(id: String, senderId: Long): ByteArray? {
        val found = urgency.whenCalm { stored.fetchOne(id) }
        if (found == null) {
            // To a phone that was removed, the server looks empty too. This throws then.
            refreshWhole()
            return null
        }
        // The ID follows from the content, so nobody can put something else in its place.
        val message = found.message?.takeIf { storedMessageId(it) == id } ?: return null
        val header = Header.read(message) ?: return null
        val isPhoto = header.version == FORMAT_VERSION && header.typeCode == MessageType.ChatPhotoData.code
        if (!isPhoto || header.senderId != senderId) return null
        val bytes = open(message) ?: run {
            refreshWhole()
            open(message)
        } ?: return null
        return try {
            (decodeContent(MessageType.ChatPhotoData, bytes) as Content.ChatPhotoData).jpeg
        } catch (_: MalformedContentException) {
            null
        }
    }

    /** It may also make a new squad key, and must then tell the others, even if nobody waits for this photo now. */
    private suspend fun refreshWhole() = withContext(NonCancellable) { refresh() }

    private suspend fun open(message: ByteArray) = withContext(io) { unlock(message) }
}
