package com.trektalk.shared

import java.util.concurrent.atomic.AtomicInteger

/**
 * Locks this phone's messages for one squad.
 * [senderId] is random, created once per install and squad. [session] is random, new each time the app starts or the squad key changes.
 */
class MessageSender(
    private val crypto: MessageCrypto,
    private val senderId: Long,
    private val session: Int,
) {
    private val nextSeq = AtomicInteger()

    /** [capturedAt] is in Unix seconds: when the content was made, not when it is sent. */
    fun seal(content: Content, capturedAt: Long): ByteArray {
        val header = Header(
            FORMAT_VERSION, content.type.code, senderId, session, nextSeq.getAndIncrement(), capturedAt,
        )
        return crypto.seal(header, encodeContent(content))
    }
}
