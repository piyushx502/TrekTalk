package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.randomBytes
import com.trektalk.shared.domain.crypto.sha256
import com.trektalk.shared.domain.squad.JoinAttempt
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.storage.LocalSettings
import com.trektalk.shared.storage.SecretBox
import kotlin.io.encoding.Base64
import kotlinx.io.Buffer

/** Remembers the squad between app starts. */
class SquadStore(private val settings: LocalSettings, private val secrets: SecretBox) {
    var name: String
        get() = settings.text("name").orEmpty()
        set(value) = settings.setText("name", value)

    var notice: Notice?
        get() = settings.text("notice")?.let { name -> Notice.entries.find { it.name == name } }
        set(value) = settings.setText("notice", value?.name)

    fun load(): Squad? {
        val lines = unlockLines("squad", 3) ?: return null
        val invite = Invite.find(lines[0]) ?: return null
        val phoneKeys = PhoneKeys.parse(lines[1]) ?: return null
        val squadKeys = lines[2].split(",").filter { it.isNotEmpty() }.associate {
            val (version, key) = it.split(":")
            version.toInt() to Base64.decode(key)
        }
        return Squad(invite, phoneKeys, senderId(invite.roomId), squadKeys)
    }

    /** Also for new keys of the same squad. */
    fun save(squad: Squad) {
        val keys = squad.squadKeys.entries.joinToString(",") { (version, key) ->
            "$version:${Base64.encode(key)}"
        }
        settings.setText("squad", lockLines(squad.invite.toLink(), squad.phoneKeys.toText(), keys), safely = true)
    }

    /** Forgets the squad and its keys. */
    fun forgetSquad() = settings.remove("squad", "syncedUntil")

    var attempt: JoinAttempt?
        get() {
            val lines = unlockLines("attempt", 3) ?: return null
            val invite = Invite.find(lines[0]) ?: return null
            return PhoneKeys.parse(lines[1])?.let { JoinAttempt(invite, it, lines[2].toLong()) }
        }
        set(value) = settings.setText(
            "attempt",
            value?.let {
                lockLines(it.invite.toLink(), it.phoneKeys.toText(), it.askedAt.toString())
            },
            safely = true,
        )

    /** Squads and requests this phone gave up without the server knowing yet. */
    var leaving: Set<String>
        get() = settings.texts("leaving")
        set(value) = settings.setTexts("leaving", value)

    /** The last talk was never sent. Kept, so the user finds out even if Android closed the app meanwhile. */
    var lastTalkFailed: Boolean
        get() = settings.flag("lastTalkFailed")
        set(value) = settings.setFlag("lastTalkFailed", value)

    /** For the SOS screen. It never leaves this phone. */
    var emergencyNumber: String
        get() = settings.text("emergencyNumber").orEmpty()
        set(value) = settings.setText("emergencyNumber", value)

    /** The server's time of the newest stored message that was handled. */
    var syncedUntil: String?
        get() = settings.text("syncedUntil")
        set(value) = settings.setText("syncedUntil", value)

    /** The same phone gets the same ID when it joins a squad again, and unrelated IDs in different squads. */
    fun senderId(roomId: String): Long {
        val phone = settings.text("phone")?.let { Base64.decode(it) }
            ?: randomBytes(16).also { settings.setText("phone", Base64.encode(it), safely = true) }
        return Buffer().run {
            write(sha256(phone + roomId.encodeToByteArray()))
            readLong()
        }
    }

    private fun lockLines(vararg lines: String) = secrets.lock(lines.joinToString("\n"))

    private fun unlockLines(name: String, count: Int): List<String>? =
        settings.text(name)?.let(secrets::unlock)?.split("\n")?.takeIf { it.size == count }
}
