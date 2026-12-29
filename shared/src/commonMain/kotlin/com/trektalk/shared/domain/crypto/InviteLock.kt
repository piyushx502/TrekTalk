package com.trektalk.shared.domain.crypto

import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.message.MessageLayout
import com.trektalk.shared.domain.squad.MAX_PICTURE_BYTES
import com.trektalk.shared.domain.squad.MAX_SQUAD_NAME
import com.trektalk.shared.domain.squad.SQUAD_COLORS
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.cleanSquadName
import kotlin.io.encoding.Base64
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

/** A letter needs 3 bytes at most. Every name is filled up to this, so that the server cannot see its length. */
private const val NAME_BYTES = MAX_SQUAD_NAME * 3
private const val LOOK_BYTES = 3 + NAME_BYTES
private const val LOOK_FORMAT: Byte = 1

private const val PUBLIC_KEY_BYTES = 91 // A P-256 key in the usual X.509 form

/** This phone's own key pair for one squad. A squad key locked for [publicKey] can be opened only with this. */
class PhoneKeys private constructor(internal val privateKey: ByteArray, val publicKey: ByteArray) {
    /** Contains the private key. Store it locked. */
    fun toText(): String = Base64.encode(privateKey) + "." + Base64.encode(publicKey)

    companion object {
        fun create(): PhoneKeys = createKeyPair().let { PhoneKeys(it.privateKey, it.publicKey) }

        fun parse(text: String): PhoneKeys? {
            val parts = text.split(".")
            if (parts.size != 2) return null
            return try {
                val (private, public) = parts.map { Base64.decode(it) }
                if (isPrivateKey(private)) PhoneKeys(private, public) else null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

/** What a phone tells the squad when it asks to join. */
class MemberCard(val publicKey: ByteArray, val senderId: Long, val name: String) {
    /** The same four digits on both phones mean that a request really came from that phone. */
    val checkNumber: String
        get() {
            val start = Buffer().run {
                write(sha256(publicKey))
                readInt().toLong() and 0xFFFF_FFFFL
            }
            return (start % 10_000).toString().padStart(4, '0')
        }
}

/**
 * Locks what passes through the server when somebody joins: cards and squad keys. The server does not know the
 * request key of the invite, so it can neither read these nor swap in its own.
 */
class InviteLock(private val invite: Invite) {
    private val cardKey = key(invite.requestKey, "TrekTalk card v1")
    private val lookKey = key(invite.requestKey, "TrekTalk look v1")

    fun sealCard(card: MemberCard): ByteArray {
        val name = card.name.encodeToByteArray()
        require(name.size <= MAX_NAME_BYTES && card.publicKey.size == PUBLIC_KEY_BYTES)
        val content = Buffer().run {
            write(card.publicKey)
            writeLong(card.senderId)
            write(name)
            readByteArray()
        }
        return seal(cardKey, "card ${invite.roomId}", content)
    }

    /** Null if the card was changed, or made with another invite. */
    fun openCard(sealed: ByteArray): MemberCard? {
        val content = open(cardKey, "card ${invite.roomId}", sealed) ?: return null
        if (content.size !in PUBLIC_KEY_BYTES + Long.SIZE_BYTES..PUBLIC_KEY_BYTES + Long.SIZE_BYTES + MAX_NAME_BYTES) {
            return null
        }
        return Buffer().run {
            write(content)
            val publicKey = readByteArray(PUBLIC_KEY_BYTES)
            if (!isPublicKey(publicKey)) return null
            MemberCard(publicKey, readLong(), readByteArray().decodeToString())
        }
    }

    /**
     * Name and colour of the squad, for its members. The key comes from the invite, so it stays the same when somebody
     * leaves; the server gives this to members only.
     */
    fun sealLook(name: String, color: Int): ByteArray {
        val bytes = name.encodeToByteArray()
        require(bytes.size <= NAME_BYTES && color in 0 until SQUAD_COLORS)
        val content = byteArrayOf(LOOK_FORMAT, color.toByte(), bytes.size.toByte()) + bytes.copyOf(NAME_BYTES)
        return seal(lookKey, "look ${invite.roomId}", content)
    }

    /** Without the picture. Null if it was changed, or made by a newer version of the app. */
    fun openLook(sealed: ByteArray): SquadLook? {
        val content = open(lookKey, "look ${invite.roomId}", sealed) ?: return null
        if (content.size != LOOK_BYTES || content[0] != LOOK_FORMAT) return null
        val color = content[1].toInt()
        val length = content[2].toInt()
        if (color !in 0 until SQUAD_COLORS || length !in 0..NAME_BYTES) return null
        return SquadLook(cleanSquadName(content.decodeToString(3, 3 + length)), color)
    }

    fun sealPicture(picture: ByteArray): ByteArray {
        require(picture.size in 1..MAX_PICTURE_BYTES)
        return seal(lookKey, "picture ${invite.roomId}", picture)
    }

    fun openPicture(sealed: ByteArray): ByteArray? = open(lookKey, "picture ${invite.roomId}", sealed)

    /** A member's picture. It fits only this member, so the server cannot give it to another one. */
    fun sealPortrait(userId: String, picture: ByteArray): ByteArray {
        require(picture.size in 1..MAX_PICTURE_BYTES)
        return seal(lookKey, "portrait ${invite.roomId} $userId", picture)
    }

    fun openPortrait(userId: String, sealed: ByteArray): ByteArray? =
        open(lookKey, "portrait ${invite.roomId} $userId", sealed)

    /** Locks the squad key so that only the phone with [publicKey] can open it. Throws if that key is not valid. */
    fun sealSquadKey(squadKey: ByteArray, version: Int, publicKey: ByteArray): ByteArray {
        val once = PhoneKeys.create()
        val key = requireNotNull(sharedKey(once.privateKey, publicKey, once.publicKey, publicKey)) {
            "Not a valid key"
        }
        return once.publicKey + seal(key, "key $version ${invite.roomId}", squadKey)
    }

    /** Null if it was changed, or locked for another phone, squad or version. */
    fun openSquadKey(sealed: ByteArray, version: Int, keys: PhoneKeys): ByteArray? {
        if (sealed.size <= PUBLIC_KEY_BYTES) return null
        val once = sealed.copyOf(PUBLIC_KEY_BYTES)
        val key = sharedKey(keys.privateKey, once, once, keys.publicKey) ?: return null
        return open(key, "key $version ${invite.roomId}", sealed.copyOfRange(PUBLIC_KEY_BYTES, sealed.size))
            ?.takeIf { it.size == SQUAD_KEY_BYTES }
    }

    private fun sharedKey(own: ByteArray, other: ByteArray, once: ByteArray, recipient: ByteArray): ByteArray? =
        sharedSecret(own, other)
            ?.let {
                key(it, "TrekTalk squad key v1", salt = invite.requestKey, context = once + recipient)
            }

    private fun key(
        input: ByteArray,
        purpose: String,
        salt: ByteArray = ByteArray(0),
        context: ByteArray = ByteArray(0),
    ) = hkdfSha256(input, salt, purpose.encodeToByteArray() + context, 16)

    private fun seal(key: ByteArray, purpose: String, content: ByteArray): ByteArray {
        val iv = randomBytes(MessageLayout.IV_BYTES)
        return iv + aesGcmSeal(key, iv, purpose.encodeToByteArray(), content)
    }

    private fun open(key: ByteArray, purpose: String, sealed: ByteArray): ByteArray? {
        if (sealed.size < MessageLayout.IV_BYTES + MessageLayout.TAG_BYTES) return null
        val iv = sealed.copyOf(MessageLayout.IV_BYTES)
        return aesGcmOpen(
            key,
            iv,
            purpose.encodeToByteArray(),
            sealed.copyOfRange(MessageLayout.IV_BYTES, sealed.size),
        )
    }
}
