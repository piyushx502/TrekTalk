package com.trektalk.shared.domain.crypto

import com.trektalk.shared.domain.message.MessageLayout
import com.trektalk.shared.domain.message.toBytes
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

const val FORMAT_VERSION: Byte = 1

/** Larger than any real message (a 15-second talk is about 32 KB), so junk cannot use up memory. */
const val MAX_MESSAGE_BYTES = 64 * 1024

/** The readable start of a message. It is protected, so changing it makes the message invalid. */
data class Header(
    val version: Byte,
    val typeCode: Byte,
    val senderId: Long,
    val session: Int,
    val seq: Int,
    /** Unix seconds when the content was captured. */
    val time: Long,
) {
    internal fun toBytes(): ByteArray = Buffer().run {
        writeByte(version)
        writeByte(typeCode)
        writeLong(senderId)
        writeInt(session)
        writeInt(seq)
        writeInt(time.toInt())
        readByteArray()
    }

    companion object {
        /** Reads the header without checking that it is genuine. Null if the message is too short or too long. */
        fun read(message: ByteArray): Header? {
            if (message.size !in MessageLayout.OVERHEAD_BYTES..MAX_MESSAGE_BYTES) return null
            return Buffer().run {
                write(message, 0, MessageLayout.HEADER_BYTES)
                Header(readByte(), readByte(), readLong(), readInt(), readInt(), readInt().toLong() and 0xFFFF_FFFFL)
            }
        }
    }
}

const val SQUAD_KEY_BYTES = 16

fun createSquadKey(): ByteArray = randomBytes(SQUAD_KEY_BYTES)

/** Locks and opens messages with a key derived from the squad's key. */
class MessageCrypto(squadKey: ByteArray) {
    private val key: ByteArray

    init {
        require(squadKey.size == SQUAD_KEY_BYTES) { "A squad key has 16 bytes" }
        key = hkdfSha256(squadKey, ByteArray(0), "TrekTalk message v1".encodeToByteArray(), 16)
    }

    internal fun seal(header: Header, content: ByteArray): ByteArray {
        val headerBytes = header.toBytes()
        val iv = randomBytes(MessageLayout.IV_BYTES)
        val message = headerBytes + iv + aesGcmSeal(key, iv, headerBytes, content)
        require(message.size <= MAX_MESSAGE_BYTES) { "Message is too large" }
        return message
    }

    /** Locks a waiting message with this key instead. It stays the same message. Null if [old] cannot open it. */
    fun relock(message: ByteArray, old: MessageCrypto): ByteArray? {
        val content = old.open(message) ?: return null
        return Header.read(message)?.let { seal(it, content) }
    }

    /** Returns the content, or null if the message was changed or locked with another key. */
    internal fun open(message: ByteArray): ByteArray? {
        if (message.size < MessageLayout.OVERHEAD_BYTES) return null
        val contentStart = MessageLayout.HEADER_BYTES + MessageLayout.IV_BYTES
        return aesGcmOpen(
            key,
            iv = message.copyOfRange(MessageLayout.HEADER_BYTES, contentStart),
            protectedData = message.copyOf(MessageLayout.HEADER_BYTES),
            sealed = message.copyOfRange(contentStart, message.size),
        )
    }
}
