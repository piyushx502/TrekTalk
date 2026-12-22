package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.crypto.FORMAT_VERSION
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.MessageCrypto

/** Older messages are refused, so the list of accepted messages can be cleaned up. */
const val MAX_AGE_SECONDS = 48 * 60 * 60L

/** An older SOS is shown as old and does not sound the alarm by itself. */
const val SOS_FRESH_SECONDS = 10 * 60L

data class MessageId(val senderId: Long, val session: Int, val seq: Int)

/** Remembers accepted messages, including after a restart. */
interface AcceptedMessages {
    /**
     * Runs [action] and returns true if [id] is new. Remembering the ID and running the action must succeed or
     * fail together, so a message cannot be lost by closing the app between the two.
     * [time] is the message's own time in Unix seconds. The ID may be forgotten once that is too old to be accepted.
     */
    fun ifNew(id: MessageId, time: Long, action: () -> Unit): Boolean
}

/** Decides which of two positions from the same sender is newer. */
data class Moment(val session: Int, val seq: Int, val time: Long) {
    /** Within one run of the sender's app the counter decides. Otherwise the time does. */
    fun isNewerThan(other: Moment): Boolean =
        if (session == other.session) seq.toUInt() > other.seq.toUInt() else time >= other.time
}

/** [time] is when the content was made, in Unix seconds, or when it arrived if the sender's clock is fast. */
data class ReceivedMessage(val id: MessageId, val time: Long, val content: Content) {
    val moment: Moment get() = Moment(id.session, id.seq, time)

    fun isOldSos(now: Long): Boolean = content is Content.Sos && now - time > SOS_FRESH_SECONDS
}

enum class ReceiveResult {
    Accepted,
    Malformed,
    UnknownVersion,
    NotGenuine,
    OwnMessage,
    TooOld,
    UnknownType,
    Duplicate,
}

/** Checks every arriving message, whichever way it came. Bad messages give a result and never an exception. */
class MessageReceiver(
    private val crypto: MessageCrypto,
    private val ownSenderId: Long,
    private val accepted: AcceptedMessages,
) {
    /** Calls [handle] once for each new, genuine message. [now] is in Unix seconds. */
    fun receive(message: ByteArray, now: Long, handle: (ReceivedMessage) -> Unit): ReceiveResult {
        val header = Header.read(message) ?: return ReceiveResult.Malformed
        if (header.version != FORMAT_VERSION) return ReceiveResult.UnknownVersion
        val bytes = crypto.open(message) ?: return ReceiveResult.NotGenuine

        // From here on, the header is known to be genuine.
        if (header.senderId == ownSenderId) return ReceiveResult.OwnMessage
        if (now - header.time > MAX_AGE_SECONDS) return ReceiveResult.TooOld
        val type = MessageType.of(header.typeCode) ?: return ReceiveResult.UnknownType
        val content = try {
            decodeContent(type, bytes)
        } catch (_: MalformedContentException) {
            return ReceiveResult.Malformed
        }

        val id = MessageId(header.senderId, header.session, header.seq)
        val received = ReceivedMessage(id, minOf(header.time, now), content)
        val isNew = accepted.ifNew(id, header.time) { handle(received) }
        return if (isNew) ReceiveResult.Accepted else ReceiveResult.Duplicate
    }
}
