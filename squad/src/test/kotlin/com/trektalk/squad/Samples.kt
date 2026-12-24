package com.trektalk.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.squad.JoinRequest
import com.trektalk.shared.domain.squad.LinkState
import com.trektalk.shared.domain.squad.Member
import com.trektalk.shared.domain.squad.Role
import com.trektalk.shared.domain.squad.SquadLook
import com.trektalk.shared.domain.squad.SquadSummary
import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.voice.MissedTalk
import com.trektalk.shared.domain.voice.RecordingState
import com.trektalk.shared.presentation.squad.SquadState

internal val now get() = System.currentTimeMillis() / 1000

internal fun member(name: String, minutesAgo: Int?, battery: Int? = 71, role: Role = Role.Member) =
    Member("trek", name, name.hashCode().toLong(), name, role, battery, minutesAgo?.let { now - it * 60 })

internal fun missed(name: String, id: Long, millis: Int, state: RecordingState) =
    MissedTalk("trek", id, id, name, 1_780_000_000 - id * 1000, millis, state)

internal fun request(name: String) = JoinRequest("1", MemberCard(ByteArray(32) { 7 }, 9, name))

private val invite = Invite.create()

internal fun squad(
    roomId: String, name: String, color: Int = 0, members: List<Member> = emptyList(), role: Role = Role.Member,
) = SquadSummary(roomId, invite, SquadLook(name, color), LinkState.Connected, role, members)

internal val four = listOf(
    member("Meera", 0, 64, Role.Admin), member("Tenzin Wangchuk", 6, 18), member("Ishaan", 134, 48),
    member("Ravi", null, null),
)
internal val trek = squad("trek", "Sahyadri group", 0, four, Role.Creator).copy(
    missed = listOf(
        missed("Meera", 1, 7_300, RecordingState.New), missed("Tenzin Wangchuk", 2, 14_800, RecordingState.Played),
        missed("Bo", 3, 900, RecordingState.Played), missed("Bo", 4, 2_900, RecordingState.Heard),
        missed("Meera", 5, 2_900, RecordingState.Heard),
    ),
)
internal val family = squad("family", "Family", 1, listOf(member("Priya", 0), member("Arjun", 200))).copy(
    isPinned = true, isMuted = true, missed = listOf(missed("Priya", 6, 900, RecordingState.New)),
)
internal val climbers = squad("climbers", "Sunday climbers of the Western Ghats", 2, four.drop(1), Role.Admin)
internal val nameless = squad("nameless", "", 4)

internal val asha = SquadState(
    name = "Asha", squads = listOf(trek, family, climbers, nameless), company = TrekCompany.OneSquad("trek"),
    talkRoomId = "trek", isRecording = true,
)
internal val waiting = SquadState(name = "Asha", waitingNumber = "0821")

/** Without a trek nobody can be talked to if there are several squads. */
internal val resting = asha.copy(company = null, talkRoomId = null, isRecording = false)
