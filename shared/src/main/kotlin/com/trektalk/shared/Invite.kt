package com.trektalk.shared

import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/** Whoever has an invite can join the squad and read its messages. The server must never receive [squadKey]. */
class Invite(val roomId: String, val joinSecret: ByteArray, val squadKey: ByteArray) {
    init {
        require(ROOM_ID.matches(roomId) && joinSecret.size == SECRET_BYTES && squadKey.size == SECRET_BYTES)
    }

    /** The server receives the join secret as this text. */
    val joinSecretText: String get() = encode(joinSecret)

    fun toLink(): String = "trektalk://join#r=$roomId&j=$joinSecretText&k=${encode(squadKey)}"

    override fun equals(other: Any?) = other is Invite && toLink() == other.toLink()
    override fun hashCode() = toLink().hashCode()

    /** Leaves out the secrets, so an invite can never end up in a log. */
    override fun toString() = "Invite"

    companion object {
        private const val SECRET_BYTES = 16
        private val ROOM_ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

        // 16 bytes are 22 Base64 characters. A longer or shorter value means the invite is damaged.
        private val LINK = Regex(
            "trektalk://join#r=(${ROOM_ID.pattern})&j=([\\w-]{22})&k=([\\w-]{22})(?![\\w-])",
        )

        fun create(random: SecureRandom = SecureRandom()) = Invite(
            UUID.randomUUID().toString(),
            ByteArray(SECRET_BYTES).also(random::nextBytes),
            ByteArray(SECRET_BYTES).also(random::nextBytes),
        )

        /** Finds an invite anywhere in the text, so a whole chat message can be pasted. Null if there is none. */
        fun find(text: String): Invite? {
            val (roomId, _, joinSecret, squadKey) = LINK.find(text)?.destructured ?: return null
            return try {
                Invite(roomId, decode(joinSecret), decode(squadKey))
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        private fun decode(text: String): ByteArray = Base64.getUrlDecoder().decode(text)
    }
}
