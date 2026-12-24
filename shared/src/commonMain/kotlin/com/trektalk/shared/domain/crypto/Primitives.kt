package com.trektalk.shared.domain.crypto

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.io.Buffer

/** What every phone's own crypto library provides. Nothing here is written by hand. */
internal expect fun randomBytes(size: Int): ByteArray

internal expect fun sha256(input: ByteArray): ByteArray

internal expect fun hmacSha256(key: ByteArray, vararg parts: ByteArray): ByteArray

/** AES-GCM with a 16-byte tag at the end. */
internal expect fun aesGcmSeal(key: ByteArray, iv: ByteArray, protectedData: ByteArray, content: ByteArray): ByteArray

/** Null if anything was changed, or if it was locked with another key. */
internal expect fun aesGcmOpen(key: ByteArray, iv: ByteArray, protectedData: ByteArray, sealed: ByteArray): ByteArray?

/** A P-256 key pair: the private key as PKCS #8 and the public key as X.509. */
internal class KeyPairBytes(val privateKey: ByteArray, val publicKey: ByteArray)

internal expect fun createKeyPair(): KeyPairBytes

internal expect fun isPrivateKey(bytes: ByteArray): Boolean

internal expect fun isPublicKey(bytes: ByteArray): Boolean

/** The secret that only the owners of the two keys can calculate. Null if one of them is not valid. */
internal expect fun sharedSecret(privateKey: ByteArray, publicKey: ByteArray): ByteArray?

/** HKDF with SHA-256, as defined in RFC 5869. */
internal fun hkdfSha256(input: ByteArray, salt: ByteArray, info: ByteArray, size: Int): ByteArray {
    val extracted = hmacSha256(if (salt.isEmpty()) ByteArray(32) else salt, input)
    var block = ByteArray(0)
    var output = ByteArray(0)
    var counter = 1
    while (output.size < size) {
        block = hmacSha256(extracted, block, info, byteArrayOf(counter++.toByte()))
        output += block
    }
    return output.copyOf(size)
}

internal expect fun md5(input: ByteArray): ByteArray

internal fun randomInt(): Int = Buffer().run {
    write(randomBytes(Int.SIZE_BYTES))
    readInt()
}

/**
 * The ID under which the server keeps this message: a name-based UUID (version 3). It follows from the content, so the
 * same message always has the same ID. It is not a secret and protects nothing.
 */
@OptIn(ExperimentalUuidApi::class)
fun storedMessageId(message: ByteArray): String {
    val hash = md5(message)
    hash[6] = ((hash[6].toInt() and 0x0F) or 0x30).toByte()
    hash[8] = ((hash[8].toInt() and 0x3F) or 0x80).toByte()
    return Uuid.fromByteArray(hash).toString()
}
