package com.trektalk.shared.data.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.PhoneKeys
import com.trektalk.shared.domain.crypto.randomBytes
import com.trektalk.shared.domain.crypto.sha256
import com.trektalk.shared.domain.message.MAX_NAME_BYTES
import com.trektalk.shared.domain.message.MessageType
import com.trektalk.shared.domain.sos.SosContact
import com.trektalk.shared.domain.sos.cleaned
import com.trektalk.shared.domain.sos.withFirst
import com.trektalk.shared.domain.squad.JoinAttempt
import com.trektalk.shared.domain.squad.Notice
import com.trektalk.shared.domain.squad.Squad
import com.trektalk.shared.domain.squad.SquadNotice
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.storage.Lane
import com.trektalk.shared.storage.LocalSettings
import com.trektalk.shared.storage.SecretBox
import kotlin.io.encoding.Base64
import kotlinx.io.Buffer
import kotlinx.serialization.json.Json

/** Remembers the squads between app starts. */
class SquadStore(private val settings: LocalSettings, private val secrets: SecretBox) {
    var name: String
        get() = settings.text("name").orEmpty()
        set(value) = settings.setText("name", value)

    /** As it fits into a message. */
    val sentName: String
        get() {
            var name = name
            while (name.encodeToByteArray().size > MAX_NAME_BYTES) name = name.dropLast(1)
            return name
        }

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

    /** Also a squad whose keys cannot be read at the moment. */
    val knownRooms: List<String> get() = rooms

    /** Forgets the squad and its keys. */
    fun forgetSquad(roomId: String) {
        rooms -= roomId
        settings.remove(
            nameFor(roomId), *syncNames(roomId), "requests $roomId", "connectedUntil $roomId", "sawChat $roomId",
            "sawPhotos $roomId", "pictureSent $roomId",
        )
    }

    /** Null as long as nothing was chosen for the trek. */
    var trekCompany: TrekCompany?
        get() = company("trekCompany")
        set(value) = setCompany("trekCompany", value)

    /** The sender IDs of those who are asked to come on the trek that starts next. Null asks everybody. */
    var trekAsked: Set<Long>?
        get() = settings.text("trekAsked")?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet()
        set(value) = settings.setText("trekAsked", value?.joinToString(","), safely = true)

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

    /**
     * Who gets a text during an SOS, in this order. It never leaves this phone. Before there was a list, one number was
     * saved. That one counts until the list is saved for the first time, which is one write, so it cannot get lost.
     */
    var emergencyContacts: List<SosContact>
        get() {
            val saved = settings.text("emergencyContacts")?.let {
                try {
                    Json.decodeFromString<List<SosContact>>(it)
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            return (saved ?: listOfNotNull(settings.text("emergencyNumber")?.let { SosContact(it) })).cleaned()
        }
        set(value) {
            settings.setText("emergencyContacts", Json.encodeToString(value.cleaned()), safely = true)
            // Only now, so that a removed number does not stay on the phone.
            settings.setText("emergencyNumber", null)
        }

    /** The number of the first contact, or empty without one. */
    var emergencyNumber: String
        get() = emergencyContacts.firstOrNull()?.number.orEmpty()
        set(value) {
            emergencyContacts = emergencyContacts.withFirst(value)
        }

    /** The server's time of the newest stored message of this squad that was handled. */
    fun syncedUntil(roomId: String): String? = settings.text("syncedUntil $roomId")

    /** The same for each kind of message, once the server can tell them apart. */
    fun syncedUntil(roomId: String, lane: Lane): String? =
        settings.text("syncedUntil $roomId $lane") ?: syncedUntil(roomId)

    /** Null reads everything again. */
    fun setSyncedUntil(roomId: String, time: String?) {
        if (time == null) settings.remove(*syncNames(roomId)) else settings.setText("syncedUntil $roomId", time)
    }

    fun setSyncedUntil(roomId: String, lane: Lane, time: String) =
        settings.setText("syncedUntil $roomId $lane", time)

    private fun syncNames(roomId: String) =
        (Lane.entries.map { "syncedUntil $roomId $it" } + "syncedUntil $roomId").toTypedArray()

    /** When this phone was last connected to the squad and had everything, in Unix seconds. */
    fun connectedUntil(roomId: String): Long? = settings.text("connectedUntil $roomId")?.toLongOrNull()
    fun setConnectedUntil(roomId: String, time: Long) = settings.setText("connectedUntil $roomId", time.toString())

    /** The server kept messages for 15 days at that time, and not only for one. */
    fun sawChatServer(roomId: String): Boolean = settings.flag("sawChat $roomId")
    fun setSawChatServer(roomId: String, isSeen: Boolean) = settings.setFlag("sawChat $roomId", isSeen)

    /** The server could tell photos from voice messages the last time. */
    fun sawPhotoServer(roomId: String): Boolean = settings.flag("sawPhotos $roomId")
    fun setSawPhotoServer(roomId: String, isSeen: Boolean) = settings.setFlag("sawPhotos $roomId", isSeen)

    /** Which picture of this phone the squad has, and under which number. */
    fun sentPicture(roomId: String): String? = settings.text("pictureSent $roomId")
    fun setSentPicture(roomId: String, value: String) = settings.setText("pictureSent $roomId", value)

    /**
     * After an update that knows new kinds of messages, those that are still on the server are fetched again, because
     * the version before could not read them. Copies of all others are ignored.
     */
    fun readAgainAfterUpdate() {
        val newest = MessageType.entries.maxOf { it.code }.toString()
        if (settings.text("newestType") == newest) return
        for (roomId in rooms) setSyncedUntil(roomId, null)
        settings.setText("newestType", newest)
    }

    /** The missed talks of version 0.8.0 and older are in the chats. */
    var talksAreInChat: Boolean
        get() = settings.flag("talksInChat")
        set(value) = settings.setFlag("talksInChat", value)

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
