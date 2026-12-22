package com.trektalk.shared.domain.crypto

import kotlin.io.encoding.Base64
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Whoever has an invite can ask to join the squad. It does not contain the squad key.
 * [requestKey] locks what members and people asking to join send each other. The server must never receive it.
 */
class Invite(val roomId: String, val joinSecret: ByteArray, val requestKey: ByteArray) {
    init {
        require(ROOM_ID.matches(roomId) && joinSecret.size == SECRET_BYTES && requestKey.size == SECRET_BYTES)
    }

    /** The server receives the join secret as this text. */
    val joinSecretText: String get() = encode(joinSecret)

    fun toLink(): String = "trektalk://join#r=$roomId&j=$joinSecretText&k=${encode(requestKey)}"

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

        @OptIn(ExperimentalUuidApi::class)
        fun create() = Invite(Uuid.random().toString(), randomBytes(SECRET_BYTES), randomBytes(SECRET_BYTES))

        /** Finds an invite anywhere in the text, so a whole chat message can be pasted. Null if there is none. */
        fun find(text: String): Invite? {
            val (roomId, _, joinSecret, requestKey) = LINK.find(text)?.destructured ?: return null
            return try {
                Invite(roomId, decode(joinSecret), decode(requestKey))
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        private fun encode(bytes: ByteArray) = base64.encode(bytes)
        private fun decode(text: String) = base64.decode(text)
    }
}
