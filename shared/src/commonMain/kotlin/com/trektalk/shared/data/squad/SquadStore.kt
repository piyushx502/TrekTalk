package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.randomBytes
import com.trektalk.shared.domain.crypto.sha256
import com.trektalk.shared.domain.squad.JoinAttempt
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.storage.LocalSettings
import com.trektalk.shared.storage.SecretBox
import kotlin.io.encoding.Base64
import kotlinx.io.Buffer

/** Remembers the squads between app starts. */
class SquadStore(private val settings: LocalSettings, private val secrets: SecretBox) {
    var name: String
        get() = settings.text("name").orEmpty()
        set(value) = settings.setText("name", value)

    /** What the user was not told yet. One line for each: what happened, and the name of the squad if it is known. */
    var notices: List<SquadNotice>
        get() = settings.text("notice")?.split("\n").orEmpty().mapNotNull { line ->
            val parts = line.split("\t", limit = 2)
            Notice.entries.find { it.name == parts[0] }?.let { SquadNotice(it, parts.getOrNull(1)) }
        }
        set(value) = settings.setText(
            "notice",
            value.joinToString("\n") { notice ->
                listOfNotNull(notice.notice.name, notice.squad?.replace("\n", " ")).joinToString("\t")
            }.ifEmpty { null },
        )

    /** Requests to join this squad that this phone already knows. */
    fun seenRequests(roomId: String): Set<String> = settings.texts("requests $roomId")
    fun setSeenRequests(roomId: String, ids: Set<String>) = settings.setTexts("requests $roomId", ids)

    /** Every squad this phone is in, in the order it joined them. */
    fun loadAll(): List<Squad> {
        takeOverSingleSquad()
        return rooms.mapNotNull { read(nameFor(it)) }
    }

    /** Until version 0.8.0 there was one squad with a fixed name. It is removed only after the copy can be read. */
    private fun takeOverSingleSquad() {
        val old = read("squad") ?: return
        if (old.roomId !in rooms) {
            settings.text("syncedUntil")?.let { setSyncedUntil(old.roomId, it) }
            save(old)
        }
        val copy = read(nameFor(old.roomId)) ?: return
        if (copy.squadKeys.keys.containsAll(old.squadKeys.keys)) settings.remove("squad", "syncedUntil")
    }

    private var rooms: List<String>
        get() = settings.text("squads")?.split(",")?.filter { it.isNotEmpty() }.orEmpty()
        set(value) = settings.setText("squads", value.joinToString(","), safely = true)

    private fun nameFor(roomId: String) = "squad $roomId"

    private fun read(name: String): Squad? {
        val lines = unlockLines(name, 3) ?: return null
        val invite = Invite.find(lines[0]) ?: return null
        val phoneKeys = PhoneKeys.parse(lines[1]) ?: return null
        val squadKeys = try {
            lines[2].split(",").filter { it.isNotEmpty() }.associate { entry ->
                val parts = entry.split(":")
                if (parts.size != 2) return null
                parts[0].toInt() to Base64.decode(parts[1])
            }
        } catch (_: NumberFormatException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return Squad(invite, phoneKeys, senderId(invite.roomId), squadKeys)
    }

    /** Also for new keys of the same squad. */
    fun save(squad: Squad) {
        val keys = squad.squadKeys.entries.joinToString(",") { (version, key) ->
            "$version:${Base64.encode(key)}"
        }
        val locked = lockLines(squad.invite.toLink(), squad.phoneKeys.toText(), keys)
        settings.setText(nameFor(squad.roomId), locked, safely = true)
        if (squad.roomId !in rooms) rooms += squad.roomId
    }

    /** Forgets the squad and its keys. */
    fun forgetSquad(roomId: String) {
        rooms -= roomId
        settings.remove(nameFor(roomId), "syncedUntil $roomId", "requests $roomId")
    }

    /** Null as long as nothing was chosen for the trek. */
    var trekCompany: TrekCompany?
        get() = company("trekCompany")
        set(value) = setCompany("trekCompany", value)

    /** What was chosen last, to suggest it for the next trek. */
    var lastCompany: TrekCompany?
        get() = company("lastCompany")
        set(value) = setCompany("lastCompany", value)

    /** This phone is no longer in the squad of the running trek, and the user has not chosen another one yet. */
    var trekSquadLost: Boolean
        get() = settings.flag("trekSquadLost")
        set(value) = settings.setFlag("trekSquadLost", value)

    private fun company(name: String): TrekCompany? = when (val value = settings.text(name)) {
        null -> null
        "" -> TrekCompany.OnlyMe
        else -> TrekCompany.OneSquad(value)
    }

    private fun setCompany(name: String, company: TrekCompany?) = settings.setText(
        name,
        when (company) {
            null -> null
            TrekCompany.OnlyMe -> ""
            is TrekCompany.OneSquad -> company.roomId
        },
        safely = true,
    )

    var attempt: JoinAttempt?
        get() {
            val lines = unlockLines("attempt", 3) ?: return null
            val invite = Invite.find(lines[0]) ?: return null
            val askedAt = lines[2].toLongOrNull() ?: return null
            return PhoneKeys.parse(lines[1])?.let { JoinAttempt(invite, it, askedAt) }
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

    /** The server's time of the newest stored message of this squad that was handled. */
    fun syncedUntil(roomId: String): String? = settings.text("syncedUntil $roomId")

    fun setSyncedUntil(roomId: String, time: String?) = settings.setText("syncedUntil $roomId", time)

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
