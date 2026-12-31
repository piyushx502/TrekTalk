package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.crypto.*
import kotlin.concurrent.atomics.*

/**
 * Locks this phone's messages for one squad.
 * [senderId] is random, created once per install and squad.
 * [session] is random, new each time the app starts or the squad key changes.
 */
@OptIn(ExperimentalAtomicApi::class)
class MessageSender(private val crypto: MessageCrypto, private val senderId: Long, private val session: Int) {
    private val nextSeq = AtomicInt(0)

    /** [capturedAt] is in Unix seconds: when the content was made, not when it is sent. */
    fun seal(content: Content, capturedAt: Long): ByteArray =
        sealAgain(MessageId(senderId, session, nextSeq.fetchAndIncrement()), content, capturedAt)

    /** For a message that already has its [id], because it was refused or could not be locked before. */
    fun sealAgain(id: MessageId, content: Content, capturedAt: Long): ByteArray = crypto.seal(
        Header(FORMAT_VERSION, content.type.code, id.senderId, id.session, id.seq, capturedAt),
        encodeContent(content),
    )
}
