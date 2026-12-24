package com.trektalk.shared.domain.squad

import com.trektalk.shared.domain.crypto.Invite
import com.trektalk.shared.domain.crypto.MemberCard
import com.trektalk.shared.domain.crypto.PhoneKeys

/** The squad this phone belongs to. [squadKeys] are by version; older ones are for reading stored messages. */
class Squad(
    val invite: Invite,
    val phoneKeys: PhoneKeys,
    val senderId: Long,
    val squadKeys: Map<Int, ByteArray> = emptyMap(),
) {
    val roomId: String get() = invite.roomId
}

/** Who a trek is shared with: one squad, or nobody. */
sealed interface TrekCompany {
    data class OneSquad(val roomId: String) : TrekCompany
    data object OnlyMe : TrekCompany
}

/** A request to join that has not been answered yet. [askedAt] is in Unix seconds. */
class JoinAttempt(val invite: Invite, val phoneKeys: PhoneKeys, val askedAt: Long)

/** Someone who asks to join. The person must be able to name the same [checkNumber]. */
class JoinRequest(val id: String, val card: MemberCard) {
    val name: String get() = card.name
    val checkNumber: String get() = card.checkNumber
}

/** Something that happened, perhaps while nobody was looking. Kept until the user has seen it. */
enum class Notice {
    Removed,
    Declined,
    RequestExpired,
    RequestedSquadGone,

    /** The user left a squad during an SOS, and "I am safe" could not be sent to it any more. */
    SafeNotTold,
}

/** [squad] is the name of the squad it is about, if this phone knew one. */
data class SquadNotice(val notice: Notice, val squad: String? = null)

enum class LinkState { Connecting, Connected, NoConnection, SquadGone, Removed }

/** Why something the user wanted did not work. */
enum class SquadProblem {
    NoConnection,
    SquadGone,
    SquadFull,
    TooManyWaiting,
    TooManyRequests,
    AlreadyAnswered,
    NotAllowed,

    /** The name or picture could not be saved, for example because the server does not know them yet. */
    LookNotSaved,

    /** The squad was made, but it has no name yet. */
    NewNameNotSaved,

    /** One person can create 20 squads. */
    TooManySquads,
}
