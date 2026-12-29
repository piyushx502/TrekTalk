package com.trektalk.shared.domain.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.voice.MissedTalk

/**
 * Somebody who was silent for longer than this is not online. How often a phone reports depends on what its owner does:
 * every 30 seconds on a trek with the squad, or every 5 minutes if it is one of several.
 */
const val ONLINE_SECONDS = 330L

/** One of the squads this phone is in. */
data class SquadSummary(
    val roomId: String,
    val invite: Invite,
    val look: SquadLook = SquadLook("", usualColor(roomId)),
    val link: LinkState = LinkState.Connecting,
    /** This phone's own role. */
    val role: Role = Role.Member,
    /** Everyone else. */
    val members: List<Member> = emptyList(),
    val requests: List<JoinRequest> = emptyList(),
    val missed: List<MissedTalk> = emptyList(),
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    /** When something last happened here, in Unix seconds. */
    val lastEvent: Long = 0,
    /** The trek that people of this squad are on. Null if nobody is, or if nobody knows it. */
    val trek: SquadTrek? = null,
) {
    /** Null if the squad has no name and nobody else is in it. */
    val title: String? get() = squadTitle(look.name, members)

    /** Null for this phone, and for somebody who has just left. */
    fun member(person: TrekPerson): Member? = members.find { it.senderId == person.senderId }

    /** Includes this phone. */
    val people: Int get() = members.size + 1

    /** Includes this phone if it is connected. */
    fun online(now: Long): Int = members.count { isOnline(it, now) } + if (link == LinkState.Connected) 1 else 0

    fun isOnline(member: Member, now: Long): Boolean = member.lastSeen.let { it != null && now - it <= ONLINE_SECONDS }

    fun mayChange(member: Member): Boolean = role == Role.Creator || (role == Role.Admin && member.role == Role.Member)
}

fun squadTitle(name: String, members: List<Member>): String? =
    name.ifEmpty { members.joinToString(", ") { it.name } }.ifEmpty { null }

/** The squad of the running trek first, then the pinned ones, then the one where something happened last. */
fun List<SquadSummary>.ordered(trekRoomId: String?): List<SquadSummary> = sortedWith(
    compareByDescending<SquadSummary> { it.roomId == trekRoomId }
        .thenByDescending { it.isPinned }.thenByDescending { it.lastEvent }.thenBy { it.roomId },
)
