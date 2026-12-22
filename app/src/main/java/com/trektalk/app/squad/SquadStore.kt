package com.trektalk.app.squad

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.PhoneKeys
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Locks text so that only this app on this phone can read it. */
interface SecretBox {
    fun lock(text: String): String

    /** Null if the text cannot be unlocked any more. */
    fun unlock(locked: String): String?
}

/** Uses a key that is kept by Android and never leaves the phone's key storage. */
class KeystoreSecretBox : SecretBox {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
            generateKey()
        }
    }

    override fun lock(text: String): String {
        val cipher = Cipher.getInstance(ALGORITHM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()))
    }

    override fun unlock(locked: String): String? = try {
        val bytes = Base64.getDecoder().decode(locked)
        val cipher = Cipher.getInstance(ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        const val ALIAS = "squad"
        const val ALGORITHM = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

/** The squad this phone belongs to. [squadKeys] are by version; older ones are for reading stored messages. */
class Squad(
    val invite: Invite,
    val phoneKeys: PhoneKeys,
    val senderId: Long,
    val squadKeys: Map<Int, ByteArray> = emptyMap(),
) {
    val roomId: String get() = invite.roomId
}

/** A request to join that has not been answered yet. [askedAt] is in Unix seconds. */
class JoinAttempt(val invite: Invite, val phoneKeys: PhoneKeys, val askedAt: Long)

/** Something that happened, perhaps while nobody was looking. Kept until the user has seen it. */
enum class Notice { Removed, Declined, RequestExpired, RequestedSquadGone }

/** Remembers the squad between app starts. */
class SquadStore(context: Context, private val secrets: SecretBox) {
    private val preferences = context.getSharedPreferences("squad", Context.MODE_PRIVATE)

    var name: String
        get() = preferences.getString("name", null).orEmpty()
        set(value) = preferences.edit { putString("name", value) }

    var notice: Notice?
        get() = preferences.getString("notice", null)?.let { name -> Notice.entries.find { it.name == name } }
        set(value) = preferences.edit { putString("notice", value?.name) }

    fun load(): Squad? {
        val lines = unlockLines("squad", 3) ?: return null
        val invite = Invite.find(lines[0]) ?: return null
        val phoneKeys = PhoneKeys.parse(lines[1]) ?: return null
        val squadKeys = lines[2].split(",").filter { it.isNotEmpty() }.associate {
            val (version, key) = it.split(":")
            version.toInt() to Base64.getDecoder().decode(key)
        }
        return Squad(invite, phoneKeys, senderId(invite.roomId), squadKeys)
    }

    /** Also for new keys of the same squad. */
    fun save(squad: Squad) {
        val keys = squad.squadKeys.entries.joinToString(",") { (version, key) ->
            "$version:${Base64.getEncoder().encodeToString(key)}"
        }
        preferences.edit(commit = true) {
            putString("squad", lockLines(squad.invite.toLink(), squad.phoneKeys.toText(), keys))
        }
    }

    /** Forgets the squad and its keys. */
    fun forgetSquad() = preferences.edit(commit = true) {
        remove("squad")
        remove("syncedUntil")
    }

    var attempt: JoinAttempt?
        get() {
            val lines = unlockLines("attempt", 3) ?: return null
            val invite = Invite.find(lines[0]) ?: return null
            return PhoneKeys.parse(lines[1])?.let { JoinAttempt(invite, it, lines[2].toLong()) }
        }
        set(value) = preferences.edit(commit = true) {
            putString(
                "attempt",
                value?.let { lockLines(it.invite.toLink(), it.phoneKeys.toText(), it.askedAt.toString()) },
            )
        }

    /** Squads and requests this phone gave up without the server knowing yet. */
    var leaving: Set<String>
        get() = preferences.getStringSet("leaving", null).orEmpty().toSet()
        set(value) = preferences.edit(commit = true) { putStringSet("leaving", value) }

    /** The last talk was never sent. Kept, so the user finds out even if Android closed the app meanwhile. */
    var lastTalkFailed: Boolean
        get() = preferences.getBoolean("lastTalkFailed", false)
        set(value) = preferences.edit { putBoolean("lastTalkFailed", value) }

    /** For the SOS screen. It never leaves this phone. */
    var emergencyNumber: String
        get() = preferences.getString("emergencyNumber", null).orEmpty()
        set(value) = preferences.edit { putString("emergencyNumber", value) }

    /** The server's time of the newest stored message that was handled. */
    var syncedUntil: String?
        get() = preferences.getString("syncedUntil", null)
        set(value) = preferences.edit { putString("syncedUntil", value) }

    /** The same phone gets the same ID when it joins a squad again, and unrelated IDs in different squads. */
    fun senderId(roomId: String): Long {
        val phone = preferences.getString("phone", null)?.let(Base64.getDecoder()::decode)
            ?: ByteArray(16).also { bytes ->
                SecureRandom().nextBytes(bytes)
                preferences.edit(commit = true) { putString("phone", Base64.getEncoder().encodeToString(bytes)) }
            }
        val hash = MessageDigest.getInstance("SHA-256").digest(phone + roomId.toByteArray())
        return ByteBuffer.wrap(hash).getLong()
    }

    private fun lockLines(vararg lines: String) = secrets.lock(lines.joinToString("\n"))

    private fun unlockLines(name: String, count: Int): List<String>? =
        preferences.getString(name, null)?.let(secrets::unlock)?.split("\n")?.takeIf { it.size == count }
}
