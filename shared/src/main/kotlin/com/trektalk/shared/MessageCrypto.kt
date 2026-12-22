package com.trektalk.shared

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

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
    internal fun toBytes(): ByteArray = ByteBuffer.allocate(MessageLayout.HEADER_BYTES)
        .put(version).put(typeCode).putLong(senderId).putInt(session).putInt(seq).putInt(time.toInt())
        .array()

    companion object {
        /** Reads the header without checking that it is genuine. Null if the message is too short or too long. */
        fun read(message: ByteArray): Header? {
            if (message.size !in MessageLayout.OVERHEAD_BYTES..MAX_MESSAGE_BYTES) return null
            val input = ByteBuffer.wrap(message)
            return Header(
                input.get(), input.get(), input.getLong(), input.getInt(), input.getInt(),
                input.getInt().toLong() and 0xFFFF_FFFFL,
            )
        }
    }
}

const val SQUAD_KEY_BYTES = 16

fun createSquadKey(): ByteArray = ByteArray(SQUAD_KEY_BYTES).also(SecureRandom()::nextBytes)

/** Locks and opens messages with a key derived from the squad's key. */
class MessageCrypto(squadKey: ByteArray) {
    private val key: SecretKeySpec
    private val random = SecureRandom()

    init {
        require(squadKey.size == SQUAD_KEY_BYTES) { "A squad key has 16 bytes" }
        key = SecretKeySpec(hkdfSha256(squadKey, ByteArray(0), "TrekTalk message v1".toByteArray(), 16), "AES")
    }

    internal fun seal(header: Header, content: ByteArray): ByteArray {
        val headerBytes = header.toBytes()
        val iv = ByteArray(MessageLayout.IV_BYTES).also(random::nextBytes)
        val message = headerBytes + iv + aesGcm(Cipher.ENCRYPT_MODE, key, iv, headerBytes, content)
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
        return try {
            aesGcm(
                Cipher.DECRYPT_MODE,
                key,
                iv = message.copyOfRange(MessageLayout.HEADER_BYTES, contentStart),
                protectedData = message.copyOf(MessageLayout.HEADER_BYTES),
                input = message.copyOfRange(contentStart, message.size),
            )
        } catch (_: GeneralSecurityException) {
            null
        }
    }
}

internal fun aesGcm(mode: Int, key: SecretKeySpec, iv: ByteArray, protectedData: ByteArray, input: ByteArray): ByteArray =
    Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode, key, GCMParameterSpec(MessageLayout.TAG_BYTES * 8, iv))
        updateAAD(protectedData)
        doFinal(input)
    }

/** HKDF with SHA-256, as defined in RFC 5869. */
internal fun hkdfSha256(input: ByteArray, salt: ByteArray, info: ByteArray, size: Int): ByteArray {
    fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        parts.forEach(::update)
        doFinal()
    }

    val extracted = hmac(if (salt.isEmpty()) ByteArray(32) else salt, input)
    var block = ByteArray(0)
    var output = ByteArray(0)
    var counter = 1
    while (output.size < size) {
        block = hmac(extracted, block, info, byteArrayOf(counter++.toByte()))
        output += block
    }
    return output.copyOf(size)
}
