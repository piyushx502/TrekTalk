package com.trektalk.shared.data.chat

import com.trektalk.shared.data.squad.SquadStore
import com.trektalk.shared.domain.chat.KEEP_CHAT_SECONDS
import com.trektalk.shared.domain.chat.OutgoingPhoto
import com.trektalk.shared.domain.chat.foldForSearch
import com.trektalk.shared.domain.crypto.sha256
import com.trektalk.shared.domain.message.MessageId
import com.trektalk.shared.storage.ChatDao
import com.trektalk.shared.storage.ChatKind
import com.trektalk.shared.storage.ChatPhotoRow
import com.trektalk.shared.storage.ChatRow
import com.trektalk.shared.storage.ChatState
import com.trektalk.shared.storage.ChatWords

/** The part of a counter that tells what is in the message. The three bits above it are its place in the draft. */
private const val MARK_BITS = 28
private const val MARK = (1 shl MARK_BITS) - 1
private const val PLACES = 8

private fun number(bytes: ByteArray): Int =
    sha256(bytes).take(4).fold(0) { all, byte -> (all shl 8) or (byte.toInt() and 0xFF) }

/**
 * Makes messages from what the user has put together on a page. Their IDs follow from the draft and from the photo, so
 * the same one is never sent twice, even if Android closes the app before the page has forgotten its draft. Everything
 * here belongs inside a transaction.
 */
internal class Drafts(private val dao: ChatDao, private val store: SquadStore, private val now: () -> Long) {
    /** The ID for the place of this draft. Null if it was sent already. */
    fun newPlace(roomId: String, draft: String): MessageId? {
        val session = number(draft.encodeToByteArray())
        val id = MessageId(store.senderId(roomId), session, 0)
        return id.takeIf { dao.find(roomId, it) == null }
    }

    /**
     * All at once, so that closing the app cannot leave out some of them. They wait like messages without a squad key
     * until each is in the outbox.
     */
    fun add(roomId: String, photos: List<OutgoingPhoto>, text: String, replyTo: MessageId?, draft: String) {
        val time = now()
        val session = number(draft.encodeToByteArray())
        val senderId = store.senderId(roomId)
        val earlier = dao.ofSession(roomId, senderId, session)
        val sent = earlier.map { it.id.seq and MARK }.toMutableSet()
        // They went with the first photo, also if another one of the draft had to be replaced.
        var words = text.takeIf { it.isNotEmpty() && earlier.none { row -> row.text == text } }
        var reply = replyTo.takeIf { earlier.none { row -> row.replyTo == replyTo } }
        var place = earlier.size
        val copies = mutableMapOf<Int, Int>()
        for (photo in photos) {
            val content = number(photo.jpeg)
            // The user may have chosen the same photo twice.
            val copy = copies.getOrElse(content) { 0 }
            copies[content] = copy + 1
            // The server can read it. Without the draft, it would see that two squads got the same photo.
            val mark = number("$draft $content $copy".encodeToByteArray()) and MARK
            if (!sent.add(mark)) continue
            // The place keeps their order, because they have the same time.
            val id = MessageId(senderId, session, (place++ % PLACES shl MARK_BITS) or mark)
            add(roomId, id, photo, time, words, reply)
            words = null
            reply = null
        }
    }

    private fun add(
        roomId: String, id: MessageId, photo: OutgoingPhoto, time: Long, words: String?, replyTo: MessageId?,
    ) {
        dao.add(
            ChatRow(
                roomId, id, ChatKind.Photo, time, time + KEEP_CHAT_SECONDS, isMine = true, state = ChatState.NoKey,
                text = words, replyTo = replyTo,
            ),
        )
        dao.add(
            ChatPhotoRow(
                roomId, id, photo.width, photo.height, photo.jpeg.size, isFromGallery = photo.isFromGallery,
                jpeg = photo.jpeg,
            ),
        )
        if (words != null) dao.add(ChatWords(roomId, id, foldForSearch(words)))
    }
}
