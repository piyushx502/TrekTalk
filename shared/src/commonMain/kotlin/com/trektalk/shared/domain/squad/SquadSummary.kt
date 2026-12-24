package com.trektalk.shared.domain.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.voice.MissedTalk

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
    /** Somebody who was silent for longer than this is not online. Quiet squads report less often. */
    val onlineSeconds: Long = 90,
) {
    /** Null if the squad has no name and nobody else is in it. */
    val title: String? get() = squadTitle(look.name, members)

    /** Includes this phone. */
    val people: Int get() = members.size + 1

    /** Includes this phone if it is connected. */
    fun online(now: Long): Int = members.count { isOnline(it, now) } + if (link == LinkState.Connected) 1 else 0

    fun isOnline(member: Member, now: Long): Boolean = member.lastSeen.let { it != null && now - it <= onlineSeconds }

    fun mayChange(member: Member): Boolean = role == Role.Creator || (role == Role.Admin && member.role == Role.Member)
}

fun squadTitle(name: String, members: List<Member>): String? =
    name.ifEmpty { members.joinToString(", ") { it.name } }.ifEmpty { null }

/** The squad of the running trek first, then the pinned ones, then the one where something happened last. */
fun List<SquadSummary>.ordered(trekRoomId: String?): List<SquadSummary> = sortedWith(
    compareByDescending<SquadSummary> { it.roomId == trekRoomId }
        .thenByDescending { it.isPinned }.thenByDescending { it.lastEvent }.thenBy { it.roomId },
)
