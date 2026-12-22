package com.trektalk.shared.domain.message

import com.trektalk.shared.domain.crypto.FORMAT_VERSION
import com.trektalk.shared.domain.crypto.Header
import com.trektalk.shared.domain.crypto.MessageCrypto
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement

/**
 * Locks this phone's messages for one squad.
 * [senderId] is random, created once per install and squad.
 * [session] is random, new each time the app starts or the squad key changes.
 */
@OptIn(ExperimentalAtomicApi::class)
class MessageSender(private val crypto: MessageCrypto, private val senderId: Long, private val session: Int) {
    private val nextSeq = AtomicInt(0)

    /** [capturedAt] is in Unix seconds: when the content was made, not when it is sent. */
    fun seal(content: Content, capturedAt: Long): ByteArray {
        val header = Header(
            FORMAT_VERSION,
            content.type.code,
            senderId,
            session,
            nextSeq.fetchAndIncrement(),
            capturedAt,
        )
        return crypto.seal(header, encodeContent(content))
    }
}
