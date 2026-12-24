package com.trektalk.shared.domain.crypto

import com.trektalk.shared.domain.message.MessageLayout
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val random = SecureRandom()

internal actual fun randomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

internal actual fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)

internal actual fun hmacSha256(key: ByteArray, vararg parts: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
    init(SecretKeySpec(key, "HmacSHA256"))
    parts.forEach(::update)
    doFinal()
}

internal actual fun aesGcmSeal(
    key: ByteArray, iv: ByteArray, protectedData: ByteArray, content: ByteArray,
): ByteArray = aesGcm(Cipher.ENCRYPT_MODE, key, iv, protectedData, content)

internal actual fun aesGcmOpen(
    key: ByteArray, iv: ByteArray, protectedData: ByteArray, sealed: ByteArray,
): ByteArray? = try {
    aesGcm(Cipher.DECRYPT_MODE, key, iv, protectedData, sealed)
} catch (_: GeneralSecurityException) {
    null
}

private fun aesGcm(mode: Int, key: ByteArray, iv: ByteArray, protectedData: ByteArray, input: ByteArray): ByteArray =
    Cipher.getInstance("AES/GCM/NoPadding").run {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(MessageLayout.TAG_BYTES * 8, iv))
        updateAAD(protectedData)
        doFinal(input)
    }

internal actual fun createKeyPair(): KeyPairBytes {
    val pair = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }
        .generateKeyPair()
    return KeyPairBytes(pair.private.encoded, pair.public.encoded)
}

internal actual fun isPrivateKey(bytes: ByteArray): Boolean = try {
    readPrivateKey(bytes)
    true
} catch (_: GeneralSecurityException) {
    false
}

internal actual fun isPublicKey(bytes: ByteArray): Boolean = try {
    KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    true
} catch (_: GeneralSecurityException) {
    false
}

internal actual fun sharedSecret(privateKey: ByteArray, publicKey: ByteArray): ByteArray? = try {
    val public = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publicKey))
    KeyAgreement.getInstance("ECDH").run {
        init(readPrivateKey(privateKey))
        doPhase(public, true)
        generateSecret()
    }
} catch (_: GeneralSecurityException) {
    null
}

private fun readPrivateKey(bytes: ByteArray) =
    KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(bytes))

internal actual fun md5(input: ByteArray): ByteArray = MessageDigest.getInstance("MD5").digest(input)
