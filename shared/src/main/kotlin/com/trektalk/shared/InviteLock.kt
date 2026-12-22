package com.trektalk.shared

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.SecretKeySpec

private const val PUBLIC_KEY_BYTES = 91 // A P-256 key in the usual X.509 form

/** This phone's own key pair for one squad. A squad key locked for [publicKey] can be opened only with this. */
class PhoneKeys private constructor(internal val privateKey: PrivateKey, val publicKey: ByteArray) {
    /** Contains the private key. Store it locked. */
    fun toText(): String =
        Base64.getEncoder().run { encodeToString(privateKey.encoded) + "." + encodeToString(publicKey) }

    companion object {
        fun create(): PhoneKeys {
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
                .generateKeyPair()
            return PhoneKeys(pair.private, pair.public.encoded)
        }

        fun parse(text: String): PhoneKeys? = try {
            val (private, public) = text.split(".").map(Base64.getDecoder()::decode)
            PhoneKeys(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(private)), public)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IndexOutOfBoundsException) {
            null
        }
    }
}

/** What a phone tells the squad when it asks to join. */
class MemberCard(val publicKey: ByteArray, val senderId: Long, val name: String) {
    /** The same four digits on both phones mean that a request really came from that phone. */
    val checkNumber: String
        get() {
            val hash = MessageDigest.getInstance("SHA-256").digest(publicKey)
            return String.format(Locale.ROOT, "%04d", (ByteBuffer.wrap(hash).getInt().toLong() and 0xFFFF_FFFFL) % 10_000)
        }
}

/**
 * Locks what passes through the server when somebody joins: cards and squad keys. The server does not know the
 * request key of the invite, so it can neither read these nor swap in its own.
 */
class InviteLock(private val invite: Invite) {
    private val random = SecureRandom()
    private val cardKey = key(invite.requestKey, "TrekTalk card v1")

    fun sealCard(card: MemberCard): ByteArray {
        val name = card.name.toByteArray()
        require(name.size <= MAX_NAME_BYTES && card.publicKey.size == PUBLIC_KEY_BYTES)
        val content = ByteBuffer.allocate(PUBLIC_KEY_BYTES + Long.SIZE_BYTES + name.size)
            .put(card.publicKey).putLong(card.senderId).put(name).array()
        return seal(cardKey, "card ${invite.roomId}", content)
    }

    /** Null if the card was changed, or made with another invite. */
    fun openCard(sealed: ByteArray): MemberCard? {
        val content = open(cardKey, "card ${invite.roomId}", sealed) ?: return null
        if (content.size !in PUBLIC_KEY_BYTES + Long.SIZE_BYTES..PUBLIC_KEY_BYTES + Long.SIZE_BYTES + MAX_NAME_BYTES) {
            return null
        }
        val input = ByteBuffer.wrap(content)
        val publicKey = ByteArray(PUBLIC_KEY_BYTES).also { input.get(it) }
        return MemberCard(publicKey, input.getLong(), Charsets.UTF_8.decode(input).toString())
    }

    /** Locks the squad key so that only the phone with [publicKey] can open it. Throws if that key is not valid. */
    fun sealSquadKey(squadKey: ByteArray, version: Int, publicKey: ByteArray): ByteArray {
        val once = PhoneKeys.create()
        val key = sharedKey(once.privateKey, publicKey, once.publicKey, publicKey)
        return once.publicKey + seal(key, "key $version ${invite.roomId}", squadKey)
    }

    /** Null if it was changed, or locked for another phone, squad or version. */
    fun openSquadKey(sealed: ByteArray, version: Int, keys: PhoneKeys): ByteArray? {
        if (sealed.size <= PUBLIC_KEY_BYTES) return null
        val once = sealed.copyOf(PUBLIC_KEY_BYTES)
        return try {
            val key = sharedKey(keys.privateKey, once, once, keys.publicKey)
            open(key, "key $version ${invite.roomId}", sealed.copyOfRange(PUBLIC_KEY_BYTES, sealed.size))
                ?.takeIf { it.size == SQUAD_KEY_BYTES }
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    private fun sharedKey(own: PrivateKey, other: ByteArray, once: ByteArray, recipient: ByteArray): SecretKeySpec {
        val public = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(other))
        val secret = KeyAgreement.getInstance("ECDH").run {
            init(own)
            doPhase(public, true)
            generateSecret()
        }
        return key(secret, "TrekTalk squad key v1", salt = invite.requestKey, context = once + recipient)
    }

    private fun key(
        input: ByteArray, purpose: String, salt: ByteArray = ByteArray(0), context: ByteArray = ByteArray(0),
    ) = SecretKeySpec(hkdfSha256(input, salt, purpose.toByteArray() + context, 16), "AES")

    private fun seal(key: SecretKeySpec, purpose: String, content: ByteArray): ByteArray {
        val iv = ByteArray(MessageLayout.IV_BYTES).also(random::nextBytes)
        return iv + aesGcm(Cipher.ENCRYPT_MODE, key, iv, purpose.toByteArray(), content)
    }

    private fun open(key: SecretKeySpec, purpose: String, sealed: ByteArray): ByteArray? {
        if (sealed.size < MessageLayout.IV_BYTES + MessageLayout.TAG_BYTES) return null
        val iv = sealed.copyOf(MessageLayout.IV_BYTES)
        return try {
            aesGcm(
                Cipher.DECRYPT_MODE, key, iv, purpose.toByteArray(),
                sealed.copyOfRange(MessageLayout.IV_BYTES, sealed.size),
            )
        } catch (_: GeneralSecurityException) {
            null
        }
    }
}
